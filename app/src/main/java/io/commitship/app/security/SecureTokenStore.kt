package io.commitship.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and stores the GitHub Personal Access Token at rest using an Android Keystore
 * AES-256-GCM key. Never persists plaintext tokens to disk.
 */
class SecureTokenStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private val lock = Any()

    @Volatile
    private var cachedToken: String? = null

    fun saveToken(rawToken: String) = synchronized(lock) {
        val trimmed = rawToken.trim()
        require(trimmed.isNotEmpty()) { "Token cannot be blank" }

        val cipher = initEncryptCipher()
        val iv = cipher.iv
        val plainBytes = trimmed.toByteArray(Charsets.UTF_8)
        val ciphertext = try {
            cipher.doFinal(plainBytes)
        } finally {
            plainBytes.fill(0)
        }

        val encoded = Base64.encodeToString(iv, Base64.NO_WRAP) +
            ":" +
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)

        prefs.edit { putString(KEY_PAT_BLOB, encoded) }
        cachedToken = trimmed
    }

    private fun initEncryptCipher(): Cipher {
        return try {
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            }
        } catch (_: Exception) {
            // Recover cleanly if an existing Keystore entry was invalidated by OS/lock-screen changes.
            deleteSecretKeyQuietly()
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            }
        }
    }

    fun getToken(): String? = synchronized(lock) {
        cachedToken?.let { return@synchronized it }
        val encoded = prefs.getString(KEY_PAT_BLOB, null) ?: return@synchronized null
        runCatching {
            val parts = encoded.split(":", limit = 2)
            if (parts.size != 2) return@runCatching null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateSecretKey(),
                GCMParameterSpec(GCM_TAG_BITS, iv),
            )
            val plain = String(cipher.doFinal(ciphertext), Charsets.UTF_8)
            cachedToken = plain
            plain
        }.getOrNull()
    }

    fun hasToken(): Boolean = !getToken().isNullOrBlank()

    fun clearToken() = synchronized(lock) {
        cachedToken = null
        prefs.edit { remove(KEY_PAT_BLOB) }
        deleteSecretKeyQuietly()
    }

    private fun deleteSecretKeyQuietly() {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE,
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "commitship_pat_aes256_gcm_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFS_NAME = "commitship_secure_vault"
        private const val KEY_PAT_BLOB = "encrypted_pat"
    }
}
