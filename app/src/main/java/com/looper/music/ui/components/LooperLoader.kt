package com.looper.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.looper.music.core.utils.Motion
import kotlin.math.PI
import kotlin.math.sin

/**
 * The app's loading mark: four rounded equalizer bars rising and falling as one wave in the
 * accent colour. Code-drawn so it is crisp at any size. With Reduce Motion it holds still.
 */
@Composable
fun LooperLoader(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val reduced = Motion.reducedOf()
    val t = if (reduced) {
        0.3f
    } else {
        val transition = rememberInfiniteTransition(label = "looperLoader")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "looperLoaderWave",
        )
        animated
    }

    val topColor = lerp(color, Color.White, 0.35f)
    val bottomColor = color.copy(alpha = 0.75f)

    Canvas(modifier = modifier.size(size)) {
        val bars = 4
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.6f / bars
        val gap = (w - barW * bars) / (bars + 1)
        val radius = CornerRadius(barW / 2f, barW / 2f)

        for (i in 0 until bars) {
            val phase = (t - i.toFloat() / bars) * 2f * PI.toFloat()
            val k = 0.5f + 0.5f * sin(phase)
            val barH = h * (0.28f + 0.72f * k)
            val left = gap + i * (barW + gap)
            val top = (h - barH) / 2f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(topColor, bottomColor),
                    startY = top,
                    endY = top + barH,
                ),
                topLeft = Offset(left, top),
                size = Size(barW, barH),
                cornerRadius = radius,
            )
        }
    }
}
