package com.codewiththiru.platform.android.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Lightweight, zero-dependency replacement for deprecated `androidx.security:security-crypto`
 * `EncryptedSharedPreferences`.
 *
 * Values are encrypted using AES-256-GCM backed by Android Keystore and stored Base64-encoded
 * (`[12-byte IV][ciphertext + 128-bit auth tag]`) in private [SharedPreferences].
 */
class KeystoreEncryptedStore(
    context: Context,
    private val prefsName: String,
    private val keyAlias: String = "cwt_aes256_gcm_$prefsName",
    private val keyProvider: (() -> SecretKey)? = null,
    private val migrateLegacyEncryptedPrefs: Boolean = true,
) {
    private val appContext: Context = context.applicationContext ?: context
    private val keyLock = Any()
    private val storagePrefsName: String = if (migrateLegacyEncryptedPrefs) "${prefsName}_v2" else prefsName

    @Volatile
    private var migrationAttempted: Boolean = false

    private val rawPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(storagePrefsName, Context.MODE_PRIVATE)
    }

    private val prefs: SharedPreferences
        get() {
            if (migrateLegacyEncryptedPrefs && !migrationAttempted) {
                synchronized(keyLock) {
                    if (!migrationAttempted) {
                        migrationAttempted = true
                        EncryptedPrefsMigration.migrateIfNeeded(
                            context = appContext,
                            legacyPrefsName = prefsName,
                            target = this,
                        )
                    }
                }
            }
            return rawPrefs
        }

    private fun resolveSecretKey(): SecretKey =
        keyProvider?.invoke() ?: synchronized(keyLock) {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(keyAlias, null) as? SecretKey
            if (existing != null) {
                return@synchronized existing
            }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec =
                KeyGenParameterSpec
                    .Builder(
                        keyAlias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_SIZE_BITS)
                    .build()
            generator.init(spec)
            generator.generateKey()
        }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, resolveSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > GCM_IV_LENGTH_BYTES) { "Encrypted payload is too short" }
        val iv = combined.copyOfRange(0, GCM_IV_LENGTH_BYTES)
        val ciphertext = combined.copyOfRange(GCM_IV_LENGTH_BYTES, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, resolveSecretKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    fun putString(
        key: String,
        value: String,
    ) {
        prefs.edit().putString(key, encrypt(value)).apply()
    }

    fun getString(
        key: String,
        defaultValue: String? = null,
    ): String? {
        val encoded = prefs.getString(key, null) ?: return defaultValue
        return try {
            decrypt(encoded)
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "Failed to decrypt value for '$key' in '$prefsName'; removing corrupted entry.", e)
            prefs.edit().remove(key).apply()
            defaultValue
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Malformed encrypted value for '$key' in '$prefsName'; removing corrupted entry.", e)
            prefs.edit().remove(key).apply()
            defaultValue
        }
    }

    fun putBoolean(
        key: String,
        value: Boolean,
    ) = putString(key, value.toString())

    fun getBoolean(
        key: String,
        defaultValue: Boolean = false,
    ): Boolean = getString(key)?.toBooleanStrictOrNull() ?: defaultValue

    fun putInt(
        key: String,
        value: Int,
    ) = putString(key, value.toString())

    fun getInt(
        key: String,
        defaultValue: Int = 0,
    ): Int = getString(key)?.toIntOrNull() ?: defaultValue

    fun putLong(
        key: String,
        value: Long,
    ) = putString(key, value.toString())

    fun getLong(
        key: String,
        defaultValue: Long = 0L,
    ): Long = getString(key)?.toLongOrNull() ?: defaultValue

    fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    fun contains(key: String): Boolean = prefs.contains(key)

    companion object {
        private const val TAG = "KeystoreEncryptedStore"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_SIZE_BITS = 256
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}
