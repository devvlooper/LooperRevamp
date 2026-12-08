package com.looper.music.ui.welcome

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.LooperLottieLoading
import com.looper.music.core.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The first-scan animation (welcome scan and the first library scan),
 * shown on a tilted 3D stage: leaned back in perspective, swaying slowly,
 * with a soft glow on the "floor" below it.
 */
@Composable
fun FirstScanStage(
    modifier: Modifier = Modifier,
    maxWidth: Dp = 360.dp,
    tiltRadians: Float = 0.38f,
) {
    val accent = MaterialTheme.colorScheme.primary
    val reducedMotion = rememberReducedMotion()
    val screenH = LocalConfiguration.current.screenHeightDp.dp

    val swayPhase by if (reducedMotion) {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    } else {
        val transition = rememberInfiniteTransition(label = "firstScanSway")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "swayPhase",
        )
    }

    BoxWithConstraints(modifier = modifier) {
        val width = min(maxWidth.value, this.maxWidth.value).dp
        val height = min(width.value * 0.75f, screenH.value * 0.36f).dp
        val density = LocalDensity.current
        val widthPx = with(density) { width.toPx() }
        val cameraDistancePx = with(density) { 12.dp.toPx() } // ~0.0014 perspective

        val tiltDeg = (tiltRadians * 180f / PI.toFloat())
        val rotXDeg = tiltDeg + (0.035f * sin(swayPhase) * 180f / PI.toFloat())
        val rotYDeg = (0.12f * sin(swayPhase + (PI / 3.0).toFloat()) * 180f / PI.toFloat())
        val glowOffsetX = (widthPx * 0.04f * sin(swayPhase)).roundToInt()

        Box(
            modifier = Modifier
                .width(width)
                .height(height),
            contentAlignment = Alignment.Center,
        ) {
            // Floor glow just under the art, drifting with the sway.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(glowOffsetX, 0) }
                    .width(width * 0.7f)
                    .height(width * 0.7f * 0.22f)
                    .graphicsLayer {
                        scaleY = 0.22f
                    }
                    .background(
                        brush = Brush.radialGradient(
                            0.0f to accent.copy(alpha = 0.34f),
                            0.5f to accent.copy(alpha = 0.10f),
                            1.0f to Color.Transparent,
                        ),
                    ),
            )

            // 3D tilted Lottie stage
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        cameraDistance = cameraDistancePx * 8f
                        rotationX = rotXDeg
                        rotationY = rotYDeg
                        transformOrigin = TransformOrigin.Center
                    },
                contentAlignment = Alignment.Center,
            ) {
                LooperLottieLoading(
                    modifier = Modifier.size(min(width.value, height.value).dp),
                )
            }
        }
    }
}
