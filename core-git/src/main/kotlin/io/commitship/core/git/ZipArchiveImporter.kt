package io.commitship.core.git

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

class ZipSecurityException(message: String) : IllegalArgumentException(message)

data class StagedFile(
    val path: String,
    val content: ByteArray,
    val blobSha: String,
    val executable: Boolean,
) {
    val sizeBytes: Int get() = content.size

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StagedFile) return false
        return path == other.path &&
            blobSha == other.blobSha &&
            executable == other.executable &&
            content.contentEquals(other.content)
    }

    override fun hashCode(): Int {
        var result = path.hashCode()
        result = 31 * result + blobSha.hashCode()
        result = 31 * result + executable.hashCode()
        result = 31 * result + content.contentHashCode()
        return result
    }
}

data class ZipImportResult(
    val files: Map<String, StagedFile>,
    val unwrappedRootFolder: String?,
    val ignoredCount: Int,
)

/**
 * Imports local ZIP archives from SAF InputStreams with strict path-traversal rejection,
 * zip-bomb limits, macOS/Git metadata filtering, and automatic single-top-folder unwrapping.
 */
object ZipArchiveImporter {

    const val DEFAULT_MAX_ENTRIES = 10_000
    const val DEFAULT_MAX_TOTAL_BYTES = 150L * 1024L * 1024L // 150 MB

    val DEFAULT_EXECUTABLE_RULES: List<String> = listOf("gradlew", "*.sh")

    private val DRIVE_LETTER_REGEX = Regex("^[A-Za-z]:.*")

    fun importZip(
        inputStream: InputStream,
        executableRules: List<String> = DEFAULT_EXECUTABLE_RULES,
        maxEntries: Int = DEFAULT_MAX_ENTRIES,
        maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
    ): ZipImportResult {
        val rawFiles = linkedMapOf<String, ByteArray>()
        var ignoredCount = 0
        var entryCount = 0
        var totalBytes = 0L

        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > maxEntries) {
                    throw ZipSecurityException("ZIP archive exceeds maximum entry limit ($maxEntries)")
                }

                val rawName = entry.name
                val normalized = validateAndNormalizePath(rawName, isDirectory = entry.isDirectory)

                if (entry.isDirectory || normalized.isEmpty()) {
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                if (shouldIgnorePath(normalized)) {
                    ignoredCount++
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                val baos = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val read = zis.read(buffer)
                    if (read == -1) break
                    totalBytes += read
                    if (totalBytes > maxTotalBytes) {
                        throw ZipSecurityException(
                            "ZIP archive exceeds maximum uncompressed size limit ($maxTotalBytes bytes)"
                        )
                    }
                    baos.write(buffer, 0, read)
                }

                rawFiles[normalized] = baos.toByteArray()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val commonRoot = detectSingleTopFolder(rawFiles.keys)
        val staged = linkedMapOf<String, StagedFile>()

        for ((path, bytes) in rawFiles) {
            val finalPath = if (commonRoot != null) {
                path.removePrefix("$commonRoot/")
            } else {
                path
            }
            if (finalPath.isEmpty() || shouldIgnorePath(finalPath)) {
                ignoredCount++
                continue
            }
            staged[finalPath] = StagedFile(
                path = finalPath,
                content = bytes,
                blobSha = GitBlobHasher.sha1(bytes),
                executable = matchesExecutableRule(finalPath, executableRules),
            )
        }

        return ZipImportResult(
            files = staged,
            unwrappedRootFolder = commonRoot,
            ignoredCount = ignoredCount,
        )
    }

    fun stageSingleFile(
        repoPath: String,
        bytes: ByteArray,
        executableRules: List<String> = DEFAULT_EXECUTABLE_RULES,
    ): StagedFile {
        val normalized = validateAndNormalizePath(repoPath, isDirectory = false)
        if (normalized.isEmpty()) {
            throw ZipSecurityException("Target repository path cannot be blank")
        }
        return StagedFile(
            path = normalized,
            content = bytes,
            blobSha = GitBlobHasher.sha1(bytes),
            executable = matchesExecutableRule(normalized, executableRules),
        )
    }

    /**
     * Validates that a ZIP or repo path contains no path traversal (`..`), absolute prefix,
     * drive letter, or NUL bytes. Returns a clean POSIX-style relative path.
     */
    fun validateAndNormalizePath(rawPath: String, isDirectory: Boolean): String {
        if (rawPath.contains('\u0000')) {
            throw ZipSecurityException("Path contains NUL byte: $rawPath")
        }
        if (rawPath.startsWith("/") || rawPath.startsWith("\\")) {
            throw ZipSecurityException("Absolute path rejected: $rawPath")
        }
        if (DRIVE_LETTER_REGEX.matches(rawPath)) {
            throw ZipSecurityException("Drive-qualified path rejected: $rawPath")
        }

        val unified = rawPath.replace('\\', '/')
        val trimmed = if (isDirectory) unified.trimEnd('/') else unified
        if (trimmed.isEmpty()) return ""

        val segments = trimmed.split('/')
        val cleanSegments = mutableListOf<String>()
        for (segment in segments) {
            when (segment) {
                "" -> {
                    if (!isDirectory) {
                        throw ZipSecurityException("Malformed path with empty segment: $rawPath")
                    }
                }
                "." -> continue
                ".." -> throw ZipSecurityException("Path traversal rejected: $rawPath")
                else -> cleanSegments.add(segment)
            }
        }
        return cleanSegments.joinToString("/")
    }

    fun shouldIgnorePath(normalizedPath: String): Boolean {
        val segments = normalizedPath.split('/')
        if (segments.any { it == "__MACOSX" || it == ".git" }) return true
        val fileName = segments.lastOrNull().orEmpty()
        return fileName == ".DS_Store" || fileName == "Thumbs.db" || fileName.startsWith("._")
    }

    fun matchesExecutableRule(path: String, rules: List<String>): Boolean {
        val fileName = path.substringAfterLast('/')
        return rules.any { rawRule ->
            val rule = rawRule.trim()
            if (rule.isEmpty()) return@any false
            when {
                rule.startsWith("*.") -> {
                    val suffix = rule.removePrefix("*")
                    fileName.endsWith(suffix)
                }
                rule.contains('/') -> path == rule
                else -> fileName == rule
            }
        }
    }

    private fun detectSingleTopFolder(paths: Set<String>): String? {
        if (paths.isEmpty()) return null
        var candidate: String? = null
        for (path in paths) {
            val slashIndex = path.indexOf('/')
            if (slashIndex <= 0) {
                // At least one file sits directly at the archive root
                return null
            }
            val top = path.substring(0, slashIndex)
            if (candidate == null) {
                candidate = top
            } else if (candidate != top) {
                return null
            }
        }
        return candidate
    }
}
