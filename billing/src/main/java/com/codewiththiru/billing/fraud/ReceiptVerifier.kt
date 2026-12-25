package com.codewiththiru.billing.fraud

import android.util.Base64
import android.util.Log
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

class ReceiptVerifier(private val base64PublicKey: String?) {
    private val publicKey: PublicKey? by lazy {
        if (base64PublicKey.isNullOrBlank()) {
            Log.e("CWT_PLATFORM", "Receipt verification failed: base64PublicKey is null or empty.")
            null
        } else {
            try {
                val keyFactory = KeyFactory.getInstance("RSA")
                val decodedKey = Base64.decode(base64PublicKey, Base64.DEFAULT)
                keyFactory.generatePublic(X509EncodedKeySpec(decodedKey))
            } catch (e: Exception) {
                Log.e("CWT_PLATFORM", "Invalid RSA public key for receipt verification", e)
                null
            }
        }
    }

    fun verifyReceipt(purchaseJson: String, signature: String): Boolean {
        val key = publicKey ?: return false

        if (purchaseJson.isEmpty() || signature.isEmpty()) {
            return false
        }

        return try {
            val sig = Signature.getInstance("SHA256withRSA")
            sig.initVerify(key)
            sig.update(purchaseJson.toByteArray(Charsets.UTF_8))

            val signatureBytes = Base64.decode(signature, Base64.DEFAULT)
            sig.verify(signatureBytes)
        } catch (e: Exception) {
            Log.e("CWT_PLATFORM", "Error during receipt verification", e)
            false
        }
    }
}
