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

class ZipArchiveImporterTest {

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                if (!name.endsWith("/")) {
                    zos.write(data)
                }
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Test(expected = ZipSecurityException::class)
    fun `rejects parent directory traversal entry`() {
        val zip = buildZip(mapOf("../evil.txt" to "pwn".toByteArray()))
        ZipArchiveImporter.importZip(ByteArrayInputStream(zip))
    }

    @Test(expected = ZipSecurityException::class)
    fun `rejects nested path traversal entry`() {
        val zip = buildZip(mapOf("app/../../etc/passwd" to "root".toByteArray()))
        ZipArchiveImporter.importZip(ByteArrayInputStream(zip))
    }

    @Test(expected = ZipSecurityException::class)
    fun `rejects absolute unix path`() {
        val zip = buildZip(mapOf("/etc/hosts" to "127.0.0.1".toByteArray()))
        ZipArchiveImporter.importZip(ByteArrayInputStream(zip))
    }

    @Test(expected = ZipSecurityException::class)
    fun `rejects windows backslash traversal`() {
        val zip = buildZip(mapOf("foo\\..\\..\\evil.sh" to "echo hi".toByteArray()))
        ZipArchiveImporter.importZip(ByteArrayInputStream(zip))
    }

    @Test(expected = ZipSecurityException::class)
    fun `rejects windows drive letter path`() {
        val zip = buildZip(mapOf("C:\\Windows\\win.ini" to "x".toByteArray()))
        ZipArchiveImporter.importZip(ByteArrayInputStream(zip))
    }

    @Test(expected = ZipSecurityException::class)
    fun `rejects archive exceeding maxEntries limit`() {
        val zip = buildZip(
            mapOf(
                "a.txt" to "1".toByteArray(),
                "b.txt" to "2".toByteArray(),
                "c.txt" to "3".toByteArray(),
            )
        )
        ZipArchiveImporter.importZip(ByteArrayInputStream(zip), maxEntries = 2)
    }

    @Test(expected = ZipSecurityException::class)
    fun `rejects archive exceeding maxTotalBytes zip bomb limit`() {
        val zip = buildZip(
            mapOf(
                "big.bin" to ByteArray(2048) { 0x41 },
            )
        )
        ZipArchiveImporter.importZip(ByteArrayInputStream(zip), maxTotalBytes = 1024L)
    }

    @Test
    fun `unwraps single top folder and strips macOS metadata`() {
        val zip = buildZip(
            mapOf(
                "MyApp-main/" to ByteArray(0),
                "MyApp-main/README.md" to "# Hello\n".toByteArray(),
                "MyApp-main/gradlew" to "#!/bin/sh\n".toByteArray(),
                "MyApp-main/scripts/deploy.sh" to "#!/bin/bash\n".toByteArray(),
                "MyApp-main/.DS_Store" to byteArrayOf(0, 1, 2),
                "__MACOSX/MyApp-main/._README.md" to byteArrayOf(0, 1),
            )
        )

        val result = ZipArchiveImporter.importZip(ByteArrayInputStream(zip))
        assertEquals("MyApp-main", result.unwrappedRootFolder)
        assertEquals(2, result.ignoredCount)
        assertEquals(setOf("README.md", "gradlew", "scripts/deploy.sh"), result.files.keys)
        assertFalse(result.files.getValue("README.md").executable)
        assertTrue(result.files.getValue("gradlew").executable)
        assertTrue(result.files.getValue("scripts/deploy.sh").executable)
    }

    @Test
    fun `does not unwrap single top folder when folder already exists in target repo`() {
        val zip = buildZip(
            mapOf(
                "app/src/main/Main.kt" to "fun main() {}".toByteArray(),
                "app/build.gradle.kts" to "plugins {}".toByteArray(),
            )
        )

        val result = ZipArchiveImporter.importZip(
            inputStream = ByteArrayInputStream(zip),
            existingRemoteTopFolders = setOf("app", "core-git", "gradle"),
        )
        assertNull(result.unwrappedRootFolder)
        assertEquals(setOf("app/src/main/Main.kt", "app/build.gradle.kts"), result.files.keys)
    }

    @Test
    fun `blocks sensitive secret files and Gradle build outputs while allowing source packages named build`() {
        val zip = buildZip(
            mapOf(
                "CommitShip/README.md" to "# OK".toByteArray(),
                "CommitShip/local.properties" to "sdk.dir=/tmp".toByteArray(),
                "CommitShip/.env.production" to "API_KEY=secret".toByteArray(),
                "CommitShip/signing/release.jks" to byteArrayOf(1, 2, 3),
                "CommitShip/build/reports/lint.html" to "<html/>".toByteArray(),
                "CommitShip/app/build/outputs/app.apk" to byteArrayOf(4, 5, 6),
                "CommitShip/app/src/main/kotlin/io/example/build/Builder.kt" to "class Builder".toByteArray(),
                "CommitShip/src/build/config.ts" to "export const x = 1;".toByteArray(),
            )
        )

        val result = ZipArchiveImporter.importZip(
            inputStream = ByteArrayInputStream(zip),
            existingRemoteTopFolders = setOf("app", "core-git"),
        )
        assertEquals("CommitShip", result.unwrappedRootFolder)
        assertEquals(
            setOf(
                "README.md",
                "app/src/main/kotlin/io/example/build/Builder.kt",
                "src/build/config.ts",
            ),
            result.files.keys,
        )
        assertEquals(
            setOf(
                "local.properties",
                ".env.production",
                "signing/release.jks",
                "build/reports/lint.html",
                "app/build/outputs/app.apk",
            ),
            result.skippedSensitivePaths.toSet(),
        )
    }

    @Test
    fun `does not unwrap when archive has root files`() {
        val zip = buildZip(
            mapOf(
                "README.md" to "hi".toByteArray(),
                "app/Main.kt" to "fun main() {}".toByteArray(),
            )
        )
        val result = ZipArchiveImporter.importZip(ByteArrayInputStream(zip))
        assertNull(result.unwrappedRootFolder)
        assertEquals(setOf("README.md", "app/Main.kt"), result.files.keys)
    }

    @Test(expected = ZipSecurityException::class)
    fun `stageSingleFile blocks secret env file by default`() {
        ZipArchiveImporter.stageSingleFile(".env", "SECRET=123".toByteArray())
    }

    @Test(expected = ZipSecurityException::class)
    fun `stageSingleFile blocks keystore jks file by default`() {
        ZipArchiveImporter.stageSingleFile("signing/release.jks", byteArrayOf(1, 2, 3))
    }

    @Test
    fun `stageSingleFile allows source file under a build package`() {
        val staged = ZipArchiveImporter.stageSingleFile(
            "app/src/main/kotlin/io/example/build/Builder.kt",
            "class Builder".toByteArray(),
        )
        assertEquals("app/src/main/kotlin/io/example/build/Builder.kt", staged.path)
    }

    @Test
    fun `importZip still updates already-tracked files even when gitignore matches them`() {
        val zip = buildZip(
            mapOf(
                ".gitignore" to "*.log\nconfig/tracked.cfg\n".toByteArray(),
                "config/tracked.cfg" to "updated=true".toByteArray(),
                "untracked.log" to "should skip".toByteArray(),
                "src/Main.kt" to "fun main() {}".toByteArray(),
            )
        )
        val result = ZipArchiveImporter.importZip(
            inputStream = ByteArrayInputStream(zip),
            unwrapSingleTopFolder = false,
            trackedRemotePaths = setOf("config/tracked.cfg"),
        )
        assertTrue("config/tracked.cfg" in result.files)
        assertEquals("updated=true", result.files.getValue("config/tracked.cfg").content.decodeToString())
        assertFalse("untracked.log" in result.files)
        assertEquals(listOf("untracked.log"), result.skippedGitIgnorePaths)
    }
}
