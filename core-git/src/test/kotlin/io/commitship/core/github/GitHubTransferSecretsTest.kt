package io.commitship.core.github

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GitHubTransferSecretsTest {

    @Test
    fun sealedBoxCrypto_roundTripsPlaintextCorrectly() {
        val rng = SecureRandom()
        val recipientSk = ByteArray(32).also { rng.nextBytes(it) }
        val recipientPk = SealedBoxCrypto.x25519PublicKey(recipientSk)
        val secret = "super-secret-keystore-pass-2027".toByteArray(Charsets.UTF_8)

        val sealedB64 = SealedBoxCrypto.sealToBase64(secret, Base64.getEncoder().encodeToString(recipientPk))
        val sealedBytes = Base64.getDecoder().decode(sealedB64)
        assertEquals(secret.size + 48, sealedBytes.size)

        val opened = SealedBoxCrypto.sealOpen(sealedBytes, recipientPk, recipientSk)
        assertArrayEquals(secret, opened)
    }

    @Test
    fun sealedBoxCrypto_x25519MatchesRfc7748TestVector() {
        // RFC 7748 Section 6.1 test vector 1
        val scalar = hex("a546e36bf0527c9d3b16154b82465edd62144c0ac1fc5a18506a2244ba449ac4")
        val u = hex("e6db6867583030db3594c1a424b15f7c726624ec26b3353b10a903a6d0ab1c4c")
        val expected = hex("c3da55379de9c6908e94ea4df28d084f32eccf03491c71f754b4075577a28552")
        assertArrayEquals(expected, SealedBoxCrypto.x25519(scalar, u))
    }

    @Test
    fun sealedBoxCrypto_x25519MatchesSecondRfc7748TestVector() {
        // RFC 7748 Section 6.1 test vector 2
        val scalar = hex("4b66e9d4d1b4673c5ad22691957d6af5c11b6421e0ea01d42ca4169e7918ba0d")
        val u = hex("e5210f12786811d3f4b7959d0538ae2c31dbe7106fc03c3efc4cd549c715a493")
        val expected = hex("95cbde9476e8907d7aade45cb4b873f88b595a68799fa152e6f8f7647aac7957")
        assertArrayEquals(expected, SealedBoxCrypto.x25519(scalar, u))
    }

    @Test
    fun sealedBoxCrypto_poly1305MatchesRfc8439TestVector() {
        // RFC 8439 Section 2.5.2 Poly1305 test vector
        val key = hex("85d6be7857556d337f4452fe42d506a80103808afb0db2fd4abff6af4149f51b")
        val msg = "Cryptographic Forum Research Group".toByteArray(Charsets.US_ASCII)
        val expectedTag = hex("a8061dc1305136c6c22b8baf0c0127a9")
        assertArrayEquals(expectedTag, SealedBoxCrypto.poly1305Mac(msg, key))
    }

    @Test
    fun sealedBoxCrypto_matchesRealLibsodiumCryptoBoxSealVectors() {
        // Generated and verified directly with C libsodium (libsodium.so.23)
        // crypto_box_seed_keypair + crypto_box_seal + crypto_box_seal_open.
        val recipientSk = hex("3d94eea49c580aef816935762be049559d6d1440dede12e6a125f1841fff8e6f")
        val recipientPk = hex("4701d08488451f545a409fb58ae3e58581ca40ac3f7f114698cd71deac73ca01")
        val plaintext = "commitship-github-actions-secret-v3.8.0".toByteArray(Charsets.UTF_8)

        // 1. Public key derivation matches libsodium
        assertArrayEquals(recipientPk, SealedBoxCrypto.x25519PublicKey(recipientSk))

        // 2. Decrypt genuine libsodium crypto_box_seal output
        val libsodiumSealed = hex(
            "54891e1e75f3298291c74552d4a354b473aaead4ac13a41413cef66a59bce971" +
                "c5cb581620ea304ab78793a8c61a90baef2f364da25a11f35852d494198cf0e5" +
                "e4ad59dff0020d955c0c7cf68649671a384bfd768fde81",
        )
        assertArrayEquals(plaintext, SealedBoxCrypto.sealOpen(libsodiumSealed, recipientPk, recipientSk))

        // 3. Encrypt with deterministic ephemeral key and match libsodium-verified ciphertext byte-for-byte
        val deterministicEphemeralSk = hex("887af58a36202e05c4c1cfec5bf6c61fad66bca851536004074b31f1b56e4ac9")
        val expectedDeterministicSealed = hex(
            "5730800ab340fcb18ce5111eda9d705f91388b41e4544cbd103ba5942db2233e" +
                "befc0b7a9a99cadd273e6ae7d156f4592773c403845588a5eeb7b095fc7495ae" +
                "9e7c2d7badd58928a84fb9e7ec7e4ea76ba5ef827613fc",
        )
        assertArrayEquals(
            expectedDeterministicSealed,
            SealedBoxCrypto.seal(plaintext, recipientPk, ephemeralSecretKey = deterministicEphemeralSk),
        )
    }

    @Test
    fun sealedBoxCrypto_rejectsTamperedCiphertextAndHandlesEdgeLengths() {
        val rng = SecureRandom()
        val recipientSk = ByteArray(32).also { rng.nextBytes(it) }
        val recipientPk = SealedBoxCrypto.x25519PublicKey(recipientSk)

        for (len in listOf(0, 1, 15, 16, 17, 64)) {
            val plaintext = ByteArray(len) { i -> (i * 31 + 7).toByte() }
            val sealed = SealedBoxCrypto.seal(plaintext, recipientPk)
            assertEquals(len + 48, sealed.size)
            assertArrayEquals(plaintext, SealedBoxCrypto.sealOpen(sealed, recipientPk, recipientSk))

            val tampered = sealed.copyOf()
            tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0x01).toByte()
            try {
                SealedBoxCrypto.sealOpen(tampered, recipientPk, recipientSk)
                fail("Expected tampered sealed box (len=$len) to fail Poly1305 authentication")
            } catch (_: IllegalArgumentException) {
                // Expected authentication failure
            }
        }
    }

    @Test
    fun readStreamBounded_readsWithinLimitAndAbortsOversizedStreams() {
        val small = ByteArray(256) { (it and 0xFF).toByte() }
        val readOk = readStreamBounded(
            input = ByteArrayInputStream(small),
            declaredContentLength = small.size.toLong(),
            maxBytes = 256,
            label = "Archive",
        )
        assertArrayEquals(small, readOk)

        // Upfront Content-Length rejection must not read from the stream at all
        var bytesPulledOnHeaderReject = 0
        val countingHeaderStream = object : InputStream() {
            override fun read(): Int {
                bytesPulledOnHeaderReject++
                return 0
            }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                bytesPulledOnHeaderReject += len
                return len
            }
        }
        try {
            readStreamBounded(
                input = countingHeaderStream,
                declaredContentLength = 1025L,
                maxBytes = 1024,
                label = "Archive",
            )
            fail("Expected upfront Content-Length rejection")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("Archive exceeds"))
            assertEquals(0, bytesPulledOnHeaderReject)
        }

        // Unknown Content-Length (-1) must abort mid-stream without draining a huge source
        var totalPulledFromInfinite = 0
        val infiniteStream = object : InputStream() {
            override fun read(): Int {
                totalPulledFromInfinite++
                return 1
            }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val chunk = minOf(len, 4096)
                totalPulledFromInfinite += chunk
                return chunk
            }
        }
        try {
            readStreamBounded(
                input = infiniteStream,
                declaredContentLength = -1L,
                maxBytes = 10_000,
                label = "Artifact",
            )
            fail("Expected streaming limit IOException")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("Artifact exceeds"))
            assertTrue("Stream should stop promptly after exceeding limit (pulled=$totalPulledFromInfinite)", totalPulledFromInfinite <= 16_384)
        }
    }

    @Test
    fun gitWikiClient_packfileAndTreeRoundTrip() {
        val blobData = "# Home\nWelcome to CommitShip Wiki!".toByteArray(Charsets.UTF_8)
        val blobSha = GitWikiClient.gitObjectSha("blob", blobData)
        val treeBytes = GitWikiClient.buildTreeBytes(listOf(GitWikiClient.GitTreeEntry("100644", "Home.md", blobSha)))
        val treeSha = GitWikiClient.gitObjectSha("tree", treeBytes)

        val pack = GitWikiClient.buildPackfile(
            listOf(
                GitWikiClient.RawGitObject(GitWikiClient.OBJ_BLOB, blobData),
                GitWikiClient.RawGitObject(GitWikiClient.OBJ_TREE, treeBytes),
            ),
        )
        val parsed = GitWikiClient.parsePackfile(pack)
        assertEquals(2, parsed.size)
        assertEquals("# Home\nWelcome to CommitShip Wiki!", String(parsed[blobSha]!!.data, Charsets.UTF_8))
        val entries = GitWikiClient.parseTreeEntries(parsed[treeSha]!!.data)
        assertEquals(1, entries.size)
        assertEquals("Home.md", entries[0].name)
        assertEquals(blobSha, entries[0].shaHex)
    }

    @Test
    fun gitWikiClient_savePreservesImagesSubfoldersAndOriginalModes() {
        val homeOldSha = "1".repeat(40)
        val homeNewSha = "2".repeat(40)
        val guideSha = "3".repeat(40)
        val imageSha = "4".repeat(40)
        val folderTreeSha = "5".repeat(40)
        val scriptSha = "6".repeat(40)

        val originalEntries = listOf(
            GitWikiClient.GitTreeEntry("100644", "Home.md", homeOldSha),
            GitWikiClient.GitTreeEntry("100644", "Guide.md", guideSha),
            GitWikiClient.GitTreeEntry("100644", "diagram.png", imageSha),
            GitWikiClient.GitTreeEntry("40000", "assets", folderTreeSha),
            GitWikiClient.GitTreeEntry("100755", "build-docs.sh", scriptSha),
        )
        val snapshot = WikiSnapshot(
            headCommitSha = "a".repeat(40),
            branchRef = "refs/heads/master",
            pages = listOf(
                WikiPageItem("Home.md", "Home", "# Old", homeOldSha),
                WikiPageItem("Guide.md", "Guide", "# Guide", guideSha),
            ),
            treeEntries = originalEntries,
        )

        val updated = GitWikiClient.buildUpdatedTreeEntries(snapshot, "Home.md", homeNewSha)
        val roundTripped = GitWikiClient.parseTreeEntries(GitWikiClient.buildTreeBytes(updated))

        assertEquals(5, roundTripped.size)
        val byName = roundTripped.associateBy { it.name }
        assertEquals(GitWikiClient.GitTreeEntry("100644", "Home.md", homeNewSha), byName["Home.md"])
        assertEquals(GitWikiClient.GitTreeEntry("100644", "Guide.md", guideSha), byName["Guide.md"])
        assertEquals(GitWikiClient.GitTreeEntry("100644", "diagram.png", imageSha), byName["diagram.png"])
        assertEquals(GitWikiClient.GitTreeEntry("40000", "assets", folderTreeSha), byName["assets"])
        assertEquals(GitWikiClient.GitTreeEntry("100755", "build-docs.sh", scriptSha), byName["build-docs.sh"])
    }

    @Test
    fun gitWikiClient_buildTreeBytesSortsDirectoriesCanonically() {
        val entries = listOf(
            GitWikiClient.GitTreeEntry("40000", "docs", "a".repeat(40)),
            GitWikiClient.GitTreeEntry("100644", "docs-guide.md", "b".repeat(40)),
        )
        val roundTripped = GitWikiClient.parseTreeEntries(GitWikiClient.buildTreeBytes(entries))
        // '-' (0x2D) < '/' (0x2F), so "docs-guide.md" must precede "docs/" in canonical Git tree order.
        assertEquals(listOf("docs-guide.md", "docs"), roundTripped.map { it.name })
    }

    @Test
    fun summarizeZipEntries_readsInMemoryArtifactZip() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("app-debug.apk"))
            zos.write(ByteArray(128) { 1 })
            zos.closeEntry()
        }
        val summary = summarizeZipEntries(baos.toByteArray())
        assertEquals(1, summary.size)
        assertEquals("app-debug.apk", summary[0].name)
        assertTrue(summary[0].sizeBytes == 128L)
    }

    @Test
    fun gitHubApiClient_webHostFromApiBaseUrlMapsCloudAndGhes() {
        assertEquals("github.com", GitHubApiClient.webHostFromApiBaseUrl("https://api.github.com"))
        assertEquals("git.corp.dev", GitHubApiClient.webHostFromApiBaseUrl("https://git.corp.dev/api/v3"))
    }

    @Test
    fun gitWikiClient_derivesGhesWikiUrl() {
        val ghesWiki = GitWikiClient(
            tokenProvider = { "ghp_test" },
            apiBaseUrlProvider = { "https://git.corp.dev/api/v3" },
        )
        assertEquals("git.corp.dev", ghesWiki.webHost)
        assertEquals("https://git.corp.dev/acme/app.wiki.git", ghesWiki.wikiBaseUrl("acme", "app"))

        val cloudWiki = GitWikiClient(tokenProvider = { "ghp_test" })
        assertEquals("github.com", cloudWiki.webHost)
        assertEquals("https://github.com/acme/app.wiki.git", cloudWiki.wikiBaseUrl("acme", "app"))
    }

    @Test
    fun gitHubTransferClient_derivesGhesEndpointsWithoutLeakingToGithubCom() {
        val ghesTransfer = GitHubTransferClient(
            tokenProvider = { "ghp_test" },
            apiBaseUrlProvider = { "https://git.corp.dev/api/v3" },
        )
        assertEquals(
            "https://git.corp.dev/api/uploads/repos/acme/app/releases/42/assets?name=app.apk",
            ghesTransfer.releaseAssetUploadUrl("acme", "app", 42L, "app.apk"),
        )
        assertEquals(
            "https://git.corp.dev/api/v3/repos/acme/app/actions/jobs/99/logs",
            ghesTransfer.jobLogsUrl("acme", "app", 99L),
        )
        assertEquals(
            "https://git.corp.dev/api/v3/repos/acme/app/actions/artifacts/77/zip",
            ghesTransfer.artifactZipUrl("acme", "app", 77L),
        )

        val cloudTransfer = GitHubTransferClient(tokenProvider = { "ghp_test" })
        assertEquals(
            "https://uploads.github.com/repos/acme/app/releases/42/assets?name=app.apk",
            cloudTransfer.releaseAssetUploadUrl("acme", "app", 42L, "app.apk"),
        )
    }

    private fun hex(s: String): ByteArray =
        ByteArray(s.length / 2) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
}
