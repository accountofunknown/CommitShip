package io.commitship.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.commitship.app.security.SecureTokenStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecureTokenStoreInstrumentedTest {

    private lateinit var context: Context
    private lateinit var store: SecureTokenStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = SecureTokenStore(context)
        store.clearToken()
    }

    @After
    fun tearDown() {
        store.clearToken()
    }

    @Test
    fun saveAndReadToken_encryptsAtRestWithRealAndroidKeystore() {
        val secretPat = "ghp_InstrumentedKeystoreRoundTrip1234567890"
        store.saveToken(secretPat)

        assertTrue(store.hasToken())
        assertEquals(secretPat, store.getToken())

        // Verify a fresh store instance (cold cache) decrypts identically from AndroidKeyStore
        val freshStore = SecureTokenStore(context)
        assertEquals(secretPat, freshStore.getToken())

        // Verify raw SharedPreferences stores the encrypted IV:ciphertext blob and never plaintext
        val rawPrefs = context.getSharedPreferences("commitship_secure_vault", Context.MODE_PRIVATE)
        val storedBlob = rawPrefs.getString("encrypted_pat", null)
        assertNotNull(storedBlob)
        assertFalse(storedBlob!!.contains(secretPat))
        assertTrue(storedBlob.contains(":"))
        assertTrue(rawPrefs.all.values.none { it.toString().contains(secretPat) })
    }

    @Test
    fun multiAccountHostScoping_isolatesSameUsernameOnCloudAndGhes() {
        store.setActiveHost("github.com")
        store.saveAccountToken("alice", "ghp_cloud_token_123")

        // Switching host clears active session without erasing saved vault accounts
        store.setActiveHost("https://git.corp.dev/api/v3")
        store.clearActiveSession()
        assertNull(store.getToken())
        assertEquals(listOf("alice"), store.listSavedAccounts())

        // Save identical username on GHES host
        store.saveAccountToken("alice", "ghp_ghes_token_456")
        assertEquals(listOf("alice", "alice@git.corp.dev"), store.listSavedAccounts())
        assertEquals("git.corp.dev", store.getActiveHost())
        assertEquals("ghp_ghes_token_456", store.getToken())

        // Switch back to github.com account and verify host + token isolation
        assertTrue(store.switchAccount("alice"))
        assertEquals("github.com", store.getActiveHost())
        assertEquals("ghp_cloud_token_123", store.getToken())

        // Switch back to GHES account
        assertTrue(store.switchAccount("alice@git.corp.dev"))
        assertEquals("git.corp.dev", store.getActiveHost())
        assertEquals("ghp_ghes_token_456", store.getToken())
    }

    @Test
    fun removeAccount_promotesRemainingAccountAndClearsVaultWhenEmpty() {
        store.setActiveHost("github.com")
        store.saveAccountToken("alice", "ghp_token_a")
        store.saveAccountToken("bob", "ghp_token_b")

        val next = store.removeAccount("bob")
        assertEquals("alice", next)
        assertEquals("ghp_token_a", store.getToken())

        val last = store.removeAccount("alice")
        assertNull(last)
        assertFalse(store.hasToken())
        assertTrue(store.listSavedAccounts().isEmpty())
    }
}
