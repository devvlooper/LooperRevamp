package com.looper.music.ui.lyrics

import kotlin.math.roundToInt

/**
 * 1:1 port of `LyricsScale` (`lib/features/playback/presentation/widgets/lyrics/lyrics_scale.dart`).
 */
object LyricsScale {
    const val MIN = 0.6
    const val MAX = 2.5
    const val STEP = 0.1

    fun normalize(value: Double): Double {
        if (!value.isFinite() || value <= 0.0) return 1.0
        return value.coerceIn(MIN, MAX)
    }

    fun stepBy(value: Double, direction: Int): Double {
        val stepped = normalize(value) + if (direction > 0) STEP else -STEP
        return ((stepped * 10.0).roundToInt() / 10.0).coerceIn(MIN, MAX)
    }

    fun auto(paneWidth: Double): Double {
        if (paneWidth.isNaN()) return 1.0
        return (paneWidth / 760.0).coerceIn(1.0, 1.6)
    }
}
