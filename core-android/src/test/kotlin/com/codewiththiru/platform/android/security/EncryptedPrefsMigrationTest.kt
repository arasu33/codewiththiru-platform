package com.codewiththiru.platform.android.security

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class EncryptedPrefsMigrationTest {
    private lateinit var context: Context
    private lateinit var secretKey: SecretKey
    private lateinit var targetStore: KeystoreEncryptedStore

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.deleteSharedPreferences(LEGACY_PREFS)
        context.deleteSharedPreferences(TARGET_PREFS)
        secretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        targetStore =
            KeystoreEncryptedStore(
                context = context,
                prefsName = TARGET_PREFS,
                keyProvider = { secretKey },
                migrateLegacyEncryptedPrefs = false,
            )
    }

    @Test
    fun migratesSupportedTypesAndSkipsKeysetMetadata() {
        val legacy = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        legacy
            .edit()
            .putString("token", "legacy-token")
            .putBoolean("dark_mode", true)
            .putInt("retry_count", 7)
            .putLong("last_sync", 99_999L)
            .putString("__androidx_security_crypto_encrypted_prefs_key_keyset__", "ignore-me")
            .commit()

        val migrated =
            EncryptedPrefsMigration.migrateIfNeeded(
                context = context,
                legacyPrefsName = LEGACY_PREFS,
                target = targetStore,
                deleteLegacyFile = true,
                legacyPrefsProvider = { _, _ -> legacy },
            )

        assertEquals(4, migrated)
        assertEquals("legacy-token", targetStore.getString("token"))
        assertEquals(true, targetStore.getBoolean("dark_mode"))
        assertEquals(7, targetStore.getInt("retry_count"))
        assertEquals(99_999L, targetStore.getLong("last_sync"))
        assertFalse(targetStore.contains("__androidx_security_crypto_encrypted_prefs_key_keyset__"))

        // Second call must be a no-op because sentinel is set
        val secondRun =
            EncryptedPrefsMigration.migrateIfNeeded(
                context = context,
                legacyPrefsName = LEGACY_PREFS,
                target = targetStore,
                legacyPrefsProvider = { _, _ -> legacy },
            )
        assertEquals(0, secondRun)
    }

    @Test
    fun doesNotOverwriteExistingKeysInTargetStore() {
        targetStore.putString("token", "new-token")
        val legacy = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        legacy
            .edit()
            .putString("token", "old-token")
            .putString("extra", "value")
            .commit()

        val migrated =
            EncryptedPrefsMigration.migrateIfNeeded(
                context = context,
                legacyPrefsName = LEGACY_PREFS,
                target = targetStore,
                legacyPrefsProvider = { _, _ -> legacy },
            )

        assertEquals(1, migrated)
        assertEquals("new-token", targetStore.getString("token"))
        assertEquals("value", targetStore.getString("extra"))
    }

    @Test
    fun handlesThrowingLegacyProviderSafely() {
        val migrated =
            EncryptedPrefsMigration.migrateIfNeeded(
                context = context,
                legacyPrefsName = LEGACY_PREFS,
                target = targetStore,
                legacyPrefsProvider = { _, _ -> error("Keystore invalidated") },
            )

        assertEquals(0, migrated)
        assertTrue(targetStore.contains("__cwt_legacy_prefs_migrated_v1"))
    }

    companion object {
        private const val LEGACY_PREFS = "legacy_encrypted_test_prefs"
        private const val TARGET_PREFS = "target_encrypted_test_prefs"
    }
}
