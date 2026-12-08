package com.looper.music.playback.crossmix

import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Dual-`ExoPlayer` (`playerA` / `playerB`) Crossmix coordinator
 * (100% parity with `transition_director.dart` & `docs/06-equalizer-dsp-and-crossmix.md §4`):
 *
 * - [activePlayer] owns OS [MediaSession] and active playback.
 * - [idlePlayer] pre-arms the incoming track (`remaining <= duration + 9s`), validates
 *   Go/No-Go (`remaining <= duration + 1.2s`), runs the 16ms equal-power curve, swaps
 *   [MediaSession] target player at `0.5` progress, eases beat-matched speed back to `1.0x`
 *   in `0.4%` steps per beat, and stops the outgoing player.
 * - Handles `1.5s` user skip fade-out with `< 800ms` double-press immediate skip.
 */
class TransitionDirector(
    private val playerA: ExoPlayer,
    private val playerB: ExoPlayer,
    private var mediaSession: MediaSession? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {
    companion object {
        const val ARM_LEAD_MS = 9_000L
        const val GO_NO_GO_LEAD_MS = 1_200L
        const val FADE_TICK_MS = 16L
        const val SKIP_FADE_MS = VolumeFader.USER_SKIP_FADE_MS
        const val DOUBLE_SKIP_WINDOW_MS = VolumeFader.DOUBLE_SKIP_WINDOW_MS
        const val BEAT_RATE_STEP_FRACTION = 0.004f
    }

    private var isPlayerAActive = true

    val activePlayer: ExoPlayer get() = if (isPlayerAActive) playerA else playerB
    val idlePlayer: ExoPlayer get() = if (isPlayerAActive) playerB else playerA

    private var masterVolume: Float = 1.0f
    private var isMuted: Boolean = false

    private var gainOutgoing: Float = 1.0f
    private var gainIncoming: Float = 0.0f
    private var outgoing: ExoPlayer? = null
    private var incoming: ExoPlayer? = null

    private var skipGain: Float = 1.0f
    private var skipJob: Job? = null
    private var pendingSkipAction: (suspend () -> Unit)? = null
    private var skipDone: CompletableDeferred<Unit>? = null
    private var lastSkipPressMs: Long = 0L

    private var _isArmed = false
    val isArmed: Boolean get() = _isArmed

    private var _isRunning = false
    val isRunning: Boolean get() = _isRunning

    private var _swappedThisTransition = false
    val hasSwapped: Boolean get() = _swappedThisTransition

    private var _currentPlan: TransitionPlan? = null
    val currentPlan: TransitionPlan? get() = _currentPlan

    private var _activeGeneration = 0
    val activeGeneration: Int get() = _activeGeneration

    private var baseRate: Float = 1.0f
    private var basePitch: Float = 1.0f

    private var fadeJob: Job? = null
    private var fadeElapsedBeforePauseNs: Long = 0L
    private var fadeStartNs: Long = 0L
    private var fadePaused: Boolean = false
    private var rateEaseJob: Job? = null

    var onSwap: (() -> Unit)? = null
    var onComplete: (() -> Unit)? = null
    var onCancel: (() -> Unit)? = null

    fun setMediaSession(session: MediaSession?) {
        mediaSession = session
    }

    fun shouldArm(remainingMs: Long, overlapDurationMs: Long): Boolean =
        remainingMs in 1L..(overlapDurationMs + ARM_LEAD_MS)

    fun shouldCheckGoNoGo(remainingMs: Long, overlapDurationMs: Long): Boolean =
        remainingMs in 1L..(overlapDurationMs + GO_NO_GO_LEAD_MS)

    fun setMasterVolume(volume: Float, muted: Boolean? = null) {
        masterVolume = volume.coerceIn(0f, 1f)
        if (muted != null) isMuted = muted
        applyGains()
    }

    private fun applyGains() {
        val master = if (isMuted) 0f else masterVolume
        if (_isRunning && outgoing != null && incoming != null) {
            outgoing?.volume = (master * gainOutgoing).coerceIn(0f, 1f)
            incoming?.volume = (master * gainIncoming).coerceIn(0f, 1f)
        } else {
            activePlayer.volume = (master * skipGain).coerceIn(0f, 1f)
            idlePlayer.volume = 0f
        }
    }

    fun applyToBoth(action: (ExoPlayer) -> Unit) {
        runCatching { action(playerA) }
        runCatching { action(playerB) }
    }

    suspend fun arm(
        plan: TransitionPlan,
        generation: Int,
        loadMedia: suspend (ExoPlayer) -> Unit,
    ): Boolean {
        cancelArming()
        _activeGeneration = generation
        _currentPlan = plan

        return try {
            val targetIdle = idlePlayer
            targetIdle.volume = 0f
            gainIncoming = 0f
            val activeParams = activePlayer.playbackParameters
            baseRate = activeParams.speed
            basePitch = activeParams.pitch

            loadMedia(targetIdle)

            if (_currentPlan != plan || generation != _activeGeneration) {
                return false
            }

            if (plan.incomingStartOffsetMs > 0L) {
                targetIdle.seekTo(plan.incomingStartOffsetMs)
            }
            targetIdle.playbackParameters = PlaybackParameters(
                (baseRate * plan.speedAdjustment).coerceIn(0.5f, 3.0f),
                basePitch,
            )
            _isArmed = true
            true
        } catch (_: Exception) {
            cancelArming()
            false
        }
    }

    /**
     * Go / No-Go at `remaining <= duration + 1.2s`: confirms [idlePlayer] has a valid duration
     * and is not buffering.
     */
    fun checkGoNoGo(): Boolean {
        if (!_isArmed) return false
        val idle = idlePlayer
        val state = idle.playbackState
        return idle.duration > 0L &&
            state != Player.STATE_BUFFERING &&
            state != Player.STATE_IDLE
    }

    fun startTransition(
        generation: Int,
        customDurationMs: Long? = null,
        onSwapCallback: (() -> Unit)? = null,
        onCompleteCallback: (() -> Unit)? = null,
    ) {
        if (_isRunning || !_isArmed) return
        if (generation != _activeGeneration) return

        val plan = _currentPlan
        val durationMs = customDurationMs ?: plan?.overlapDurationMs ?: 6_000L

        _isRunning = true
        _swappedThisTransition = false
        outgoing = activePlayer
        incoming = idlePlayer
        if (onSwapCallback != null) onSwap = onSwapCallback
        if (onCompleteCallback != null) onComplete = onCompleteCallback

        incoming?.play()
        if (durationMs <= 0L) {
            completeHandoverImmediately()
            return
        }

        val totalNs = durationMs * 1_000_000.0
        fadeElapsedBeforePauseNs = 0L
        fadeStartNs = System.nanoTime()
        fadePaused = false

        fadeJob?.cancel()
        fadeJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive) {
                delay(FADE_TICK_MS)
                if (fadePaused) continue
                val elapsedNs = fadeElapsedBeforePauseNs + (System.nanoTime() - fadeStartNs)
                val t = (elapsedNs / totalNs).coerceIn(0.0, 1.0)

                gainOutgoing = TransitionPlan.calculateOutgoingGain(t)
                gainIncoming = TransitionPlan.calculateIncomingGain(t)
                applyGains()

                val swapAt = (plan?.swapProgress ?: 0.5f).toDouble()
                if (t >= swapAt && !_swappedThisTransition) {
                    _swappedThisTransition = true
                    handleSwap()
                }

                if (t >= 1.0) {
                    fadeJob = null
                    finalizeTransition()
                    break
                }
            }
        }
    }

    fun pauseTransition() {
        if (!_isRunning || fadePaused) return
        fadePaused = true
        fadeElapsedBeforePauseNs += System.nanoTime() - fadeStartNs
        runCatching { idlePlayer.pause() }
    }

    fun resumeTransition() {
        if (!_isRunning || !fadePaused) return
        fadeStartNs = System.nanoTime()
        fadePaused = false
        runCatching { idlePlayer.play() }
    }

    fun completeHandoverImmediately() {
        if (!_isRunning) return
        fadeJob?.cancel()
        fadeJob = null
        if (!_swappedThisTransition) {
            _swappedThisTransition = true
            handleSwap()
        }
        finalizeTransition()
    }

    private fun handleSwap() {
        val to = incoming ?: return
        isPlayerAActive = (to === playerA)
        mediaSession?.setPlayer(to)
        onSwap?.invoke()
    }

    private fun finalizeTransition() {
        val out = outgoing
        val plan = _currentPlan
        _isRunning = false
        _isArmed = false
        outgoing = null
        incoming = null
        gainOutgoing = 1.0f
        gainIncoming = 0.0f
        skipGain = 1.0f

        runCatching { out?.stop() }
        applyGains()

        if (plan != null && abs(plan.speedAdjustment - 1.0f) > 1e-4f) {
            easeRateBack(activePlayer, plan)
        }

        onComplete?.invoke()
    }

    /**
     * Eases beat-matched speed back to `baseRate` in `0.4%` steps per beat.
     */
    private fun easeRateBack(player: ExoPlayer, plan: TransitionPlan) {
        rateEaseJob?.cancel()
        val bpm = (plan.incomingBpm ?: 120.0).coerceIn(60.0, 200.0)
        val beatIntervalMs = max(150L, (60_000.0 / bpm).roundToLong())
        val targetRate = baseRate
        var rate = targetRate * plan.speedAdjustment

        rateEaseJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive) {
                delay(beatIntervalMs)
                val step = targetRate * BEAT_RATE_STEP_FRACTION
                rate = if (rate > targetRate) {
                    (rate - step).coerceAtLeast(targetRate)
                } else {
                    (rate + step).coerceAtMost(targetRate)
                }
                runCatching {
                    player.playbackParameters = PlaybackParameters(rate, basePitch)
                }
                if (abs(rate - targetRate) < 1e-4f) break
            }
        }
    }

    fun cancelArming() {
        val wasRunning = _isRunning
        fadeJob?.cancel()
        fadeJob = null
        _isRunning = false
        _isArmed = false
        _currentPlan = null
        outgoing = null
        incoming = null
        gainOutgoing = 1.0f
        gainIncoming = 0.0f

        runCatching { idlePlayer.stop() }
        applyGains()

        if (wasRunning) {
            onCancel?.invoke()
        }
    }

    /**
     * Handles a user skip with a `1.5s` fade-out. A second press within `800ms` (or a press
     * during an active crossfade) executes immediately.
     */
    suspend fun handleUserSkip(executeSkip: suspend () -> Unit) {
        val now = System.currentTimeMillis()
        val isDoubleSkip = (now - lastSkipPressMs) < DOUBLE_SKIP_WINDOW_MS
        lastSkipPressMs = now

        if (_isRunning) {
            completeHandoverImmediately()
            runSkipNow(executeSkip)
            return
        }
        if (isDoubleSkip || pendingSkipAction != null) {
            val action = pendingSkipAction ?: executeSkip
            runSkipNow(action)
            return
        }

        pendingSkipAction = executeSkip
        val done = CompletableDeferred<Unit>()
        skipDone = done
        val startNs = System.nanoTime()
        val totalNs = SKIP_FADE_MS * 1_000_000.0

        skipJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive) {
                delay(FADE_TICK_MS)
                val progress = ((System.nanoTime() - startNs) / totalNs).toFloat().coerceIn(0f, 1f)
                skipGain = 1.0f - progress
                applyGains()
                if (progress >= 1f) {
                    val action = pendingSkipAction ?: break
                    runSkipNow(action)
                    break
                }
            }
        }
        done.await()
    }

    fun cancelPendingSkip() {
        if (pendingSkipAction == null) return
        skipJob?.cancel()
        skipJob = null
        pendingSkipAction = null
        skipGain = 1.0f
        applyGains()
        val waiting = skipDone
        skipDone = null
        if (waiting != null && !waiting.isCompleted) {
            waiting.complete(Unit)
        }
    }

    private suspend fun runSkipNow(skip: suspend () -> Unit) {
        skipJob?.cancel()
        skipJob = null
        pendingSkipAction = null
        val waiting = skipDone
        skipDone = null
        try {
            skip()
        } finally {
            skipGain = 1.0f
            applyGains()
            if (waiting != null && !waiting.isCompleted) {
                waiting.complete(Unit)
            }
        }
    }

    fun release() {
        fadeJob?.cancel()
        fadeJob = null
        skipJob?.cancel()
        skipJob = null
        rateEaseJob?.cancel()
        rateEaseJob = null
        if (skipDone?.isCompleted == false) {
            skipDone?.complete(Unit)
        }
        skipDone = null
    }
}
