package io.commitship.core.git

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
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
    val candidateTopFolder: String? = null,
    val ignoredCount: Int,
    val skippedSensitivePaths: List<String> = emptyList(),
    val skippedGitIgnorePaths: List<String> = emptyList(),
)

/**
 * Imports local ZIP archives from SAF InputStreams with strict path-traversal rejection,
 * mobile-safe memory & zip-bomb limits, secret/build-artifact filtering, macOS/Git metadata
 * stripping, and repository-aware single-top-folder unwrapping.
 */
object ZipArchiveImporter {

    const val DEFAULT_MAX_ENTRIES = 10_000
    const val DEFAULT_MAX_TOTAL_BYTES = 40L * 1024L * 1024L // 40 MB mobile-safe heap cap
    const val DEFAULT_MAX_SINGLE_FILE_BYTES = 15L * 1024L * 1024L // 15 MB per file

    val DEFAULT_EXECUTABLE_RULES: List<String> = listOf("gradlew", "*.sh")

    private val DRIVE_LETTER_REGEX = Regex("^[A-Za-z]:.*")

    private val SAFE_ENV_TEMPLATES = setOf(
        ".env.example",
        ".env.sample",
        ".env.template",
        ".env.dist",
        ".env.defaults",
    )

    private val ALWAYS_BLOCKED_DIRECTORY_SEGMENTS = setOf(
        ".gradle",
        ".idea",
        "node_modules",
        ".cxx",
    )

    private val SOURCE_TREE_ANCESTOR_MARKERS = setOf(
        "src",
        "source",
        "sources",
        "main",
        "test",
        "androidTest",
        "testFixtures",
        "java",
        "kotlin",
        "res",
        "assets",
        "resources",
        "lib",
        "pkg",
        "internal",
        "cmd",
        "include",
    )

    private val SENSITIVE_EXACT_FILENAMES = setOf(
        "local.properties",
        "secrets.properties",
        "keystore.properties",
        "google-services.json",
        ".env",
        "id_rsa",
        "id_ed25519",
    )

    private val SENSITIVE_EXTENSIONS = setOf(
        ".jks",
        ".keystore",
        ".p12",
        ".pfx",
        ".pem",
        ".key",
    )

    fun importZip(
        inputStream: InputStream,
        executableRules: List<String> = DEFAULT_EXECUTABLE_RULES,
        existingRemoteTopFolders: Set<String> = emptySet(),
        unwrapSingleTopFolder: Boolean = true,
        blockSensitiveFiles: Boolean = true,
        repoGitIgnoreContent: String? = null,
        repoGitIgnoreFiles: Map<String, String> = emptyMap(),
        trackedRemotePaths: Set<String> = emptySet(),
        maxEntries: Int = DEFAULT_MAX_ENTRIES,
        maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
        maxSingleFileBytes: Long = DEFAULT_MAX_SINGLE_FILE_BYTES,
    ): ZipImportResult {
        val rawFiles = linkedMapOf<String, ByteArray>()
        val skippedSensitive = mutableListOf<String>()
        val skippedGitIgnore = mutableListOf<String>()
        var ignoredCount = 0
        var entryCount = 0
        var totalBytes = 0L

        ZipInputStream(inputStream).use { zis ->
            val buffer = ByteArray(8192)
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
                var fileBytes = 0L
                while (true) {
                    val read = zis.read(buffer)
                    if (read == -1) break
                    fileBytes += read
                    if (fileBytes > maxSingleFileBytes) {
                        throw ZipSecurityException(
                            "File '$normalized' exceeds single-file size limit (${maxSingleFileBytes / (1024 * 1024)} MB)"
                        )
                    }
                    totalBytes += read
                    if (totalBytes > maxTotalBytes) {
                        throw ZipSecurityException(
                            "ZIP archive exceeds maximum uncompressed size limit (${maxTotalBytes / (1024 * 1024)} MB)"
                        )
                    }
                    baos.write(buffer, 0, read)
                }

                rawFiles[normalized] = baos.toByteArray()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val detectedTop = detectSingleTopFolder(rawFiles.keys)
        // Never unwrap if the single top folder already exists as a directory in the target repo
        // (e.g. a partial ZIP containing only `app/src/...` must NOT strip `app/`).
        val unwrappableRoot = detectedTop?.takeUnless { it in existingRemoteTopFolders }
        val commonRoot = if (unwrapSingleTopFolder) unwrappableRoot else null

        val scopedGitIgnores = linkedMapOf<String, String>()
        if (!repoGitIgnoreContent.isNullOrBlank()) {
            scopedGitIgnores[""] = repoGitIgnoreContent
        }
        for ((dir, content) in repoGitIgnoreFiles) {
            if (content.isNotBlank()) {
                val cleanDir = dir.trim('/')
                val existing = scopedGitIgnores[cleanDir]
                scopedGitIgnores[cleanDir] = if (existing.isNullOrBlank()) content else "$existing\n$content"
            }
        }
        for ((rawPath, bytes) in rawFiles) {
            val candidate = if (commonRoot != null) rawPath.removePrefix("$commonRoot/") else rawPath
            if (candidate == ".gitignore" || candidate.endsWith("/.gitignore")) {
                if (!UnifiedDiffGenerator.isBinary(bytes)) {
                    val content = bytes.decodeToString()
                    if (content.isNotBlank()) {
                        val dir = if (candidate == ".gitignore") "" else candidate.removeSuffix("/.gitignore")
                        val existing = scopedGitIgnores[dir]
                        scopedGitIgnores[dir] = if (existing.isNullOrBlank()) content else "$existing\n$content"
                    }
                }
            }
        }
        val gitIgnoreMatcher = GitIgnoreMatcher.parseScoped(scopedGitIgnores)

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
            if (blockSensitiveFiles && isSensitiveOrBuildArtifact(finalPath)) {
                skippedSensitive.add(finalPath)
                continue
            }
            if (finalPath !in trackedRemotePaths && gitIgnoreMatcher.isIgnored(finalPath)) {
                skippedGitIgnore.add(finalPath)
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
            candidateTopFolder = unwrappableRoot,
            ignoredCount = ignoredCount,
            skippedSensitivePaths = skippedSensitive,
            skippedGitIgnorePaths = skippedGitIgnore,
        )
    }

    fun stageSingleFile(
        repoPath: String,
        bytes: ByteArray,
        executableRules: List<String> = DEFAULT_EXECUTABLE_RULES,
        blockSensitiveFiles: Boolean = true,
    ): StagedFile {
        val normalized = validateAndNormalizePath(repoPath, isDirectory = false)
        if (normalized.isEmpty()) {
            throw ZipSecurityException("Target repository path cannot be blank")
        }
        if (blockSensitiveFiles && isSensitiveOrBuildArtifact(normalized)) {
            throw ZipSecurityException("Blocked sensitive or build artifact path: $normalized")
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

    /**
     * Detects common secret files, keystores, and Gradle build output directories that should not
     * be accidentally committed from a ZIP archive. Source packages named `build` under `src/`
     * (e.g. `app/src/main/kotlin/com/example/build/Config.kt`) are intentionally allowed.
     */
    fun isSensitiveOrBuildArtifact(normalizedPath: String): Boolean {
        val segments = normalizedPath.split('/')
        val dirSegments = segments.dropLast(1)
        if (dirSegments.any { it in ALWAYS_BLOCKED_DIRECTORY_SEGMENTS }) return true
        if (isGradleBuildOutputPath(dirSegments)) return true
        val fileName = segments.lastOrNull().orEmpty().lowercase(Locale.US)
        if (fileName in SENSITIVE_EXACT_FILENAMES) return true
        if (fileName.startsWith(".env.") && fileName !in SAFE_ENV_TEMPLATES) return true
        if (SENSITIVE_EXTENSIONS.any { fileName.endsWith(it) }) return true
        return false
    }

    private fun isGradleBuildOutputPath(dirSegments: List<String>): Boolean {
        for (i in dirSegments.indices) {
            if (dirSegments[i] == "build") {
                val ancestors = dirSegments.subList(0, i)
                val insideSourceTree = ancestors.any { it in SOURCE_TREE_ANCESTOR_MARKERS }
                if (!insideSourceTree) return true
            }
        }
        return false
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
                rule.contains('/') -> {
                    if (rule.contains('*')) {
                        compiledGlobRegex(rule).matches(path)
                    } else {
                        path == rule
                    }
                }
                else -> fileName == rule
            }
        }
    }

    private val globRegexCache = ConcurrentHashMap<String, Regex>()

    private fun compiledGlobRegex(rule: String): Regex {
        if (globRegexCache.size > 64) {
            globRegexCache.clear()
        }
        return globRegexCache.computeIfAbsent(rule) { key ->
            val regexStr = key.split('*').joinToString("[^/]*") { Regex.escape(it) }
            Regex("^$regexStr$")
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
