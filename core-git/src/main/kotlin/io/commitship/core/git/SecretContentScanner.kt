package io.commitship.core.git

/**
 * Scans staged files for high-confidence accidentally staged credentials, keystores, or private keys.
 * Checks sensitive filenames/extensions (including binary keystores) and runs overlapping chunked
 * content scanning on text files up to 15 MB without OOM.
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

    private val SAFE_ENV_SUFFIXES = setOf("example", "sample", "template", "dist", "defaults")
    private val KEYSTORE_EXTENSIONS = setOf("p12", "pfx", "jks", "keystore")
    private val SSH_PRIVATE_KEY_NAMES = setOf("id_rsa", "id_ed25519", "id_ecdsa", "id_dsa")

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
        SecretPattern(
            label = "AI Provider API Key",
            regex = Regex("\\b(?:sk-proj-[A-Za-z0-9\\-_]{20,}|sk-ant-[A-Za-z0-9\\-_]{20,}|gsk_[A-Za-z0-9]{20,}|hf_[A-Za-z0-9]{24,})\\b"),
        ),
        SecretPattern(
            label = "Database / Broker URI with Credentials",
            regex = Regex("(?:postgres(?:ql)?|mysql|mongodb(?:\\+srv)?|redis|rediss|amqp|amqps)://[^/\\s:@]+:[^/\\s@]+@"),
        ),
        SecretPattern(
            label = "Package Registry / Mail API Token",
            regex = Regex("\\b(?:SG\\.[A-Za-z0-9_\\-]{22}\\.[A-Za-z0-9_\\-]{43}|npm_[A-Za-z0-9]{36}|pypi-AgEIcHlwaS5vcmc[A-Za-z0-9_\\-]{50,})\\b"),
        ),
    )

    fun scanPath(path: String): String? {
        val fileName = path.substringAfterLast('/').lowercase()
        if (fileName.isEmpty()) return null
        if (fileName in SSH_PRIVATE_KEY_NAMES) {
            return "SSH private key file"
        }
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "")
        if (ext in KEYSTORE_EXTENSIONS) {
            return "Keystore or certificate bundle file"
        }
        if (fileName == ".env") {
            return "Environment secrets file (.env)"
        }
        if (fileName.startsWith(".env.")) {
            val suffix = fileName.removePrefix(".env.")
            if (suffix.isNotEmpty() && suffix !in SAFE_ENV_SUFFIXES) {
                return "Environment secrets file (.env)"
            }
        }
        return null
    }

    fun scanFile(file: StagedFile): String? {
        scanPath(file.path)?.let { return it }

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
