package io.commitship.core.github

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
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
