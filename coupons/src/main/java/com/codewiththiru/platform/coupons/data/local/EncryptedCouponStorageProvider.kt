package com.codewiththiru.platform.coupons.data.local

import android.content.Context
import com.codewiththiru.platform.android.security.KeystoreEncryptedStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class EncryptedCouponStorageProvider(
    context: Context,
) : CouponStorageProvider {
    private val store = KeystoreEncryptedStore(context, prefsName = PREFS_NAME)

    override suspend fun save(
        key: String,
        data: String,
    ) = withContext(Dispatchers.IO) {
        store.putString(key, data)
    }

    override suspend fun read(key: String): String? =
        withContext(Dispatchers.IO) {
            store.getString(key, null)
        }

    override suspend fun clear() =
        withContext(Dispatchers.IO) {
            store.clear()
        }

    companion object {
        private const val PREFS_NAME = "encrypted_coupons_prefs"
    }
}
