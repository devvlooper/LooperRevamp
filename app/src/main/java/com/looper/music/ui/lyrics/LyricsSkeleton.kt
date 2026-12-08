package com.looper.music.ui.lyrics

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Shimmering placeholder bars matched to lyrics typography & `top: 60.dp, horizontal: 24.dp`
 * insets so loading -> loaded transition never jumps.
 */
@Composable
fun LyricsSkeleton(
    modifier: Modifier = Modifier,
    fontScale: Float = 1f,
    baseColor: Color = Color.White,
    alignment: Alignment.Horizontal = Alignment.Start,
) {
    val transition = rememberInfiniteTransition(label = "lyricsSkeleton")
    val shimmerX by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerX",
    )

    val widths = listOf(0.82f, 0.64f, 0.90f, 0.55f, 0.78f, 0.68f, 0.85f, 0.50f)
    val barHeight = (22f * fontScale).coerceIn(16f, 36f).dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 60.dp, start = 24.dp, end = 24.dp),
        verticalArrangement = Arrangement.spacedBy((18f * fontScale).dp),
        horizontalAlignment = alignment,
    ) {
        widths.forEachIndexed { index, fraction ->
            val brush = Brush.linearGradient(
                colors = listOf(
                    baseColor.copy(alpha = 0.08f),
                    baseColor.copy(alpha = 0.22f),
                    baseColor.copy(alpha = 0.08f),
                ),
                start = Offset(shimmerX * 600f - 200f, 0f),
                end = Offset(shimmerX * 600f + 200f, 0f),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(if (index == 2) barHeight * 1.15f else barHeight)
                    .clip(RoundedCornerShape(8.dp))
                    .background(brush),
            )
        }
    }
}
