package com.codewiththiru.platform.android.security

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeystoreEncryptedStoreTest {
    private lateinit var context: Context
    private lateinit var secretKey: SecretKey
    private lateinit var store: KeystoreEncryptedStore

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.deleteSharedPreferences(PREFS_NAME)
        val generator = KeyGenerator.getInstance("AES").apply { init(256) }
        secretKey = generator.generateKey()
        store =
            KeystoreEncryptedStore(
                context = context,
                prefsName = PREFS_NAME,
                keyProvider = { secretKey },
                migrateLegacyEncryptedPrefs = false,
            )
    }

    @Test
    fun roundTripPrimitivesAndStrings() {
        store.putString("token", "secret-value")
        store.putBoolean("enabled", true)
        store.putInt("count", 42)
        store.putLong("timestamp", 1_700_000_000_000L)

        assertTrue(store.contains("token"))
        assertEquals("secret-value", store.getString("token"))
        assertEquals(true, store.getBoolean("enabled"))
        assertEquals(42, store.getInt("count"))
        assertEquals(1_700_000_000_000L, store.getLong("timestamp"))
    }

    @Test
    fun storedValueIsNotPlaintext() {
        store.putString("token", "super-secret")
        val raw =
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString("token", null)
        assertTrue(raw != null && raw != "super-secret")
    }

    @Test
    fun corruptedEntryReturnsDefaultAndIsRemoved() {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("broken", "not-valid-base64!!!")
            .commit()

        assertEquals("fallback", store.getString("broken", "fallback"))
        assertFalse(store.contains("broken"))
    }

    @Test
    fun removeAndClearWork() {
        store.putString("a", "1")
        store.putString("b", "2")
        store.remove("a")
        assertNull(store.getString("a"))
        assertEquals("2", store.getString("b"))

        store.clear()
        assertNull(store.getString("b"))
    }

    companion object {
        private const val PREFS_NAME = "test_encrypted_store"
    }
}
