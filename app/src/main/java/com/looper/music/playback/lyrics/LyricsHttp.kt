package com.looper.music.playback.lyrics

import com.looper.music.core.defaults.AppLinks
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Cooperative cancellation token for a lyrics race. Calling [cancel] aborts
 * any in-flight listeners and lets callers discard late results.
 */
class LyricsCancelToken {
    private val cancelled = AtomicBoolean(false)
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    val isCancelled: Boolean get() = cancelled.get()

    fun onCancel(listener: () -> Unit) {
        if (cancelled.get()) {
            runCatching { listener() }
        } else {
            listeners.add(listener)
            if (cancelled.get()) {
                runCatching { listener() }
            }
        }
    }

    fun cancel() {
        if (!cancelled.compareAndSet(false, true)) return
        for (listener in listeners) {
            runCatching { listener() }
        }
        listeners.clear()
    }
}

/**
 * What [LyricsHttp] learns about a lookup besides its answer.
 */
class LyricsLookupReport(
    var failed: Boolean = false,
    var rateLimited: Boolean = false,
    var retryAfterMs: Long? = null,
)

/**
 * Shared request settings and status classification for the lyrics HTTP pipeline.
 */
object LyricsHttp {
    val headers: Map<String, String> = mapOf(
        "User-Agent" to "LooperPlayer (${AppLinks.GITHUB_REPO})",
        "Accept" to "application/json, application/ttml+xml, */*",
    )

    val browserHeaders: Map<String, String> = mapOf(
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36",
        "Accept" to "application/json, text/plain, */*",
    )

    const val TIMEOUT_MS = 6_000L

    /**
     * Whether a response is a usable answer. Anything else is "no lyrics",
     * except the statuses that mean the service turned the request away -
     * those count as [LyricsLookupReport.failed].
     */
    fun ok(
        statusCode: Int,
        headers: Map<String, String>? = null,
        report: LyricsLookupReport? = null,
    ): Boolean {
        if (statusCode == 200) return true
        if (statusCode == 429) {
            if (report != null) {
                report.rateLimited = true
                report.retryAfterMs = parseRetryAfterMs(headers)
                report.failed = true
            }
            return false
        }
        if (statusCode == 401 || statusCode == 403 || statusCode == 408 || statusCode >= 500) {
            report?.failed = true
        }
        return false
    }

    fun parseRetryAfterMs(headers: Map<String, String>?): Long? {
        if (headers == null) return null
        for ((key, value) in headers) {
            if (key.equals("retry-after", ignoreCase = true)) {
                val seconds = value.trim().toLongOrNull()
                if (seconds != null && seconds > 0) {
                    return seconds * 1_000L
                }
            }
        }
        return null
    }
}
