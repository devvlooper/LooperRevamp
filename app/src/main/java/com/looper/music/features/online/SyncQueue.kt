package com.looper.music.features.online

import com.looper.music.core.preferences.AppJsonStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import javax.inject.Inject
import javax.inject.Singleton

enum class SyncWriteKind {
    LIKE,
    DISLIKE,
    REMOVELIKE,
    HISTORY,
    SUBSCRIBE,
    UNSUBSCRIBE,
    SAVE_PLAYLIST,
    UNSAVE_PLAYLIST,
    PLAYLIST_ADD,
    PLAYLIST_REMOVE,
    FEEDBACK,
}

@Serializable
data class PendingWrite(
    val id: String,
    val accountKey: String,
    val kind: SyncWriteKind,
    val args: Map<String, JsonElement> = emptyMap(),
    val createdAtMs: Long,
    var attempts: Int = 0,
    var nextAttemptAtMs: Long = createdAtMs,
) {
    fun str(key: String): String? = (args[key] as? JsonPrimitive)?.contentOrNull
}

/**
 * Persistent write queue (`ytm_sync_queue_v1`) for YouTube Music account mutations.
 * - 7-day TTL
 * - Backoff schedule: `[5s, 30s, 2m, 10m, 1h]`
 * - Collapses opposing ops (`like`/`dislike`/`removelike`, `subscribe`/`unsubscribe`,
 *   `savePlaylist`/`unsavePlaylist`, duplicate `feedback`)
 * - Pauses on `401`, drops unrecoverable `400`/`403`/`404`.
 */
@Singleton
class SyncQueue @Inject constructor(
    private val jsonStore: AppJsonStore,
    private val innerTube: InnerTubeClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val itemsList = mutableListOf<PendingWrite>()

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    private val _pausedForAuth = MutableStateFlow(false)
    val pausedForAuth: StateFlow<Boolean> = _pausedForAuth.asStateFlow()

    @Volatile
    private var loaded = false

    @Volatile
    private var draining = false

    @Volatile
    private var seq = 0

    private var debounceJob: Job? = null
    private var retryJob: Job? = null

    /** Pluggable executor wired by [YtmActivity] (or tests). */
    @Volatile
    var executor: (suspend (PendingWrite) -> Unit)? = null

    val items: List<PendingWrite>
        get() = synchronized(itemsList) { itemsList.toList() }

    suspend fun load() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            val saved = jsonStore.getJson<List<PendingWrite>>(STORE_KEY)
            itemsList.clear()
            if (saved != null) itemsList.addAll(saved)
            pruneExpiredLocked(System.currentTimeMillis())
            _pendingCount.value = itemsList.size
            loaded = true
        }
    }

    private suspend fun saveLocked() {
        _pendingCount.value = itemsList.size
        jsonStore.putJson(STORE_KEY, itemsList.toList())
    }

    private fun pruneExpiredLocked(nowMs: Long): Boolean {
        val before = itemsList.size
        itemsList.removeAll { nowMs - it.createdAtMs > MAX_AGE_MS }
        return itemsList.size != before
    }

    suspend fun enqueue(
        kind: SyncWriteKind,
        args: Map<String, JsonElement>,
        accountKey: String = "default",
        drainSoon: Boolean = true,
    ) {
        load()
        val now = System.currentTimeMillis()
        mutex.withLock {
            collapseLocked(kind, args, accountKey)
            itemsList += PendingWrite(
                id = "${now}_${seq++}",
                accountKey = accountKey,
                kind = kind,
                args = args,
                createdAtMs = now,
                nextAttemptAtMs = now,
            )
            saveLocked()
        }
        if (drainSoon) {
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(1_000L)
                drain()
            }
        }
    }

    private fun collapseLocked(
        kind: SyncWriteKind,
        args: Map<String, JsonElement>,
        accountKey: String,
    ) {
        fun strArg(key: String) = (args[key] as? JsonPrimitive)?.contentOrNull

        when (kind) {
            SyncWriteKind.LIKE, SyncWriteKind.DISLIKE, SyncWriteKind.REMOVELIKE -> {
                val videoId = strArg("videoId")
                itemsList.removeAll { w ->
                    w.accountKey == accountKey &&
                        (w.kind == SyncWriteKind.LIKE ||
                            w.kind == SyncWriteKind.DISLIKE ||
                            w.kind == SyncWriteKind.REMOVELIKE) &&
                        w.str("videoId") == videoId
                }
            }
            SyncWriteKind.SUBSCRIBE, SyncWriteKind.UNSUBSCRIBE -> {
                val channelId = strArg("channelId")
                itemsList.removeAll { w ->
                    w.accountKey == accountKey &&
                        (w.kind == SyncWriteKind.SUBSCRIBE || w.kind == SyncWriteKind.UNSUBSCRIBE) &&
                        w.str("channelId") == channelId
                }
            }
            SyncWriteKind.SAVE_PLAYLIST, SyncWriteKind.UNSAVE_PLAYLIST -> {
                val playlistId = strArg("playlistId")
                itemsList.removeAll { w ->
                    w.accountKey == accountKey &&
                        (w.kind == SyncWriteKind.SAVE_PLAYLIST || w.kind == SyncWriteKind.UNSAVE_PLAYLIST) &&
                        w.str("playlistId") == playlistId
                }
            }
            SyncWriteKind.FEEDBACK -> {
                val token = strArg("feedbackToken")
                itemsList.removeAll { w ->
                    w.accountKey == accountKey &&
                        w.kind == SyncWriteKind.FEEDBACK &&
                        w.str("feedbackToken") == token
                }
            }
            else -> Unit
        }
    }

    suspend fun onSessionReady() {
        _pausedForAuth.value = false
        drain(force = true)
    }

    suspend fun drain(force: Boolean = false) {
        load()
        if (draining) return
        if (_pausedForAuth.value && !force) return
        if (!force && innerTube.onHold) return
        val exec = executor ?: return

        val hasItems = mutex.withLock { itemsList.isNotEmpty() }
        if (!hasItems) return

        draining = true
        retryJob?.cancel()
        var changed = false

        try {
            mutex.withLock {
                if (pruneExpiredLocked(System.currentTimeMillis())) {
                    changed = true
                }
            }

            while (true) {
                val now = System.currentTimeMillis()
                val nextItem = mutex.withLock {
                    itemsList.firstOrNull { force || it.nextAttemptAtMs <= now }
                } ?: break

                try {
                    exec(nextItem)
                    mutex.withLock {
                        itemsList.removeAll { it.id == nextItem.id }
                    }
                    _pausedForAuth.value = false
                    changed = true
                } catch (e: InnerTubeException) {
                    when (e.status) {
                        401 -> {
                            _pausedForAuth.value = true
                            break
                        }
                        400, 403, 404 -> {
                            mutex.withLock {
                                itemsList.removeAll { it.id == nextItem.id }
                            }
                            changed = true
                        }
                        else -> {
                            scheduleRetry(nextItem, now)
                            changed = true
                            break
                        }
                    }
                } catch (_: Throwable) {
                    scheduleRetry(nextItem, now)
                    changed = true
                    break
                }
            }
        } finally {
            if (changed) {
                mutex.withLock { saveLocked() }
            }
            draining = false
            armNextTimer()
        }
    }

    private suspend fun scheduleRetry(item: PendingWrite, nowMs: Long) {
        val delayMs = BACKOFF_MS[item.attempts.coerceIn(0, BACKOFF_MS.lastIndex)]
        mutex.withLock {
            val target = itemsList.firstOrNull { it.id == item.id } ?: return
            target.attempts++
            target.nextAttemptAtMs = nowMs + delayMs
        }
    }

    private suspend fun armNextTimer() {
        retryJob?.cancel()
        if (_pausedForAuth.value) return
        val soonest = mutex.withLock {
            itemsList.minOfOrNull { it.nextAttemptAtMs }
        } ?: return
        val waitMs = (soonest - System.currentTimeMillis()).coerceAtLeast(5_000L)
        retryJob = scope.launch {
            delay(waitMs)
            drain()
        }
    }

    suspend fun clear() {
        debounceJob?.cancel()
        retryJob?.cancel()
        mutex.withLock {
            itemsList.clear()
            _pausedForAuth.value = false
            loaded = true
            saveLocked()
        }
    }

    companion object {
        private const val STORE_KEY = "ytm_sync_queue_v1"
        private const val MAX_AGE_MS = 7L * 24L * 3_600_000L
        private val BACKOFF_MS = longArrayOf(
            5_000L,
            30_000L,
            120_000L,
            600_000L,
            3_600_000L,
        )
    }
}
