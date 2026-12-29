package io.commitship.core.git

import java.io.InputStream
import java.security.MessageDigest

/**
 * Computes Git-compatible blob SHA-1 digests (`blob <byte-length>\0<content>`).
 * Matches `git hash-object <file>` byte-for-byte.
 */
object GitBlobHasher {

    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    fun sha1(content: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-1")
        val header = "blob ${content.size}\u0000".toByteArray(Charsets.US_ASCII)
        digest.update(header)
        digest.update(content)
        return toLowerHex(digest.digest())
    }

    fun sha1(input: InputStream, byteLength: Long): String {
        require(byteLength >= 0L) { "Byte length must be non-negative: $byteLength" }
        val digest = MessageDigest.getInstance("SHA-1")
        val header = "blob $byteLength\u0000".toByteArray(Charsets.US_ASCII)
        digest.update(header)

        val buffer = ByteArray(8192)
        var totalRead = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            digest.update(buffer, 0, read)
            totalRead += read
        }
        require(totalRead == byteLength) {
            "Expected $byteLength bytes for Git blob hash, but read $totalRead bytes"
        }
        return toLowerHex(digest.digest())
    }

    private fun toLowerHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(out)
    }
}
