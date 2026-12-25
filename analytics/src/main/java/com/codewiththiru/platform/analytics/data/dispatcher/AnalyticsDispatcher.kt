package com.codewiththiru.platform.analytics.data.dispatcher

import android.util.Log
import com.codewiththiru.platform.analytics.api.AnalyticsProvider
import com.codewiththiru.platform.analytics.config.AnalyticsBatchConfig
import com.codewiththiru.platform.analytics.data.queue.AnalyticsQueue
import com.codewiththiru.platform.analytics.domain.event.AnalyticsEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Periodically flushes queued events to the [AnalyticsProvider].
 */
internal class AnalyticsDispatcher(
    private val queue: AnalyticsQueue,
    private val provider: AnalyticsProvider,
    private val config: AnalyticsBatchConfig,
    private val scope: CoroutineScope,
    private val deadLetterQueue: AnalyticsQueue? = null,
) {
    private val flushMutex = Mutex()

    @Volatile
    private var job: Job? = null
    private var consecutiveFailures = 0
    private var nextRetryTimeMs = 0L

    /** Starts the periodic dispatch loop. */
    @Suppress("MagicNumber")
    internal fun start() {
        if (job?.isActive == true) return
        job =
            scope.launch {
                while (isActive) {
                    delay(config.flushIntervalMinutes * 60 * 1000L)
                    if (System.currentTimeMillis() >= nextRetryTimeMs) {
                        flush()
                    }
                }
            }
    }

    /** Stops the dispatch loop. */
    internal fun stop() {
        job?.cancel()
        job = null
    }

    /** Forces an immediate flush of the queue. */
    @Suppress("TooGenericExceptionCaught", "NestedBlockDepth", "MagicNumber", "ThrowsCount")
    internal suspend fun flush() =
        flushMutex.withLock {
            try {
                var dispatched = 0
                while (true) {
                    val batchSize = processNextBatch()
                    if (batchSize == -1) break
                    dispatched += batchSize
                    // Yield to prevent monopolizing thread if queue is massive
                    kotlinx.coroutines.yield()
                }
                if (dispatched > 0) {
                    Log.d("AnalyticsDispatcher", "Flushed $dispatched events")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AnalyticsDispatcher", "Error during flush", e)
            }
        }

    @Suppress("TooGenericExceptionCaught", "ReturnCount", "ThrowsCount")
    private suspend fun processNextBatch(): Int {
        val batch = queue.peek(config.batchSize)
        if (batch.isEmpty()) return -1

        val success = dispatchBatch(batch)

        if (success) {
            queue.remove(batch)
            consecutiveFailures = 0
            nextRetryTimeMs = 0L
            return batch.size
        }

        handleFailure(batch)
        return -1
    }

    @Suppress("TooGenericExceptionCaught", "ThrowsCount")
    private suspend fun dispatchBatch(batch: List<AnalyticsEvent>): Boolean =
        try {
            batch.forEach { event -> dispatchEvent(event) }
            provider.flush()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AnalyticsDispatcher", "Provider failed during dispatch. Entering backoff.", e)
            false
        }

    private suspend fun dispatchEvent(event: AnalyticsEvent) {
        if (event.name == "user_property_set") {
            val key = event.parameters["property_name"] as? String
            val value = event.parameters["property_value"] as? String
            if (key != null && value != null) {
                provider.setUserProperty(
                    com.codewiththiru.platform.analytics.domain.event
                        .AnalyticsUserProperty(key, value),
                )
            }
        } else {
            provider.trackEvent(event)
        }
    }

    @Suppress("MagicNumber")
    private suspend fun handleFailure(batch: List<AnalyticsEvent>) {
        consecutiveFailures++
        if (consecutiveFailures > 10 && deadLetterQueue != null) {
            Log.e("AnalyticsDispatcher", "Batch failed > 10 times. Moving to Dead Letter Queue.")
            batch.forEach { deadLetterQueue.enqueue(it) }
            queue.remove(batch)
            consecutiveFailures = 0
            nextRetryTimeMs = 0L
        } else {
            val shift = (consecutiveFailures - 1).coerceIn(0, 4)
            val backoffMinutes = (1 shl shift).coerceAtMost(15)
            nextRetryTimeMs = System.currentTimeMillis() + backoffMinutes * 60_000L
            Log.w("AnalyticsDispatcher", "Backing off for $backoffMinutes minutes")
        }
    }
}
