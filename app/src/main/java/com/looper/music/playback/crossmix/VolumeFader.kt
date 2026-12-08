package com.looper.music.playback.crossmix

import com.looper.music.core.defaults.AppDefaults
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Animates a `0f..1f` gain multiplier applied to the user's playback volume,
 * so play/pause/stop (`150 ms` default) and skip fades (`1.5 s`) never overwrite
 * the user's target volume.
 *
 * Driven by elapsed wall-clock time (`System.nanoTime()`) rather than step counts.
 */
class VolumeFader(
    private val scope: CoroutineScope,
    private val onChanged: (Float) -> Unit,
    private val tickMs: Long = 16L,
    val playPauseStopFadeLengthMs: Long = AppDefaults.PLAY_PAUSE_STOP_FADE_MS.toLong(),
) {
    companion object {
        const val DEFAULT_PLAY_PAUSE_STOP_FADE_MS = AppDefaults.PLAY_PAUSE_STOP_FADE_MS.toLong()
        const val USER_SKIP_FADE_MS = 1_500L
        const val DOUBLE_SKIP_WINDOW_MS = 800L
    }

    private var _factor: Float = 1.0f
    private var fadeJob: Job? = null
    private var pendingResult: CompletableDeferred<Boolean>? = null

    val factor: Float get() = _factor
    val isFading: Boolean get() = fadeJob?.isActive == true

    /**
     * Jumps straight to [factor], cancelling any fade in progress.
     */
    fun set(factor: Float) {
        cancelInternal()
        _factor = factor.coerceIn(0f, 1f)
        onChanged(_factor)
    }

    /**
     * Fades from the current factor to [target] over [durationMs].
     *
     * Returns `true` when the fade completes naturally, or `false` if superseded
     * by another [fadeTo], [set], or [cancel] call.
     */
    suspend fun fadeTo(target: Float, durationMs: Long = playPauseStopFadeLengthMs): Boolean {
        cancelInternal()
        val clampedTarget = target.coerceIn(0f, 1f)
        if (durationMs <= 0L || _factor == clampedTarget) {
            _factor = clampedTarget
            onChanged(_factor)
            return true
        }

        val startFactor = _factor
        val totalNs = durationMs * 1_000_000.0
        val startNs = System.nanoTime()
        val deferred = CompletableDeferred<Boolean>()
        pendingResult = deferred

        fadeJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive) {
                delay(tickMs)
                val t = ((System.nanoTime() - startNs) / totalNs).toFloat().coerceIn(0f, 1f)
                _factor = startFactor + (clampedTarget - startFactor) * t
                onChanged(_factor)
                if (t >= 1f) {
                    fadeJob = null
                    if (pendingResult === deferred) pendingResult = null
                    deferred.complete(true)
                    break
                }
            }
        }

        return deferred.await()
    }

    suspend fun fadeInOnPlay(durationMs: Long = playPauseStopFadeLengthMs): Boolean =
        fadeTo(1f, durationMs)

    suspend fun fadeOutOnPauseOrStop(durationMs: Long = playPauseStopFadeLengthMs): Boolean =
        fadeTo(0f, durationMs)

    fun cancel() {
        cancelInternal()
    }

    private fun cancelInternal() {
        fadeJob?.cancel()
        fadeJob = null
        val pending = pendingResult
        pendingResult = null
        if (pending != null && !pending.isCompleted) {
            pending.complete(false)
        }
    }
}
