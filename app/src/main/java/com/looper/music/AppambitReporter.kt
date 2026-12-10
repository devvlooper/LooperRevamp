package com.looper.music

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps AppAmbit error reporting bounded (budget + deduplication) and avoids starting
 * remote telemetry in keyless/local-only builds.
 *
 * Per Doc 02 §2, remote AppAmbit SDK telemetry is optional; errors are always recorded
 * locally via [ActivityLog] / [LoggerHelper].
 */
object AppAmbitReporter {
    private const val ENABLED = false
    private const val NAVIGATION_ENABLED = false
    private const val MAX_ERRORS_PER_HOUR = 5
    private const val DUPLICATE_WINDOW_MS = 15L * 60L * 1000L // Duration(minutes: 15)
    private const val BUDGET_WINDOW_MS = 60L * 60L * 1000L    // Duration(hours: 1)

    private val mutex = Mutex()
    private val reportedAtMs = mutableListOf<Long>()
    private val lastReportByFingerprint = mutableMapOf<String, Long>()

    @Volatile
    private var started = false

    @Volatile
    private var starting: CompletableDeferred<Unit>? = null

    val isStarted: Boolean get() = started

    /**
     * Whether the UI must wait for [start]: only when a navigation observer is enabled.
     */
    val mustStartBeforeUi: Boolean get() = ENABLED && NAVIGATION_ENABLED

    suspend fun start() {
        val existing = starting
        if (existing != null) {
            existing.await()
            return
        }
        val deferred = CompletableDeferred<Unit>()
        starting = deferred
        try {
            if (ENABLED) {
                started = true
            }
            deferred.complete(Unit)
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
        }
    }

    suspend fun reportError(
        message: String,
        exception: Throwable? = null,
        stackTrace: String? = null,
    ) {
        val inFlight = starting
        if (!started && inFlight != null) {
            runCatching { inFlight.await() }
        }
        if (MAX_ERRORS_PER_HOUR <= 0) return

        val now = System.currentTimeMillis()
        val shouldRecord = mutex.withLock {
            val budgetCutoff = now - BUDGET_WINDOW_MS
            reportedAtMs.removeAll { it < budgetCutoff }
            if (reportedAtMs.size >= MAX_ERRORS_PER_HOUR) {
                return@withLock false
            }

            val fingerprint = fingerprint(message, exception)
            val lastReport = lastReportByFingerprint[fingerprint]
            if (lastReport != null && (now - lastReport) < DUPLICATE_WINDOW_MS) {
                return@withLock false
            }

            reportedAtMs.add(now)
            lastReportByFingerprint[fingerprint] = now
            val dupCutoff = now - DUPLICATE_WINDOW_MS
            lastReportByFingerprint.entries.removeAll { it.value < dupCutoff }
            true
        }

        if (!shouldRecord) return

        runCatching {
            val errorName = exception?.javaClass?.simpleName ?: "Error"
            val trace = stackTrace?.lineSequence()?.take(8)?.joinToString("\n")
            ActivityLog.log(
                if (trace != null) "[reporter:$errorName] $message\n$trace"
                else "[reporter:$errorName] $message",
            )
        }
    }

    private fun fingerprint(message: String, exception: Throwable?): String {
        val errorType = exception?.javaClass?.simpleName ?: "unknown"
        val normalizedMessage = message.replace(Regex("\\d+"), "#")
        return "$errorType:$normalizedMessage"
    }
}
