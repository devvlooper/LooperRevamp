package com.looper.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Looper's add-to-queue mark: stepped queue lines with a round badge holding a plus,
 * or a checkmark once [queued] is true.
 */
@Composable
fun QueueAddIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    color: Color = LocalContentColor.current,
    queued: Boolean = false,
) {
    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
    ) {
        val s = this.size.width / 24f
        val lineStroke = 2.2f * s
        drawLine(color, Offset(3f * s, 6f * s), Offset(19f * s, 6f * s), strokeWidth = lineStroke, cap = StrokeCap.Round)
        drawLine(color, Offset(3f * s, 11.5f * s), Offset(11f * s, 11.5f * s), strokeWidth = lineStroke, cap = StrokeCap.Round)
        drawLine(color, Offset(3f * s, 17f * s), Offset(8f * s, 17f * s), strokeWidth = lineStroke, cap = StrokeCap.Round)

        val center = Offset(16.5f * s, 16f * s)
        val radius = 6f * s
        drawCircle(color = color, radius = radius, center = center)

        val cutStroke = 1.9f * s
        if (queued) {
            val path = Path().apply {
                moveTo(center.x - 2.6f * s, center.y + 0.2f * s)
                lineTo(center.x - 0.6f * s, center.y + 2.2f * s)
                lineTo(center.x + 2.8f * s, center.y - 1.8f * s)
            }
            drawPath(
                path = path,
                color = Color.Transparent,
                style = Stroke(width = cutStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
                blendMode = BlendMode.Clear,
            )
        } else {
            val a = 2.7f * s
            drawLine(
                color = Color.Transparent,
                start = Offset(center.x - a, center.y),
                end = Offset(center.x + a, center.y),
                strokeWidth = cutStroke,
                cap = StrokeCap.Round,
                blendMode = BlendMode.Clear,
            )
            drawLine(
                color = Color.Transparent,
                start = Offset(center.x, center.y - a),
                end = Offset(center.x, center.y + a),
                strokeWidth = cutStroke,
                cap = StrokeCap.Round,
                blendMode = BlendMode.Clear,
            )
        }
    }
}
