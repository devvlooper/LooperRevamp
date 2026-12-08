package com.looper.music.ui.equalizer

import androidx.compose.ui.graphics.Path

/**
 * Pure geometry helpers for mapping 18-band equalizer gains (-20..+20 dB)
 * to canvas coordinates and constructing smooth cubic bezier curves.
 */
class EqualizerCurveGeometry(
    width: Float,
    height: Float,
    bandCount: Int,
    val trackTop: Float = 8f,
    bottomPadding: Float = 8f,
) {
    val colWidth: Float = if (bandCount > 0) width / bandCount else width
    val trackBottom: Float = height - bottomPadding
    val trackHeight: Float = (trackBottom - trackTop).coerceAtLeast(1f)

    fun mapY(gainDb: Double): Float {
        val percent = ((gainDb + 20.0) / 40.0).coerceIn(0.0, 1.0).toFloat()
        val thumbBottom = percent * trackHeight
        return trackBottom - thumbBottom
    }

    fun mapX(index: Int): Float = (index + 0.5f) * colWidth

    fun buildCubicPath(values: List<Double>): Path {
        val path = Path()
        if (values.isEmpty()) return path
        path.moveTo(mapX(0), mapY(values[0]))
        for (i in 0 until values.size - 1) {
            val x1 = mapX(i)
            val y1 = mapY(values[i])
            val x2 = mapX(i + 1)
            val y2 = mapY(values[i + 1])
            val stepX = x2 - x1
            path.cubicTo(
                x1 + stepX / 2f, y1,
                x2 - stepX / 2f, y2,
                x2, y2,
            )
        }
        return path
    }
}
