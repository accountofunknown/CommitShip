package io.commitship.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import io.commitship.core.github.GitHubApiClient
import androidx.core.content.edit
import java.security.KeyStore
import java.security.UnrecoverableKeyException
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

    private fun encryptBlob(trimmed: String): String {
        val cipher = initEncryptCipher()
        val iv = cipher.iv
        val plainBytes = trimmed.toByteArray(Charsets.UTF_8)
        val ciphertext = try {
            cipher.doFinal(plainBytes)
        } finally {
            plainBytes.fill(0)
        }
        return Base64.encodeToString(iv, Base64.NO_WRAP) +
            ":" +
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)
    }

    private fun decryptBlob(encoded: String): String? = runCatching {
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
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    fun saveToken(rawToken: String) = synchronized(lock) {
        val trimmed = rawToken.trim()
        require(trimmed.isNotEmpty()) { "Token cannot be blank" }
        val encoded = encryptBlob(trimmed)
        prefs.edit { putString(KEY_PAT_BLOB, encoded) }
        cachedToken = trimmed
    }



    fun saveAccountToken(login: String, rawToken: String) = synchronized(lock) {
        val cleanLogin = login.trim()
        val trimmed = rawToken.trim()
        require(cleanLogin.isNotEmpty() && trimmed.isNotEmpty()) { "Account login and token cannot be blank" }
        val currentHost = prefs.getString(KEY_ACTIVE_HOST, "github.com") ?: "github.com"
        val accountId = accountIdFor(cleanLogin, currentHost)
        val encoded = encryptBlob(trimmed)
        val existing = prefs.getStringSet(KEY_ACCOUNT_LOGINS, emptySet()).orEmpty().toMutableSet()
        existing.add(accountId)
        prefs.edit {
            putString(KEY_PAT_BLOB, encoded)
            putString("$KEY_ACCOUNT_PREFIX${accountId.lowercase()}", encoded)
            putString("$KEY_ACCOUNT_HOST_PREFIX${accountId.lowercase()}", currentHost)
            putStringSet(KEY_ACCOUNT_LOGINS, existing)
            putString(KEY_ACTIVE_ACCOUNT, accountId)
        }
        cachedToken = trimmed
    }

    fun listSavedAccounts(): List<String> = synchronized(lock) {
        prefs.getStringSet(KEY_ACCOUNT_LOGINS, emptySet()).orEmpty().sortedBy { it.lowercase() }
    }

    fun switchAccount(login: String): Boolean = synchronized(lock) {
        val cleanLogin = login.trim()
        val encoded = prefs.getString("$KEY_ACCOUNT_PREFIX${cleanLogin.lowercase()}", null)
            ?: return@synchronized false
        val plain = decryptBlob(encoded) ?: return@synchronized false
        val fallbackHost = fallbackHostForAccountId(cleanLogin)
        val acctHost = prefs.getString("$KEY_ACCOUNT_HOST_PREFIX${cleanLogin.lowercase()}", fallbackHost) ?: fallbackHost
        prefs.edit {
            putString(KEY_PAT_BLOB, encoded)
            putString(KEY_ACTIVE_ACCOUNT, cleanLogin)
            putString(KEY_ACTIVE_HOST, acctHost)
        }
        cachedToken = plain
        true
    }

    fun removeAccount(login: String): String? = synchronized(lock) {
        val cleanLogin = login.trim()
        val remaining = prefs.getStringSet(KEY_ACCOUNT_LOGINS, emptySet())
            .orEmpty()
            .filterNot { it.equals(cleanLogin, ignoreCase = true) }
            .toMutableSet()
        val wasActive = prefs.getString(KEY_ACTIVE_ACCOUNT, null).equals(cleanLogin, ignoreCase = true)
        prefs.edit {
            remove("$KEY_ACCOUNT_PREFIX${cleanLogin.lowercase()}")
            remove("$KEY_ACCOUNT_HOST_PREFIX${cleanLogin.lowercase()}")
            putStringSet(KEY_ACCOUNT_LOGINS, remaining)
        }
        if (!wasActive) return@synchronized prefs.getString(KEY_ACTIVE_ACCOUNT, null)
        val next = remaining.sortedBy { it.lowercase() }.firstOrNull()
        if (next != null && switchAccount(next)) {
            next
        } else {
            clearToken()
            null
        }
    }


    fun saveAccountHost(login: String, host: String) = synchronized(lock) {
        val cleanLogin = login.trim()
        val displayHost = displayHostFromUrl(host)
        prefs.edit {
            putString("$KEY_ACCOUNT_HOST_PREFIX${cleanLogin.lowercase()}", displayHost)
            putString(KEY_ACTIVE_HOST, displayHost)
        }
    }

    fun setActiveHost(host: String): String = synchronized(lock) {
        val displayHost = displayHostFromUrl(host)
        prefs.edit {
            putString(KEY_ACTIVE_HOST, displayHost)
        }
        displayHost
    }

    /**
     * Clears only the active session token without deleting other saved accounts from the vault.
     * Used when switching to a different GitHub/GHES host so a previous host's PAT is never sent there.
     */
    fun clearActiveSession() = synchronized(lock) {
        cachedToken = null
        prefs.edit {
            remove(KEY_PAT_BLOB)
            remove(KEY_ACTIVE_ACCOUNT)
        }
    }

    fun getActiveHost(): String = synchronized(lock) {
        val activeLogin = prefs.getString(KEY_ACTIVE_ACCOUNT, null)
        val acctHost = if (!activeLogin.isNullOrBlank()) {
            prefs.getString("$KEY_ACCOUNT_HOST_PREFIX${activeLogin.lowercase()}", null)
        } else null
        acctHost ?: prefs.getString(KEY_ACTIVE_HOST, "github.com") ?: "github.com"
    }

    fun getActiveApiBaseUrl(): String =
        runCatching { GitHubApiClient.normalizeApiBaseUrl(getActiveHost()) }
            .getOrDefault(GitHubApiClient.BASE_URL)

    fun listAccountHosts(): Map<String, String> = synchronized(lock) {
        listSavedAccounts().associateWith { accountId ->
            val fallbackHost = fallbackHostForAccountId(accountId)
            prefs.getString("$KEY_ACCOUNT_HOST_PREFIX${accountId.lowercase()}", fallbackHost) ?: fallbackHost
        }
    }

    private fun initEncryptCipher(): Cipher {
        return try {
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            }
        } catch (e: Exception) {
            // Only regenerate the Keystore key on permanent key invalidation; never wipe saved
            // accounts on transient Keystore/binder/provider errors.
            if (!isPermanentKeyInvalidation(e)) throw e
            clearEncryptedBlobsOnly()
            deleteSecretKeyQuietly()
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            }
        }
    }

    private fun clearEncryptedBlobsOnly() {
        cachedToken = null
        val savedAccounts = prefs.getStringSet(KEY_ACCOUNT_LOGINS, emptySet()).orEmpty()
        prefs.edit {
            remove(KEY_PAT_BLOB)
            remove(KEY_ACTIVE_ACCOUNT)
            remove(KEY_ACCOUNT_LOGINS)
            savedAccounts.forEach { accountId ->
                remove("$KEY_ACCOUNT_PREFIX${accountId.lowercase()}")
                remove("$KEY_ACCOUNT_HOST_PREFIX${accountId.lowercase()}")
            }
        }
    }

    fun getToken(): String? = synchronized(lock) {
        cachedToken?.let { return@synchronized it }
        val encoded = prefs.getString(KEY_PAT_BLOB, null) ?: return@synchronized null
        decryptBlob(encoded)?.also { cachedToken = it }
    }

    fun hasToken(): Boolean = !getToken().isNullOrBlank()

    fun clearToken() = synchronized(lock) {
        cachedToken = null
        prefs.edit { clear() }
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
        internal fun accountIdFor(login: String, host: String): String {
            val cleanLogin = login.trim()
            val cleanHost = host.trim().lowercase().ifBlank { "github.com" }
            return if (cleanHost == "github.com") cleanLogin else "$cleanLogin@$cleanHost"
        }

        internal fun displayHostFromUrl(host: String): String {
            val normalized = GitHubApiClient.normalizeApiBaseUrl(host)
            return if (normalized == GitHubApiClient.BASE_URL) {
                "github.com"
            } else {
                normalized.removePrefix("https://").substringBefore('/')
            }
        }

        internal fun fallbackHostForAccountId(accountId: String): String =
            accountId.substringAfter('@', "github.com").ifBlank { "github.com" }

        internal fun isPermanentKeyInvalidation(error: Throwable): Boolean {
            var current: Throwable? = error
            var depth = 0
            while (current != null && depth < 4) {
                if (current is KeyPermanentlyInvalidatedException || current is UnrecoverableKeyException) {
                    return true
                }
                current = current.cause
                depth++
            }
            return false
        }

        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "commitship_pat_aes256_gcm_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFS_NAME = "commitship_secure_vault"
        private const val KEY_PAT_BLOB = "encrypted_pat"
        private const val KEY_ACCOUNT_LOGINS = "saved_account_logins"
        private const val KEY_ACTIVE_ACCOUNT = "active_account_login"
        private const val KEY_ACCOUNT_PREFIX = "encrypted_pat_acct_"
        private const val KEY_ACCOUNT_HOST_PREFIX = "account_host_"
        private const val KEY_ACTIVE_HOST = "active_ghes_host"
    }
}
