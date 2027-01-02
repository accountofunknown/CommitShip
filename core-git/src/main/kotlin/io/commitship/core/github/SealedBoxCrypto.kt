package io.commitship.core.github

import java.math.BigInteger
import java.security.SecureRandom
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

/**
 * Pure-Kotlin implementation of libsodium's `crypto_box_seal` (X25519 + BLAKE2b-192 + XSalsa20-Poly1305)
 * for encrypting GitHub Actions Secrets (`PUT /repos/{owner}/{repo}/actions/secrets/{name}`)
 * with zero native JNI dependencies (100% F-Droid reproducible across all ABIs).
 */
object SealedBoxCrypto {

    private val P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val A24 = BigInteger.valueOf(121665)
    private val BASE_POINT = ByteArray(32).apply { this[0] = 9 }
    private val SIGMA = "expand 32-byte k".toByteArray(Charsets.US_ASCII)

    /**
     * Encrypts [plaintext] using libsodium `crypto_box_seal` with the 32-byte X25519 [recipientPublicKey]
     * and returns Base64(ephemeralPk(32) || poly1305Tag(16) || ciphertext).
     */
    fun sealToBase64(plaintext: ByteArray, recipientPublicKeyBase64: String): String {
        val recipientPk = recipientPublicKeyBase64.trim().decodeBase64()?.toByteArray()
            ?: throw IllegalArgumentException("Invalid base64 public key")
        require(recipientPk.size == 32) { "Expected 32-byte X25519 public key, got ${recipientPk.size}" }
        val sealed = seal(plaintext, recipientPk)
        return sealed.toByteString().base64()
    }

    fun seal(plaintext: ByteArray, recipientPk: ByteArray, ephemeralSecretKey: ByteArray? = null): ByteArray {
        require(recipientPk.size == 32) { "Recipient public key must be 32 bytes" }
        val esk = ephemeralSecretKey?.copyOf() ?: ByteArray(32).also { SecureRandom().nextBytes(it) }
        require(esk.size == 32) { "Ephemeral secret key must be 32 bytes" }
        val epk = x25519(esk, BASE_POINT)
        val nonce = blake2b(epk + recipientPk, outLen = 24)
        val sharedKey = boxBeforeNm(recipientPk, esk)
        val boxed = xsalsa20Poly1305Encrypt(plaintext, nonce, sharedKey)
        return epk + boxed
    }

    /**
     * Decrypts a `crypto_box_seal` ciphertext given the recipient's 32-byte [recipientPk] and [recipientSk].
     * Used to verify round-trip correctness in JVM unit tests.
     */
    fun sealOpen(sealed: ByteArray, recipientPk: ByteArray, recipientSk: ByteArray): ByteArray {
        require(sealed.size >= 48) { "Sealed box too short (${sealed.size} bytes)" }
        val epk = sealed.copyOfRange(0, 32)
        val boxed = sealed.copyOfRange(32, sealed.size)
        val nonce = blake2b(epk + recipientPk, outLen = 24)
        val sharedKey = boxBeforeNm(epk, recipientSk)
        return xsalsa20Poly1305Decrypt(boxed, nonce, sharedKey)
    }

    internal fun x25519PublicKey(secretKey: ByteArray): ByteArray = x25519(secretKey, BASE_POINT)

    // ── RFC 7748 X25519 Montgomery Ladder ────────────────────────────────────

    internal fun x25519(scalar: ByteArray, uBytes: ByteArray): ByteArray {
        val k = clampScalar(scalar)
        val u = decodeUCoordinate(uBytes)
        var x2 = BigInteger.ONE
        var z2 = BigInteger.ZERO
        var x3 = u
        var z3 = BigInteger.ONE
        var swap = 0

        for (t in 254 downTo 0) {
            val kt = (k[t ushr 3].toInt() ushr (t and 7)) and 1
            swap = swap xor kt
            if (swap != 0) {
                val tx = x2; x2 = x3; x3 = tx
                val tz = z2; z2 = z3; z3 = tz
            }
            swap = kt

            val a = x2.add(z2).mod(P)
            val aa = a.multiply(a).mod(P)
            val b = x2.subtract(z2).mod(P)
            val bb = b.multiply(b).mod(P)
            val e = aa.subtract(bb).mod(P)
            val c = x3.add(z3).mod(P)
            val d = x3.subtract(z3).mod(P)
            val da = d.multiply(a).mod(P)
            val cb = c.multiply(b).mod(P)
            val x3n = da.add(cb).mod(P)
            x3 = x3n.multiply(x3n).mod(P)
            val z3n = da.subtract(cb).mod(P)
            z3 = u.multiply(z3n.multiply(z3n).mod(P)).mod(P)
            x2 = aa.multiply(bb).mod(P)
            z2 = e.multiply(aa.add(A24.multiply(e).mod(P)).mod(P)).mod(P)
        }

        if (swap != 0) {
            val tx = x2; x2 = x3; x3 = tx
            val tz = z2; z2 = z3; z3 = tz
        }
        val res = x2.multiply(z2.modPow(P.subtract(BigInteger.TWO), P)).mod(P)
        return encodeLittleEndian32(res)
    }

    private fun clampScalar(s: ByteArray): ByteArray {
        val k = s.copyOf(32)
        k[0] = (k[0].toInt() and 248).toByte()
        k[31] = ((k[31].toInt() and 127) or 64).toByte()
        return k
    }

    private fun decodeUCoordinate(u: ByteArray): BigInteger {
        val copy = u.copyOf(32)
        copy[31] = (copy[31].toInt() and 127).toByte()
        val be = ByteArray(32) { i -> copy[31 - i] }
        return BigInteger(1, be).mod(P)
    }

    private fun encodeLittleEndian32(v: BigInteger): ByteArray {
        val be = v.toByteArray()
        val out = ByteArray(32)
        var idx = 0
        for (i in be.size - 1 downTo 0) {
            if (idx < 32) out[idx++] = be[i]
        }
        return out
    }

    // ── NaCl box_beforenm (HSalsa20) & XSalsa20-Poly1305 ─────────────────────

    private fun boxBeforeNm(pk: ByteArray, sk: ByteArray): ByteArray {
        val raw = x25519(sk, pk)
        return hsalsa20(ByteArray(16), raw)
    }

    private fun xsalsa20Poly1305Encrypt(plaintext: ByteArray, nonce24: ByteArray, key32: ByteArray): ByteArray {
        val subkey = hsalsa20(nonce24.copyOfRange(0, 16), key32)
        val nonce8 = nonce24.copyOfRange(16, 24)
        val padded = ByteArray(32 + plaintext.size)
        System.arraycopy(plaintext, 0, padded, 32, plaintext.size)
        val stream = salsa20Xor(padded, nonce8, subkey)
        val polyKey = stream.copyOfRange(0, 32)
        val ciphertext = stream.copyOfRange(32, stream.size)
        val tag = poly1305Mac(ciphertext, polyKey)
        return tag + ciphertext
    }

    private fun xsalsa20Poly1305Decrypt(boxed: ByteArray, nonce24: ByteArray, key32: ByteArray): ByteArray {
        require(boxed.size >= 16) { "Ciphertext shorter than Poly1305 tag" }
        val tag = boxed.copyOfRange(0, 16)
        val ciphertext = boxed.copyOfRange(16, boxed.size)
        val subkey = hsalsa20(nonce24.copyOfRange(0, 16), key32)
        val nonce8 = nonce24.copyOfRange(16, 24)
        val polyKey = salsa20Xor(ByteArray(32), nonce8, subkey)
        val expectedTag = poly1305Mac(ciphertext, polyKey)
        var diff = 0
        for (i in 0 until 16) diff = diff or (tag[i].toInt() xor expectedTag[i].toInt())
        require(diff == 0) { "Poly1305 authentication failed" }
        val padded = ByteArray(32 + ciphertext.size)
        System.arraycopy(ciphertext, 0, padded, 32, ciphertext.size)
        val plainPadded = salsa20Xor(padded, nonce8, subkey)
        return plainPadded.copyOfRange(32, plainPadded.size)
    }

    private fun hsalsa20(in16: ByteArray, key32: ByteArray): ByteArray {
        val x = IntArray(16)
        x[0] = le32(SIGMA, 0); x[5] = le32(SIGMA, 4); x[10] = le32(SIGMA, 8); x[15] = le32(SIGMA, 12)
        x[1] = le32(key32, 0); x[2] = le32(key32, 4); x[3] = le32(key32, 8); x[4] = le32(key32, 12)
        x[11] = le32(key32, 16); x[12] = le32(key32, 20); x[13] = le32(key32, 24); x[14] = le32(key32, 28)
        x[6] = le32(in16, 0); x[7] = le32(in16, 4); x[8] = le32(in16, 8); x[9] = le32(in16, 12)
        salsa20Rounds(x)
        val out = ByteArray(32)
        putLe32(out, 0, x[0]); putLe32(out, 4, x[5]); putLe32(out, 8, x[10]); putLe32(out, 12, x[15])
        putLe32(out, 16, x[6]); putLe32(out, 20, x[7]); putLe32(out, 24, x[8]); putLe32(out, 28, x[9])
        return out
    }

    private fun salsa20Xor(input: ByteArray, nonce8: ByteArray, key32: ByteArray): ByteArray {
        val out = ByteArray(input.size)
        val block = ByteArray(64)
        var counter = 0L
        var offset = 0
        while (offset < input.size) {
            val st = IntArray(16)
            st[0] = le32(SIGMA, 0); st[5] = le32(SIGMA, 4); st[10] = le32(SIGMA, 8); st[15] = le32(SIGMA, 12)
            st[1] = le32(key32, 0); st[2] = le32(key32, 4); st[3] = le32(key32, 8); st[4] = le32(key32, 12)
            st[11] = le32(key32, 16); st[12] = le32(key32, 20); st[13] = le32(key32, 24); st[14] = le32(key32, 28)
            st[6] = le32(nonce8, 0); st[7] = le32(nonce8, 4)
            st[8] = (counter and 0xFFFFFFFFL).toInt()
            st[9] = (counter ushr 32).toInt()
            val working = st.copyOf()
            salsa20Rounds(working)
            for (i in 0 until 16) putLe32(block, i * 4, working[i] + st[i])
            val take = minOf(64, input.size - offset)
            for (i in 0 until take) out[offset + i] = (input[offset + i].toInt() xor block[i].toInt()).toByte()
            offset += take
            counter++
        }
        return out
    }

    private fun salsa20Rounds(x: IntArray) {
        for (i in 0 until 10) {
            x[4] = x[4] xor rotl32(x[0] + x[12], 7); x[8] = x[8] xor rotl32(x[4] + x[0], 9)
            x[12] = x[12] xor rotl32(x[8] + x[4], 13); x[0] = x[0] xor rotl32(x[12] + x[8], 18)
            x[9] = x[9] xor rotl32(x[5] + x[1], 7); x[13] = x[13] xor rotl32(x[9] + x[5], 9)
            x[1] = x[1] xor rotl32(x[13] + x[9], 13); x[5] = x[5] xor rotl32(x[1] + x[13], 18)
            x[14] = x[14] xor rotl32(x[10] + x[6], 7); x[2] = x[2] xor rotl32(x[14] + x[10], 9)
            x[6] = x[6] xor rotl32(x[2] + x[14], 13); x[10] = x[10] xor rotl32(x[6] + x[2], 18)
            x[3] = x[3] xor rotl32(x[15] + x[11], 7); x[7] = x[7] xor rotl32(x[3] + x[15], 9)
            x[11] = x[11] xor rotl32(x[7] + x[3], 13); x[15] = x[15] xor rotl32(x[11] + x[7], 18)

            x[1] = x[1] xor rotl32(x[0] + x[3], 7); x[2] = x[2] xor rotl32(x[1] + x[0], 9)
            x[3] = x[3] xor rotl32(x[2] + x[1], 13); x[0] = x[0] xor rotl32(x[3] + x[2], 18)
            x[6] = x[6] xor rotl32(x[5] + x[4], 7); x[7] = x[7] xor rotl32(x[6] + x[5], 9)
            x[4] = x[4] xor rotl32(x[7] + x[6], 13); x[5] = x[5] xor rotl32(x[4] + x[7], 18)
            x[11] = x[11] xor rotl32(x[10] + x[9], 7); x[8] = x[8] xor rotl32(x[11] + x[10], 9)
            x[9] = x[9] xor rotl32(x[8] + x[11], 13); x[10] = x[10] xor rotl32(x[9] + x[8], 18)
            x[12] = x[12] xor rotl32(x[15] + x[14], 7); x[13] = x[13] xor rotl32(x[12] + x[15], 9)
            x[14] = x[14] xor rotl32(x[13] + x[12], 13); x[15] = x[15] xor rotl32(x[14] + x[13], 18)
        }
    }

    // ── Poly1305 (RFC 8439) ──────────────────────────────────────────────────

    private fun poly1305Mac(msg: ByteArray, key32: ByteArray): ByteArray {
        val rBytes = key32.copyOfRange(0, 16)
        rBytes[3] = (rBytes[3].toInt() and 15).toByte()
        rBytes[7] = (rBytes[7].toInt() and 15).toByte()
        rBytes[11] = (rBytes[11].toInt() and 15).toByte()
        rBytes[15] = (rBytes[15].toInt() and 15).toByte()
        rBytes[4] = (rBytes[4].toInt() and 252).toByte()
        rBytes[8] = (rBytes[8].toInt() and 252).toByte()
        rBytes[12] = (rBytes[12].toInt() and 252).toByte()

        val r = leBytesToBigInt(rBytes)
        val s = leBytesToBigInt(key32.copyOfRange(16, 32))
        val p1305 = BigInteger.ONE.shiftLeft(130).subtract(BigInteger.valueOf(5))
        var acc = BigInteger.ZERO
        var offset = 0
        while (offset < msg.size) {
            val len = minOf(16, msg.size - offset)
            val block = ByteArray(len + 1)
            System.arraycopy(msg, offset, block, 0, len)
            block[len] = 1
            val n = leBytesToBigInt(block)
            acc = acc.add(n).multiply(r).mod(p1305)
            offset += len
        }
        val tagInt = acc.add(s)
        val out = ByteArray(16)
        for (i in 0 until 16) {
            out[i] = tagInt.shiftRight(i * 8).and(BigInteger.valueOf(0xFF)).toByte()
        }
        return out
    }

    private fun leBytesToBigInt(b: ByteArray): BigInteger {
        val be = ByteArray(b.size) { i -> b[b.size - 1 - i] }
        return BigInteger(1, be)
    }

    // ── BLAKE2b (RFC 7693) ───────────────────────────────────────────────────

    private val BLAKE2B_IV = longArrayOf(
        0x6a09e667f3bcc908L, -0x4498517a7b3558c5L, 0x3c6ef372fe94f82bL, -0x5ab00ac5a0e2c90fL,
        0x510e527fade682d1L, -0x64fa9773d4c193e1L, 0x1f83d9abfb41bd6bL, 0x5be0cd19137e2179L,
    )

    private val BLAKE2B_SIGMA = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
        intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3),
        intArrayOf(11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4),
        intArrayOf(7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8),
        intArrayOf(9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13),
        intArrayOf(2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9),
        intArrayOf(12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11),
        intArrayOf(13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10),
        intArrayOf(6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5),
        intArrayOf(10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0),
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
        intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3),
    )

    internal fun blake2b(input: ByteArray, outLen: Int): ByteArray {
        val h = BLAKE2B_IV.copyOf()
        h[0] = h[0] xor (0x01010000L or outLen.toLong())
        var offset = 0
        var total = 0L
        while (true) {
            val remaining = input.size - offset
            val isLast = remaining <= 128
            val take = minOf(128, remaining)
            val block = ByteArray(128)
            if (take > 0) System.arraycopy(input, offset, block, 0, take)
            total += take.toLong()
            blake2bCompress(h, block, total, isLast)
            offset += take
            if (isLast) break
        }
        val out = ByteArray(outLen)
        for (i in 0 until outLen) {
            out[i] = ((h[i ushr 3] ushr ((i and 7) * 8)) and 0xFFL).toByte()
        }
        return out
    }

    private fun blake2bCompress(h: LongArray, block: ByteArray, t: Long, isLast: Boolean) {
        val m = LongArray(16) { i -> le64(block, i * 8) }
        val v = LongArray(16)
        for (i in 0 until 8) {
            v[i] = h[i]
            v[i + 8] = BLAKE2B_IV[i]
        }
        v[12] = v[12] xor t
        if (isLast) v[14] = v[14].inv()

        fun g(a: Int, b: Int, c: Int, d: Int, x: Long, y: Long) {
            v[a] = v[a] + v[b] + x
            v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 32)
            v[c] = v[c] + v[d]
            v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 24)
            v[a] = v[a] + v[b] + y
            v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 16)
            v[c] = v[c] + v[d]
            v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 63)
        }

        for (r in 0 until 12) {
            val s = BLAKE2B_SIGMA[r]
            g(0, 4, 8, 12, m[s[0]], m[s[1]])
            g(1, 5, 9, 13, m[s[2]], m[s[3]])
            g(2, 6, 10, 14, m[s[4]], m[s[5]])
            g(3, 7, 11, 15, m[s[6]], m[s[7]])
            g(0, 5, 10, 15, m[s[8]], m[s[9]])
            g(1, 6, 11, 12, m[s[10]], m[s[11]])
            g(2, 7, 8, 13, m[s[12]], m[s[13]])
            g(3, 4, 9, 14, m[s[14]], m[s[15]])
        }
        for (i in 0 until 8) h[i] = h[i] xor v[i] xor v[i + 8]
    }

    private fun rotl32(v: Int, n: Int): Int = (v shl n) or (v ushr (32 - n))

    private fun le32(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or
            ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun putLe32(b: ByteArray, o: Int, v: Int) {
        b[o] = (v and 0xFF).toByte()
        b[o + 1] = ((v ushr 8) and 0xFF).toByte()
        b[o + 2] = ((v ushr 16) and 0xFF).toByte()
        b[o + 3] = ((v ushr 24) and 0xFF).toByte()
    }

    private fun le64(b: ByteArray, o: Int): Long {
        var v = 0L
        for (i in 0 until 8) v = v or ((b[o + i].toLong() and 0xFFL) shl (i * 8))
        return v
    }
}
