package com.codewiththiru.security.storage

import android.content.Context
import com.codewiththiru.platform.android.security.KeystoreEncryptedStore

/**
 * Production-ready implementation of [SecureStorage] backed by Android Keystore
 * AES-256-GCM encryption via [KeystoreEncryptedStore] (replacing deprecated `EncryptedSharedPreferences`).
 */
class EncryptedSecureStorage(
    context: Context,
    fileName: String = DEFAULT_PREFS_NAME,
) : SecureStorage {
    private val store = KeystoreEncryptedStore(context, prefsName = fileName)

    override fun putString(
        key: String,
        value: String,
    ) = store.putString(key, value)

    override fun getString(
        key: String,
        defaultValue: String?,
    ): String? = store.getString(key, defaultValue)

    override fun putBoolean(
        key: String,
        value: Boolean,
    ) = store.putBoolean(key, value)

    override fun getBoolean(
        key: String,
        defaultValue: Boolean,
    ): Boolean = store.getBoolean(key, defaultValue)

    override fun putInt(
        key: String,
        value: Int,
    ) = store.putInt(key, value)

    override fun getInt(
        key: String,
        defaultValue: Int,
    ): Int = store.getInt(key, defaultValue)

    override fun putLong(
        key: String,
        value: Long,
    ) = store.putLong(key, value)

    override fun getLong(
        key: String,
        defaultValue: Long,
    ): Long = store.getLong(key, defaultValue)

    override fun remove(key: String) = store.remove(key)

    override fun clear() = store.clear()

    override fun contains(key: String): Boolean = store.contains(key)

    companion object {
        const val DEFAULT_PREFS_NAME = "cwt_encrypted_prefs"
    }
}
