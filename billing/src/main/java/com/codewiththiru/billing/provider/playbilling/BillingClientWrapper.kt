package com.codewiththiru.billing.provider.playbilling

import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingResult as PlayBillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.codewiththiru.billing.api.BillingError
import com.codewiththiru.billing.api.BillingResult
import com.codewiththiru.billing.api.BillingState
import com.codewiththiru.billing.config.BillingConfig
import com.codewiththiru.billing.config.RetryPolicy
import com.codewiththiru.billing.fraud.ReceiptVerifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.pow

class BillingClientWrapper(
    context: Context,
    private val connectionState: MutableStateFlow<BillingState>,
    private val config: BillingConfig,
) {
    private val appContext = context.applicationContext ?: context
    private val receiptVerifier = ReceiptVerifier(config.base64PublicKey)

    private val _purchases = MutableSharedFlow<List<Purchase>>(extraBufferCapacity = 16)
    val purchases = _purchases.asSharedFlow()

    private val purchasesUpdatedListener =
        PurchasesUpdatedListener { result, purchasesList ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK && purchasesList != null) {
                val validPurchases =
                    purchasesList.filter { purchase ->
                        receiptVerifier.verifyReceipt(purchase.originalJson, purchase.signature)
                    }
                if (validPurchases.isNotEmpty()) {
                    _purchases.tryEmit(validPurchases)
                } else if (purchasesList.isNotEmpty()) {
                    connectionState.value =
                        BillingState.Error(
                            BillingError(
                                BillingClient.BillingResponseCode.ERROR,
                                "Purchase signature verification failed.",
                            ),
                        )
                }
            } else if (result.responseCode != BillingClient.BillingResponseCode.USER_CANCELED) {
                connectionState.value = BillingState.Error(BillingError(result.responseCode, result.debugMessage))
            }
        }

    private var billingClient: BillingClient =
        BillingClient
            .newBuilder(appContext)
            .setListener(purchasesUpdatedListener)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()

    suspend fun connectToPlayBilling(retryPolicy: RetryPolicy): BillingResult<Unit> {
        var attempt = 0
        while (true) {
            if (billingClient.isReady) {
                connectionState.value = BillingState.Connected
                return BillingResult.Success(Unit)
            }

            val result =
                suspendCancellableCoroutine<PlayBillingResult> { continuation ->
                    billingClient.startConnection(
                        object : BillingClientStateListener {
                            override fun onBillingSetupFinished(billingResult: PlayBillingResult) {
                                if (continuation.isActive) {
                                    continuation.resume(billingResult)
                                }
                            }

                            override fun onBillingServiceDisconnected() {
                                connectionState.value = BillingState.Disconnected
                            }
                        },
                    )

                    continuation.invokeOnCancellation {
                        disconnect()
                    }
                }

            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                connectionState.value = BillingState.Connected
                return BillingResult.Success(Unit)
            }

            if (attempt >= retryPolicy.maxRetries) {
                val error = BillingError(result.responseCode, result.debugMessage)
                connectionState.value = BillingState.Error(error)
                return BillingResult.Failure(error)
            }

            val exponent = attempt.coerceAtMost(MAX_BACKOFF_EXPONENT).toDouble()
            val delayMs =
                (retryPolicy.initialDelayMs * retryPolicy.backoffMultiplier.toDouble().pow(exponent))
                    .toLong()
                    .coerceAtMost(MAX_RETRY_DELAY_MS)
            delay(delayMs)
            attempt++
        }
    }

    fun disconnect() {
        billingClient.endConnection()
    }

    companion object {
        private const val MAX_BACKOFF_EXPONENT = 10
        private const val MAX_RETRY_DELAY_MS = 60_000L
    }
}
