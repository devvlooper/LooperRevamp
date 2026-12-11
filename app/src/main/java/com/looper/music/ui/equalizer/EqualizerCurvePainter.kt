package com.looper.music.ui.equalizer

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * 1:1 port of `EqualizerCurvePainter` (`lib/ui/android/player/equalizer/equalizer_curve_painter.dart`).
 */
@Composable
fun EqualizerCurvePainter(
    bandGains: List<Float>,
    accentColor: Color,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (bandGains.isEmpty()) return@Canvas
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val lineColor = if (enabled) accentColor else Color.White.copy(alpha = 0.35f)
        val path = Path()
        bandGains.forEachIndexed { idx, gainDb ->
            val x = if (bandGains.size == 1) w / 2f else idx.toFloat() / (bandGains.size - 1) * w
            val norm = (gainDb / 15f).coerceIn(-1f, 1f)
            val y = midY - norm * (h * 0.42f)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
