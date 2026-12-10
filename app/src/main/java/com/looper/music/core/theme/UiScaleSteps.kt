package com.looper.music.core.theme

import kotlin.math.abs

/**
 * Whole-UI scale steps a user can pick. Past 120% a 360dp phone has under 300dp of layout room.
 */
object UiScaleSteps {
    val steps: List<Float> = listOf(0.8f, 0.9f, 1.0f, 1.1f, 1.2f)

    /**
     * Nearest valid step. Unusable inputs (NaN, infinite, <= 0) normalize to 1.0f (100%).
     */
    fun normalize(value: Float): Float {
        if (!value.isFinite() || value <= 0f) return 1.0f
        return steps.reduce { a, b ->
            if (abs(value - a) <= abs(value - b)) a else b
        }
    }

    fun next(value: Float): Float {
        val index = steps.indexOf(normalize(value))
        return steps[(index + 1).coerceIn(0, steps.lastIndex)]
    }

    fun previous(value: Float): Float {
        val index = steps.indexOf(normalize(value))
        return steps[(index - 1).coerceIn(0, steps.lastIndex)]
    }
}
