package com.codewiththiru.security.encryption

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AndroidKeystoreEncryptionProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : EncryptionProvider {
    private val keyLock = Any()
    private val keyStore: KeyStore by lazy {
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    }

    init {
        ensureSecretKey()
    }

    private fun ensureSecretKey(): SecretKey =
        synchronized(keyLock) {
            val existingKey = keyStore.getKey(keyAlias, null) as? SecretKey
            if (existingKey != null) {
                return@synchronized existingKey
            }
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val keyGenParameterSpec =
                KeyGenParameterSpec
                    .Builder(
                        keyAlias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_SIZE_BITS)
                    .build()
            keyGenerator.init(keyGenParameterSpec)
            keyGenerator.generateKey()
        }

    override fun encrypt(data: ByteArray): EncryptedPayload {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, ensureSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(data)
        return EncryptedPayload(encrypted, iv, TRANSFORMATION)
    }

    override fun decrypt(payload: EncryptedPayload): ByteArray {
        require(payload.iv.size == GCM_IV_LENGTH_BYTES) {
            "Invalid GCM IV length: expected $GCM_IV_LENGTH_BYTES bytes, got ${payload.iv.size}"
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, payload.iv)
        cipher.init(Cipher.DECRYPT_MODE, ensureSecretKey(), spec)
        return cipher.doFinal(payload.ciphertext)
    }

    companion object {
        private const val DEFAULT_KEY_ALIAS = "codewiththiru_platform_master_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_SIZE_BITS = 256
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}
