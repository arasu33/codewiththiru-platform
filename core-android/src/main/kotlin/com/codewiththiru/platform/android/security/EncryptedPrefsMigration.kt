package com.codewiththiru.platform.android.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.io.File
import java.security.GeneralSecurityException

/**
 * One-time, zero-dependency migration helper that copies persisted values from a legacy
 * `androidx.security:security-crypto` `EncryptedSharedPreferences` store into a
 * [KeystoreEncryptedStore].
 *
 * If the consumer app still has `androidx.security:security-crypto` on its classpath during
 * an upgrade release, legacy entries are opened via reflection, re-encrypted with
 * [KeystoreEncryptedStore] (AES-256-GCM), and optionally deleted. When `security-crypto` is
 * absent or the legacy file is unreadable, migration fails safely without crashing.
 */
object EncryptedPrefsMigration {
    private const val TAG = "EncryptedPrefsMigration"
    private const val MIGRATION_SENTINEL_KEY = "__cwt_legacy_prefs_migrated_v1"
    private const val LEGACY_KEYSET_PREFIX = "__androidx_security_crypto_"

    /**
     * Migrates entries from [legacyPrefsName] into [target] at most once.
     *
     * @param context Android context (converted to `applicationContext`).
     * @param legacyPrefsName File name used previously by `EncryptedSharedPreferences`.
     * @param target Destination [KeystoreEncryptedStore].
     * @param deleteLegacyFile If `true`, deletes the legacy XML file after migration finishes.
     * @param legacyPrefsProvider Optional factory for opening legacy [SharedPreferences]
     *   (defaults to reflection against `androidx.security.crypto.EncryptedSharedPreferences`).
     * @return Number of migrated entries (`0` if already migrated, no legacy file exists, or unavailable).
     */
    fun migrateIfNeeded(
        context: Context,
        legacyPrefsName: String,
        target: KeystoreEncryptedStore,
        deleteLegacyFile: Boolean = true,
        legacyPrefsProvider: ((Context, String) -> SharedPreferences?)? = null,
    ): Int {
        if (target.contains(MIGRATION_SENTINEL_KEY)) return 0

        val appContext = context.applicationContext ?: context
        val migratedCount =
            if (legacyPrefsProvider == null && !hasLegacyPrefsFile(appContext, legacyPrefsName)) {
                0
            } else {
                performMigration(appContext, legacyPrefsName, target, deleteLegacyFile, legacyPrefsProvider)
            }

        target.putBoolean(MIGRATION_SENTINEL_KEY, true)
        if (migratedCount > 0) {
            Log.i(TAG, "Migrated $migratedCount entries from legacy '$legacyPrefsName' to KeystoreEncryptedStore.")
        }
        return migratedCount
    }

    @Suppress("TooGenericExceptionCaught")
    private fun performMigration(
        appContext: Context,
        legacyPrefsName: String,
        target: KeystoreEncryptedStore,
        deleteLegacyFile: Boolean,
        legacyPrefsProvider: ((Context, String) -> SharedPreferences?)?,
    ): Int =
        try {
            val legacyPrefs =
                legacyPrefsProvider?.invoke(appContext, legacyPrefsName)
                    ?: openLegacyEncryptedPrefsReflectively(appContext, legacyPrefsName)
            val count = legacyPrefs?.let { copyAllEntries(it, target) } ?: 0
            if (legacyPrefs != null && deleteLegacyFile) {
                runCatching { appContext.deleteSharedPreferences(legacyPrefsName) }
                    .onFailure { Log.w(TAG, "Could not delete legacy prefs '$legacyPrefsName'", it) }
            }
            count
        } catch (e: Exception) {
            // Intentional soft-fail: legacy migration must never crash app startup.
            Log.w(TAG, "One-time migration from '$legacyPrefsName' failed; continuing with fresh store.", e)
            0
        }

    private fun copyAllEntries(
        legacyPrefs: SharedPreferences,
        target: KeystoreEncryptedStore,
    ): Int {
        var count = 0
        legacyPrefs.all
            .filterKeys { key ->
                !key.startsWith(LEGACY_KEYSET_PREFIX) &&
                    key != MIGRATION_SENTINEL_KEY &&
                    !target.contains(key)
            }.forEach { (key, value) ->
                if (copyEntry(target, key, value)) count++
            }
        return count
    }

    private fun copyEntry(
        target: KeystoreEncryptedStore,
        key: String,
        value: Any?,
    ): Boolean =
        when (value) {
            is String -> {
                target.putString(key, value)
                true
            }
            is Boolean -> {
                target.putBoolean(key, value)
                true
            }
            is Int -> {
                target.putInt(key, value)
                true
            }
            is Long -> {
                target.putLong(key, value)
                true
            }
            is Float -> {
                target.putString(key, value.toString())
                true
            }
            else -> false
        }

    private fun hasLegacyPrefsFile(
        context: Context,
        prefsName: String,
    ): Boolean = File(context.applicationInfo.dataDir, "shared_prefs/$prefsName.xml").exists()

    /**
     * Opens a legacy `EncryptedSharedPreferences` instance via reflection so `:core-android`
     * carries zero runtime dependency on the deprecated `androidx.security:security-crypto` artifact.
     */
    private fun openLegacyEncryptedPrefsReflectively(
        context: Context,
        prefsName: String,
    ): SharedPreferences? =
        try {
            val masterKeyClass = Class.forName("androidx.security.crypto.MasterKey")
            val builderClass = Class.forName("androidx.security.crypto.MasterKey\$Builder")
            val keySchemeClass = Class.forName("androidx.security.crypto.MasterKey\$KeyScheme")
            val aes256GcmScheme = keySchemeClass.getField("AES256_GCM").get(null)

            val builder = builderClass.getConstructor(Context::class.java).newInstance(context)
            builderClass.getMethod("setKeyScheme", keySchemeClass).invoke(builder, aes256GcmScheme)
            val masterKey = builderClass.getMethod("build").invoke(builder)

            val encryptedPrefsClass = Class.forName("androidx.security.crypto.EncryptedSharedPreferences")
            val prefKeySchemeClass =
                Class.forName("androidx.security.crypto.EncryptedSharedPreferences\$PrefKeyEncryptionScheme")
            val prefValSchemeClass =
                Class.forName("androidx.security.crypto.EncryptedSharedPreferences\$PrefValueEncryptionScheme")
            val prefKeyScheme = prefKeySchemeClass.getField("AES256_SIV").get(null)
            val prefValScheme = prefValSchemeClass.getField("AES256_GCM").get(null)

            encryptedPrefsClass
                .getMethod(
                    "create",
                    Context::class.java,
                    String::class.java,
                    masterKeyClass,
                    prefKeySchemeClass,
                    prefValSchemeClass,
                ).invoke(null, context, prefsName, masterKey, prefKeyScheme, prefValScheme) as? SharedPreferences
        } catch (_: ClassNotFoundException) {
            Log.d(TAG, "security-crypto not on classpath; skipping legacy migration for '$prefsName'.")
            null
        } catch (e: ReflectiveOperationException) {
            Log.w(TAG, "Reflection failed opening legacy EncryptedSharedPreferences '$prefsName'.", e)
            null
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "Legacy EncryptedSharedPreferences '$prefsName' could not be decrypted.", e)
            null
        }
}
