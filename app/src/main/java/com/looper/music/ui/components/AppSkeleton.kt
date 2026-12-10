package com.looper.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.looper.music.core.motion.PauseWhenOffscreen
import com.looper.music.core.utils.Motion

val LocalSkeletonBrush = compositionLocalOf<Brush?> { null }

/**
 * Shared loading skeleton wrapper matching `app_skeleton.dart`: faint white bones (`0.07f` alpha)
 * on dark backgrounds with a 1600ms accent-tinted shimmer highlight (`lerp(White, accent, 0.35f)`
 * at `0.2f` alpha). Holds still when Reduce Motion is enabled and pauses when off-screen.
 */
@Composable
fun AppSkeleton(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val reduced = Motion.reducedOf()
    val baseColor = Color.White.copy(alpha = 0.07f)
    val highlightColor = lerp(Color.White, accent, 0.35f).copy(alpha = 0.2f)

    PauseWhenOffscreen(modifier = modifier) { _ ->
        val brush = if (reduced) {
            Brush.linearGradient(listOf(baseColor, baseColor))
        } else {
            val transition = rememberInfiniteTransition(label = "appSkeleton")
            val progress by transition.animateFloat(
                initialValue = -1f,
                targetValue = 2f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1600, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "appSkeletonSweep",
            )
            Brush.linearGradient(
                colors = listOf(baseColor, highlightColor, baseColor),
                start = Offset(progress * 600f, 0f),
                end = Offset((progress + 1f) * 600f, 200f),
            )
        }

        CompositionLocalProvider(LocalSkeletonBrush provides brush) {
            Box(
                modifier = Modifier.drawWithContent {
                    drawContent()
                },
            ) {
                content()
            }
        }
    }
}

@Composable
fun Modifier.skeletonBone(): Modifier {
    val brush = LocalSkeletonBrush.current ?: return this.background(Color.White.copy(alpha = 0.07f))
    return this.background(brush)
}
