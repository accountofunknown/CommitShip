package io.commitship.core.git

/**
 * Scans staged text files for high-confidence accidentally pasted credentials or private keys.
 * Uses overlapping chunked scanning so large text files (up to 15 MB) are checked without OOM.
 * Returns only the file path and secret category label — never logs or returns the secret value.
 */
object SecretContentScanner {

    private const val MAX_SCAN_BYTES = 15 * 1024 * 1024 // Match ZipArchiveImporter single-file cap
    private const val CHUNK_BYTES = 256 * 1024
    private const val OVERLAP_BYTES = 256
    private const val BINARY_SAMPLE_BYTES = 8 * 1024

    private data class SecretPattern(
        val label: String,
        val regex: Regex,
    )

    private val PATTERNS = listOf(
        SecretPattern(
            label = "Private key PEM block",
            regex = Regex("-----BEGIN (?:RSA |EC |OPENSSH |DSA |PGP )?PRIVATE KEY-----"),
        ),
        SecretPattern(
            label = "GitHub Personal Access Token",
            regex = Regex("\\b(?:ghp_[A-Za-z0-9]{36}|github_pat_[A-Za-z0-9_]{20,}|gho_[A-Za-z0-9]{36}|ghs_[A-Za-z0-9]{36})\\b"),
        ),
        SecretPattern(
            label = "AWS Access Key ID",
            regex = Regex("\\bAKIA[0-9A-Z]{16}\\b"),
        ),
        SecretPattern(
            label = "Google API Key",
            regex = Regex("\\bAIza[0-9A-Za-z\\-_]{35}\\b"),
        ),
        SecretPattern(
            label = "Stripe Live Secret Key",
            regex = Regex("\\bsk_live_[0-9A-Za-z]{20,}\\b"),
        ),
        SecretPattern(
            label = "Slack API Token",
            regex = Regex("\\bxox[baprs]-[0-9A-Za-z-]{10,}\\b"),
        ),
    )

    fun scanFile(file: StagedFile): String? {
        val bytes = file.content
        if (bytes.isEmpty() || bytes.size > MAX_SCAN_BYTES) return null
        val sample = if (bytes.size > BINARY_SAMPLE_BYTES) {
            bytes.copyOfRange(0, BINARY_SAMPLE_BYTES)
        } else {
            bytes
        }
        if (UnifiedDiffGenerator.isBinary(sample)) return null

        var offset = 0
        while (offset < bytes.size) {
            val end = minOf(offset + CHUNK_BYTES, bytes.size)
            val chunkText = bytes.decodeToString(startIndex = offset, endIndex = end)
            for (pattern in PATTERNS) {
                if (pattern.regex.containsMatchIn(chunkText)) {
                    return pattern.label
                }
            }
            if (end >= bytes.size) break
            offset = end - OVERLAP_BYTES
        }
        return null
    }

    fun scanAll(stagedFiles: Map<String, StagedFile>): Map<String, String> {
        val findings = linkedMapOf<String, String>()
        for ((path, file) in stagedFiles) {
            val match = scanFile(file)
            if (match != null) {
                findings[path] = match
            }
        }
        return findings
    }
}
