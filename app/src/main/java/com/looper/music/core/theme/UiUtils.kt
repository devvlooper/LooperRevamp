package com.looper.music.core.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

object UiScalingExtension {
    const val SCALE_FACTOR = 0.85f
    const val SP_FACTOR = 0.70f
}

/**
 * Platform-aware UI scaling and playback duration formatting helpers.
 * Mirrors `lib/core/utils/ui_utils.dart` on Android (`scale = 0.85f`, `spacingScale = 0.7f`).
 */
object UiUtils {
    const val isAndroid: Boolean = true
    const val scale: Float = 0.85f
    const val spacingScale: Float = 0.7f

    fun s(value: Float): Float = value * scale
    fun s(value: Double): Double = value * scale

    fun ts(value: Float): Float = value * scale
    fun ts(value: Double): Double = value * scale

    fun spacing(value: Float): Float = value * spacingScale
    fun spacing(value: Double): Double = value * spacingScale

    fun formatPlaybackDuration(
        durationMs: Long,
        showHours: Boolean = false,
    ): String {
        val safeMs = if (durationMs < 0L) 0L else durationMs
        val totalSeconds = safeMs / 1000L
        val seconds = (totalSeconds % 60L).toInt()
        val minutes = ((totalSeconds / 60L) % 60L).toInt()
        val hours = (totalSeconds / 3600L).toInt()
        return if (showHours || hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Formats either total [durationMs] or remaining time (`-MM:SS`) based on [showRemaining].
     */
    fun formatTotalOrRemaining(
        positionMs: Long,
        durationMs: Long,
        showRemaining: Boolean,
        showHours: Boolean = false,
    ): String {
        if (!showRemaining) {
            return formatPlaybackDuration(durationMs, showHours = showHours)
        }
        val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
        val hasHours = durationMs >= 3_600_000L
        return "-${formatPlaybackDuration(remainingMs, showHours = showHours || hasHours)}"
    }
}

/**
 * Compose scaling extensions matching Dart's `UiScalingExtension`:
 * - `.s` scales element bounds/icons by `0.85f` into [Dp]
 * - `.ts` scales font sizes by `0.85f` into [TextUnit]
 * - `.spDp` scales spacing by `0.7f` into [Dp] (avoids colliding with Compose's `TextUnit.sp`)
 */
val Number.s: Dp
    get() = (this.toFloat() * UiUtils.scale).dp

val Number.ts: TextUnit
    get() = (this.toFloat() * UiUtils.scale).sp

val Number.spDp: Dp
    get() = (this.toFloat() * UiUtils.spacingScale).dp
