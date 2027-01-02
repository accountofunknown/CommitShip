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

    private fun hex(s: String): ByteArray =
        ByteArray(s.length / 2) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
}
