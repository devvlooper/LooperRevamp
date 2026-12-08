package com.looper.music.playback

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.looper.music.MainActivity
import com.looper.music.PlayerWidgetProvider
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bridges widget button broadcasts (`PlayerWidgetProvider`) and activity
 * widget intents to the live [PlaybackController] when in-process, buffers
 * cold-start actions in a [PendingAction] queue until the session is ready,
 * and can deliver commands directly via `LooperPlaybackService` / `MediaSession`.
 */
object PlaybackActionDispatcher {
    private const val TAG = "PlaybackActionDispatch"
    private const val MAX_PENDING_ACTIONS = 16
    private const val PENDING_TTL_MS = 30_000L
    private const val ACTIVITY_DEDUPE_WINDOW_MS = 2_000L
    private const val SESSION_READY_FALLBACK_DELAY_MS = 250L
    private const val POST_SESSION_SETTLE_DELAY_MS = 40L

    data class PendingAction(
        val action: String,
        val enqueuedAtMs: Long = System.currentTimeMillis(),
    )

    private val lock = Any()
    private val pendingActions = ArrayDeque<PendingAction>()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var handler: ((String) -> Unit)? = null
        set(value) {
            field = value
            if (value != null) {
                scheduleDrainOnHandlerRegistration(value)
            }
        }

    fun dispatch(context: Context, action: String) {
        if (!isSupportedAction(action)) return
        val appCtx = context.applicationContext
        appContext = appCtx

        val active = handler
        if (active != null) {
            runOnMainThread {
                drainPending(active)
                active(action)
            }
            return
        }

        val now = System.currentTimeMillis()
        val fromActivity = context is Activity
        val queued = enqueuePending(action, now, deduplicateRecent = fromActivity)

        // If the service already holds an active queue in the background, try
        // delivering straight to its MediaSession without popping MainActivity.
        deliverViaMediaSession(appCtx, action) {
            if (!fromActivity && queued) {
                launchMainActivity(appCtx, action)
            }
        }
    }

    /**
     * Connects to [LooperPlaybackService]'s [MediaSession] via [MediaController]
     * and executes [action] directly if a queue is already loaded. Invokes
     * [onUnavailable] when no active media session/queue is present or on error.
     */
    fun deliverViaMediaSession(
        context: Context,
        action: String,
        onUnavailable: (() -> Unit)? = null,
    ) {
        if (!isSupportedAction(action)) {
            onUnavailable?.invoke()
            return
        }
        val appCtx = context.applicationContext
        val future = runCatching {
            val token = SessionToken(appCtx, ComponentName(appCtx, LooperPlaybackService::class.java))
            MediaController.Builder(appCtx, token).buildAsync()
        }.getOrElse { err ->
            Log.w(TAG, "Unable to build MediaController for $action", err)
            onUnavailable?.invoke()
            return
        }

        val executor = runCatching { ContextCompat.getMainExecutor(appCtx) }.getOrNull()
        if (executor == null) {
            future.cancel(true)
            onUnavailable?.invoke()
            return
        }

        future.addListener(
            {
                var controller: MediaController? = null
                try {
                    controller = future.get()
                    val activeHandler = handler
                    if (activeHandler != null) {
                        drainPending(activeHandler)
                        return@addListener
                    }

                    if (controller.mediaItemCount > 0) {
                        removeLatestPending(action)
                        executeOnMediaController(controller, action)
                    } else {
                        onUnavailable?.invoke()
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "MediaSession delivery failed for $action", t)
                    onUnavailable?.invoke()
                } finally {
                    runCatching { controller?.release() }
                }
            },
            executor,
        )
    }

    /**
     * Safely starts [LooperPlaybackService] as a foreground service when
     * background launch rules permit, falling back to [Context.startService].
     */
    fun startForegroundServiceSafely(context: Context, action: String? = null): Boolean {
        val intent = Intent(context, LooperPlaybackService::class.java).apply {
            if (action != null) this.action = action
        }
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
            true
        }.recoverCatching {
            context.startService(intent)
            true
        }.onFailure { err ->
            Log.w(TAG, "Failed to start LooperPlaybackService safely", err)
        }.getOrDefault(false)
    }

    fun drainPending(activeHandler: ((String) -> Unit)? = handler) {
        val target = activeHandler ?: return
        val toReplay = synchronized(lock) {
            pruneExpiredLocked(System.currentTimeMillis())
            if (pendingActions.isEmpty()) {
                emptyList()
            } else {
                pendingActions.toList().also { pendingActions.clear() }
            }
        }
        if (toReplay.isEmpty()) return
        runOnMainThread {
            for (pending in toReplay) {
                runCatching { target(pending.action) }
                    .onFailure { Log.e(TAG, "Failed replaying pending action ${pending.action}", it) }
            }
        }
    }

    fun pendingCount(): Int = synchronized(lock) {
        pruneExpiredLocked(System.currentTimeMillis())
        pendingActions.size
    }

    fun peekPendingActions(): List<PendingAction> = synchronized(lock) {
        pruneExpiredLocked(System.currentTimeMillis())
        pendingActions.toList()
    }

    fun clearPendingActions() {
        synchronized(lock) {
            pendingActions.clear()
        }
    }

    fun isSupportedAction(action: String): Boolean = action in setOf(
        PlayerWidgetProvider.ACTION_PLAY_PAUSE,
        PlayerWidgetProvider.ACTION_NEXT,
        PlayerWidgetProvider.ACTION_PREV,
        PlayerWidgetProvider.ACTION_SHUFFLE,
        PlayerWidgetProvider.ACTION_REPEAT,
    )

    private fun enqueuePending(
        action: String,
        nowMs: Long,
        deduplicateRecent: Boolean,
    ): Boolean = synchronized(lock) {
        pruneExpiredLocked(nowMs)
        if (deduplicateRecent) {
            val alreadyQueued = pendingActions.any {
                it.action == action && (nowMs - it.enqueuedAtMs) < ACTIVITY_DEDUPE_WINDOW_MS
            }
            if (alreadyQueued) return@synchronized false
        }
        while (pendingActions.size >= MAX_PENDING_ACTIONS) {
            pendingActions.removeFirst()
        }
        pendingActions.addLast(PendingAction(action = action, enqueuedAtMs = nowMs))
        true
    }

    private fun removeLatestPending(action: String) {
        synchronized(lock) {
            val iter = pendingActions.iterator()
            var lastMatch: PendingAction? = null
            while (iter.hasNext()) {
                val item = iter.next()
                if (item.action == action) lastMatch = item
            }
            if (lastMatch != null) {
                pendingActions.remove(lastMatch)
            }
        }
    }

    private fun pruneExpiredLocked(nowMs: Long) {
        while (pendingActions.isNotEmpty()) {
            val head = pendingActions.first()
            if (nowMs - head.enqueuedAtMs > PENDING_TTL_MS) {
                pendingActions.removeFirst()
            } else {
                break
            }
        }
    }

    private fun scheduleDrainOnHandlerRegistration(activeHandler: (String) -> Unit) {
        if (pendingCount() == 0) return
        val ctx = appContext
        val mainLooper = runCatching { Looper.getMainLooper() }.getOrNull()
        if (ctx == null || mainLooper == null) {
            drainPending(activeHandler)
            return
        }

        // PlaybackController registers `handler` synchronously in `init` before
        // `connectSession()`'s async MediaController future finishes. Probe the
        // same MediaSessionService so we replay once the session is connected.
        val drained = AtomicBoolean(false)
        val mainHandler = Handler(mainLooper)
        val fallbackRunnable = Runnable {
            if (drained.compareAndSet(false, true)) {
                drainPending(activeHandler)
            }
        }
        mainHandler.postDelayed(fallbackRunnable, SESSION_READY_FALLBACK_DELAY_MS)

        val future = runCatching {
            val token = SessionToken(ctx, ComponentName(ctx, LooperPlaybackService::class.java))
            MediaController.Builder(ctx, token).buildAsync()
        }.getOrNull()

        if (future == null) {
            mainHandler.removeCallbacks(fallbackRunnable)
            if (drained.compareAndSet(false, true)) {
                drainPending(activeHandler)
            }
            return
        }

        future.addListener(
            {
                val probe = runCatching { future.get() }.getOrNull()
                mainHandler.postDelayed(
                    {
                        mainHandler.removeCallbacks(fallbackRunnable)
                        runCatching { probe?.release() }
                        if (drained.compareAndSet(false, true)) {
                            drainPending(activeHandler)
                        }
                    },
                    POST_SESSION_SETTLE_DELAY_MS,
                )
            },
            ContextCompat.getMainExecutor(ctx),
        )
    }

    private fun launchMainActivity(context: Context, action: String) {
        val launch = (context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, MainActivity::class.java)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("widget_action", action)
        }
        runCatching { context.startActivity(launch) }
            .onFailure { Log.w(TAG, "Unable to launch MainActivity for widget action $action", it) }
    }

    private fun executeOnMediaController(mc: MediaController, action: String) {
        when (action) {
            PlayerWidgetProvider.ACTION_PLAY_PAUSE -> {
                if (mc.isPlaying) mc.pause() else mc.play()
            }
            PlayerWidgetProvider.ACTION_NEXT -> {
                if (mc.hasNextMediaItem()) mc.seekToNextMediaItem()
            }
            PlayerWidgetProvider.ACTION_PREV -> {
                if (mc.currentPosition > 3_000L) {
                    mc.seekTo(0L)
                } else if (mc.hasPreviousMediaItem()) {
                    mc.seekToPreviousMediaItem()
                } else {
                    mc.seekTo(0L)
                }
            }
            PlayerWidgetProvider.ACTION_SHUFFLE -> {
                mc.shuffleModeEnabled = !mc.shuffleModeEnabled
            }
            PlayerWidgetProvider.ACTION_REPEAT -> {
                mc.repeatMode = when (mc.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
            }
        }
    }

    private fun runOnMainThread(block: () -> Unit) {
        val mainLooper = runCatching { Looper.getMainLooper() }.getOrNull()
        if (mainLooper == null || Looper.myLooper() == mainLooper) {
            block()
        } else {
            Handler(mainLooper).post(block)
        }
    }
}
