package io.commitship.core.github

import java.security.SecureRandom
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

/**
 * Pure-Kotlin, constant-time implementation of libsodium's `crypto_box_seal`
 * (X25519 + BLAKE2b-192 + XSalsa20-Poly1305) for encrypting GitHub Actions Secrets
 * (`PUT /repos/{owner}/{repo}/actions/secrets/{name}`) with zero native JNI dependencies
 * (100% F-Droid reproducible across all ABIs) and zero `BigInteger` secret math.
 */
object SealedBoxCrypto {

    private val BASE_POINT = ByteArray(32).apply { this[0] = 9 }
    private val SIGMA = "expand 32-byte k".toByteArray(Charsets.US_ASCII)
    private val GF_121665 = LongArray(16).apply {
        this[0] = 0xDB41L
        this[1] = 1L
    }

    /**
     * Encrypts [plaintext] using libsodium `crypto_box_seal` with the 32-byte X25519 [recipientPublicKeyBase64]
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
        esk.fill(0)
        sharedKey.fill(0)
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
        return try {
            xsalsa20Poly1305Decrypt(boxed, nonce, sharedKey)
        } finally {
            sharedKey.fill(0)
        }
    }

    internal fun x25519PublicKey(secretKey: ByteArray): ByteArray = x25519(secretKey, BASE_POINT)

    // ── Constant-Time RFC 7748 X25519 (TweetNaCl 16-limb GF(2^255 - 19)) ─────

    internal fun x25519(scalar: ByteArray, uBytes: ByteArray): ByteArray {
        val z = clampScalar(scalar)
        val x = unpack25519(uBytes)
        var a = LongArray(16).apply { this[0] = 1L }
        var b = x.copyOf()
        var c = LongArray(16)
        var d = LongArray(16).apply { this[0] = 1L }

        for (i in 254 downTo 0) {
            val r = (z[i ushr 3].toInt() ushr (i and 7)) and 1
            sel25519(a, b, r)
            sel25519(c, d, r)
            var e = gfAdd(a, c)
            a = gfSub(a, c)
            c = gfAdd(b, d)
            b = gfSub(b, d)
            d = gfSqr(e)
            val f = gfSqr(a)
            a = gfMul(c, a)
            c = gfMul(b, e)
            e = gfAdd(a, c)
            a = gfSub(a, c)
            b = gfSqr(a)
            c = gfSub(d, f)
            a = gfMul(c, GF_121665)
            a = gfAdd(a, d)
            c = gfMul(c, a)
            a = gfMul(d, f)
            d = gfMul(b, x)
            b = gfSqr(e)
            sel25519(a, b, r)
            sel25519(c, d, r)
        }
        z.fill(0)
        return pack25519(gfMul(a, inv25519(c)))
    }

    private fun clampScalar(s: ByteArray): ByteArray {
        val k = s.copyOf(32)
        k[0] = (k[0].toInt() and 248).toByte()
        k[31] = ((k[31].toInt() and 127) or 64).toByte()
        return k
    }

    private fun car25519(o: LongArray) {
        for (i in 0 until 16) {
            o[i] += 1L shl 16
            val c = o[i] shr 16
            if (i < 15) {
                o[i + 1] += c - 1L
            } else {
                o[0] += 38L * (c - 1L)
            }
            o[i] -= c shl 16
        }
    }

    private fun sel25519(p: LongArray, q: LongArray, b: Int) {
        val c = (b - 1).toLong().inv()
        for (i in 0 until 16) {
            val t = c and (p[i] xor q[i])
            p[i] = p[i] xor t
            q[i] = q[i] xor t
        }
    }

    private fun unpack25519(n: ByteArray): LongArray {
        val o = LongArray(16)
        for (i in 0 until 16) {
            o[i] = (n[2 * i].toLong() and 0xFFL) + ((n[2 * i + 1].toLong() and 0xFFL) shl 8)
        }
        o[15] = o[15] and 0x7FFFL
        return o
    }

    private fun pack25519(n: LongArray): ByteArray {
        val t = n.copyOf()
        car25519(t)
        car25519(t)
        car25519(t)
        val m = LongArray(16)
        repeat(2) {
            m[0] = t[0] - 0xFFEDL
            for (i in 1 until 15) {
                m[i] = t[i] - 0xFFFFL - ((m[i - 1] shr 16) and 1L)
                m[i - 1] = m[i - 1] and 0xFFFFL
            }
            m[15] = t[15] - 0x7FFFL - ((m[14] shr 16) and 1L)
            val b = ((m[15] shr 16) and 1L).toInt()
            m[14] = m[14] and 0xFFFFL
            sel25519(t, m, 1 - b)
        }
        val out = ByteArray(32)
        for (i in 0 until 16) {
            out[2 * i] = (t[i] and 0xFFL).toByte()
            out[2 * i + 1] = ((t[i] shr 8) and 0xFFL).toByte()
        }
        return out
    }

    private fun gfAdd(a: LongArray, b: LongArray): LongArray = LongArray(16) { i -> a[i] + b[i] }

    private fun gfSub(a: LongArray, b: LongArray): LongArray = LongArray(16) { i -> a[i] - b[i] }

    private fun gfMul(a: LongArray, b: LongArray): LongArray {
        val t = LongArray(31)
        for (i in 0 until 16) {
            for (j in 0 until 16) {
                t[i + j] += a[i] * b[j]
            }
        }
        for (i in 0 until 15) {
            t[i] += 38L * t[i + 16]
        }
        val o = LongArray(16) { i -> t[i] }
        car25519(o)
        car25519(o)
        return o
    }

    private fun gfSqr(a: LongArray): LongArray = gfMul(a, a)

    private fun inv25519(i: LongArray): LongArray {
        var c = i.copyOf()
        for (a in 253 downTo 0) {
            c = gfSqr(c)
            if (a != 2 && a != 4) {
                c = gfMul(c, i)
            }
        }
        return c
    }

    // ── NaCl box_beforenm (HSalsa20) & XSalsa20-Poly1305 ─────────────────────

    private fun boxBeforeNm(pk: ByteArray, sk: ByteArray): ByteArray {
        val raw = x25519(sk, pk)
        return try {
            hsalsa20(ByteArray(16), raw)
        } finally {
            raw.fill(0)
        }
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
        subkey.fill(0)
        polyKey.fill(0)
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
        polyKey.fill(0)
        var diff = 0
        for (i in 0 until 16) diff = diff or (tag[i].toInt() xor expectedTag[i].toInt())
        if (diff != 0) {
            subkey.fill(0)
            throw IllegalArgumentException("Poly1305 authentication failed")
        }
        val padded = ByteArray(32 + ciphertext.size)
        System.arraycopy(ciphertext, 0, padded, 32, ciphertext.size)
        val plainPadded = salsa20Xor(padded, nonce8, subkey)
        subkey.fill(0)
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

    // ── Constant-Time Poly1305 (Donna 5x26-bit limbs, RFC 8439) ──────────────

    internal fun poly1305Mac(msg: ByteArray, key32: ByteArray): ByteArray {
        val r0 = le32Unsigned(key32, 0) and 0x3FFFFFFL
        val r1 = (le32Unsigned(key32, 3) ushr 2) and 0x3FFFF03L
        val r2 = (le32Unsigned(key32, 6) ushr 4) and 0x3FFC0FFL
        val r3 = (le32Unsigned(key32, 9) ushr 6) and 0x3F03FFFL
        val r4 = (le32Unsigned(key32, 12) ushr 8) and 0x00FFFFFL

        val s1 = r1 * 5L
        val s2 = r2 * 5L
        val s3 = r3 * 5L
        val s4 = r4 * 5L

        var h0 = 0L
        var h1 = 0L
        var h2 = 0L
        var h3 = 0L
        var h4 = 0L

        val block = ByteArray(17)
        var offset = 0
        while (offset < msg.size) {
            val rem = minOf(16, msg.size - offset)
            block.fill(0)
            System.arraycopy(msg, offset, block, 0, rem)
            block[rem] = 1

            h0 += le32Unsigned(block, 0) and 0x3FFFFFFL
            h1 += (le32Unsigned(block, 3) ushr 2) and 0x3FFFFFFL
            h2 += (le32Unsigned(block, 6) ushr 4) and 0x3FFFFFFL
            h3 += (le32Unsigned(block, 9) ushr 6) and 0x3FFFFFFL
            h4 += (le32Unsigned(block, 12) ushr 8) or ((block[16].toLong() and 0xFFL) shl 24)

            val d0 = h0 * r0 + h1 * s4 + h2 * s3 + h3 * s2 + h4 * s1
            var d1 = h0 * r1 + h1 * r0 + h2 * s4 + h3 * s3 + h4 * s2
            var d2 = h0 * r2 + h1 * r1 + h2 * r0 + h3 * s4 + h4 * s3
            var d3 = h0 * r3 + h1 * r2 + h2 * r1 + h3 * r0 + h4 * s4
            var d4 = h0 * r4 + h1 * r3 + h2 * r2 + h3 * r1 + h4 * r0

            var c = d0 ushr 26; h0 = d0 and 0x3FFFFFFL
            d1 += c; c = d1 ushr 26; h1 = d1 and 0x3FFFFFFL
            d2 += c; c = d2 ushr 26; h2 = d2 and 0x3FFFFFFL
            d3 += c; c = d3 ushr 26; h3 = d3 and 0x3FFFFFFL
            d4 += c; c = d4 ushr 26; h4 = d4 and 0x3FFFFFFL
            h0 += c * 5L; c = h0 ushr 26; h0 = h0 and 0x3FFFFFFL
            h1 += c

            offset += rem
        }

        // Full carry propagation
        var c = h1 ushr 26; h1 = h1 and 0x3FFFFFFL
        h2 += c; c = h2 ushr 26; h2 = h2 and 0x3FFFFFFL
        h3 += c; c = h3 ushr 26; h3 = h3 and 0x3FFFFFFL
        h4 += c; c = h4 ushr 26; h4 = h4 and 0x3FFFFFFL
        h0 += c * 5L; c = h0 ushr 26; h0 = h0 and 0x3FFFFFFL
        h1 += c

        // Compute g = h + 5 - 2^130
        var g0 = h0 + 5L; c = g0 ushr 26; g0 = g0 and 0x3FFFFFFL
        var g1 = h1 + c; c = g1 ushr 26; g1 = g1 and 0x3FFFFFFL
        var g2 = h2 + c; c = g2 ushr 26; g2 = g2 and 0x3FFFFFFL
        var g3 = h3 + c; c = g3 ushr 26; g3 = g3 and 0x3FFFFFFL
        var g4 = h4 + c - (1L shl 26)

        // Constant-time select: mask = -1L if g4 < 0 (keep h), 0L if g4 >= 0 (use g)
        val mask = g4 shr 63
        val invMask = mask.inv()
        h0 = (h0 and mask) or (g0 and invMask)
        h1 = (h1 and mask) or (g1 and invMask)
        h2 = (h2 and mask) or (g2 and invMask)
        h3 = (h3 and mask) or (g3 and invMask)
        h4 = (h4 and mask) or (g4 and invMask)

        // Pack 128-bit h and add pad s = key32[16..31]
        val f0 = (h0 or (h1 shl 26)) and 0xFFFFFFFFL
        val f1 = ((h1 ushr 6) or (h2 shl 20)) and 0xFFFFFFFFL
        val f2 = ((h2 ushr 12) or (h3 shl 14)) and 0xFFFFFFFFL
        val f3 = ((h3 ushr 18) or (h4 shl 8)) and 0xFFFFFFFFL

        val t0 = f0 + le32Unsigned(key32, 16)
        val t1 = f1 + le32Unsigned(key32, 20) + (t0 ushr 32)
        val t2 = f2 + le32Unsigned(key32, 24) + (t1 ushr 32)
        val t3 = f3 + le32Unsigned(key32, 28) + (t2 ushr 32)

        val out = ByteArray(16)
        putLe32(out, 0, t0.toInt())
        putLe32(out, 4, t1.toInt())
        putLe32(out, 8, t2.toInt())
        putLe32(out, 12, t3.toInt())
        return out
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

    private fun le32Unsigned(b: ByteArray, o: Int): Long = le32(b, o).toLong() and 0xFFFFFFFFL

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
