package io.commitship.core.git

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitIgnoreAndSecretScannerTest {

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Test
    fun `GitIgnoreMatcher handles globs directories root-anchors and negation`() {
        val matcher = GitIgnoreMatcher.parse(
            """
            # Comments and blanks are ignored
            *.log
            !important.log
            generated/
            /root_only.txt
            """.trimIndent()
        )

        assertTrue(matcher.isIgnored("debug.log"))
        assertTrue(matcher.isIgnored("sub/app.log"))
        assertFalse(matcher.isIgnored("important.log"))
        assertTrue(matcher.isIgnored("generated/Foo.kt"))
        assertTrue(matcher.isIgnored("module/generated/Bar.kt"))
        assertTrue(matcher.isIgnored("root_only.txt"))
        assertFalse(matcher.isIgnored("nested/root_only.txt"))
        assertFalse(matcher.isIgnored(".gitignore"))
    }

    @Test
    fun `ZipArchiveImporter respects repo gitignore and unwrapSingleTopFolder false`() {
        val zip = buildZip(
            mapOf(
                "docs/guide.md" to "# Guide".toByteArray(),
                "docs/temp.log" to "ignore me".toByteArray(),
            )
        )

        val result = ZipArchiveImporter.importZip(
            inputStream = ByteArrayInputStream(zip),
            existingRemoteTopFolders = setOf("app"),
            unwrapSingleTopFolder = false,
            repoGitIgnoreContent = "*.log\n",
        )

        assertNull(result.unwrappedRootFolder)
        assertEquals("docs", result.candidateTopFolder)
        assertEquals(setOf("docs/guide.md"), result.files.keys)
        assertEquals(listOf("docs/temp.log"), result.skippedGitIgnorePaths)
    }

    @Test
    fun `SecretContentScanner flags private keys and tokens while allowing normal code`() {
        val pemFile = ZipArchiveImporter.stageSingleFile(
            "app/src/Config.kt",
            "val key = \"-----BEGIN PRIVATE KEY-----\\nabc\"".toByteArray(),
        )
        val ghpToken = "ghp_" + "A".repeat(36)
        val tokenFile = ZipArchiveImporter.stageSingleFile(
            "app/src/Client.kt",
            "const val TOKEN = \"$ghpToken\"".toByteArray(),
        )
        val cleanFile = ZipArchiveImporter.stageSingleFile(
            "app/src/Hello.kt",
            "fun hello() = \"world\"".toByteArray(),
        )

        val findings = SecretContentScanner.scanAll(
            mapOf(
                pemFile.path to pemFile,
                tokenFile.path to tokenFile,
                cleanFile.path to cleanFile,
            )
        )

        assertEquals(setOf("app/src/Config.kt", "app/src/Client.kt"), findings.keys)
        assertEquals("Private key PEM block", findings["app/src/Config.kt"])
        assertEquals("GitHub Personal Access Token", findings["app/src/Client.kt"])
    }

    @Test
    fun `SecretContentScanner detects secrets beyond 512 KB offset in large text files`() {
        val padding = "a".repeat(600 * 1024)
        val ghpToken = "ghp_" + "Z".repeat(36)
        val largeFile = ZipArchiveImporter.stageSingleFile(
            "data/large_bundle.js",
            "$padding\nconst token = \"$ghpToken\";\n".toByteArray(),
        )

        val finding = SecretContentScanner.scanFile(largeFile)
        assertEquals("GitHub Personal Access Token", finding)
    }

    @Test
    fun `GitIgnoreMatcher parseScoped and ZipArchiveImporter respect nested subdirectory gitignore`() {
        val matcher = GitIgnoreMatcher.parseScoped(
            mapOf(
                "" to "*.tmp\n",
                "sub" to "*.bak\n!keep.tmp\n",
            )
        )
        assertTrue(matcher.isIgnored("root.tmp"))
        assertTrue(matcher.isIgnored("sub/other.tmp"))
        assertFalse(matcher.isIgnored("sub/keep.tmp"))
        assertTrue(matcher.isIgnored("sub/cache.bak"))
        assertFalse(matcher.isIgnored("root.bak"))

        val zip = buildZip(
            mapOf(
                "sub/.gitignore" to "*.bak\n".toByteArray(),
                "sub/keep.txt" to "ok".toByteArray(),
                "sub/drop.bak" to "skip".toByteArray(),
                "top.bak" to "keep outside sub".toByteArray(),
            )
        )
        val result = ZipArchiveImporter.importZip(
            inputStream = ByteArrayInputStream(zip),
            unwrapSingleTopFolder = false,
        )
        assertEquals(setOf("sub/.gitignore", "sub/keep.txt", "top.bak"), result.files.keys)
        assertEquals(listOf("sub/drop.bak"), result.skippedGitIgnorePaths)
    }

    @Test
    fun `SecretContentScanner detects AI keys, DB URIs, binary keystores, and env files but allows env example`() {
        val aiKey = StagedFile("ai.txt", "key=gsk_1234567890abcdefghijkl".toByteArray(), "s1", executable = false)
        val dbUri = StagedFile("db.txt", "url=postgresql://admin:supersecret@db.internal:5432/prod".toByteArray(), "s2", executable = false)
        val keystore = StagedFile("signing/release.p12", byteArrayOf(0, 1, 2, 3, 0, 4), "s3", executable = false)
        val envProd = StagedFile(".env.production", "PORT=8080".toByteArray(), "s4", executable = false)
        val envExample = StagedFile(".env.example", "PORT=8080".toByteArray(), "s5", executable = false)

        assertEquals("AI Provider API Key", SecretContentScanner.scanFile(aiKey))
        assertEquals("Database / Broker URI with Credentials", SecretContentScanner.scanFile(dbUri))
        assertEquals("Keystore or certificate bundle file", SecretContentScanner.scanFile(keystore))
        assertEquals("Environment secrets file (.env)", SecretContentScanner.scanFile(envProd))
        assertNull(SecretContentScanner.scanFile(envExample))
    }

    @Test
    fun `SecretContentScanner detects GitHub user-to-server tokens and temporary AWS keys and ZipArchiveImporter allows env example`() {
        val ghu = StagedFile("tok.kt", ("val t = \"ghu_" + "B".repeat(36) + "\"").toByteArray(), "s6", executable = false)
        val asia = StagedFile("aws.kt", "val k = \"ASIAIOSFODNN7EXAMPLE\"".toByteArray(), "s7", executable = false)
        assertEquals("GitHub Personal Access Token", SecretContentScanner.scanFile(ghu))
        assertEquals("AWS Access Key ID", SecretContentScanner.scanFile(asia))
        assertFalse(ZipArchiveImporter.isSensitiveOrBuildArtifact(".env.example"))
        assertTrue(ZipArchiveImporter.isSensitiveOrBuildArtifact(".env.production"))
        assertTrue(ZipArchiveImporter.matchesExecutableRule("scripts/deploy.sh", listOf("scripts/*.sh")))
    }

    @Test
    fun `SecretContentScanner detects legacy OpenAI API keys without flagging normal text`() {
        val legacyKey = "sk-" + "a".repeat(20) + "T3BlbkFJ" + "b".repeat(20)
        val flagged = StagedFile("openai.kt", "val k = \"$legacyKey\"".toByteArray(), "s8", executable = false)
        val normal = StagedFile("notes.kt", "val slug = \"sk-button-primary-large-variant\"".toByteArray(), "s9", executable = false)
        assertEquals("AI Provider API Key", SecretContentScanner.scanFile(flagged))
        assertNull(SecretContentScanner.scanFile(normal))
    }
}
