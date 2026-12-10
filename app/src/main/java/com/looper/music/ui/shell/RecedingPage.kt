package com.looper.music.ui.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.utils.Motion
import kotlin.math.max

private const val kRecedingScaleDrop = 0.08f
private val kRecedingCornerRadius = 24.dp
private const val kRecedingDimAlpha = 0.25f

/**
 * Scales the underlying page `1f - 0.08f * t` with corner radius `24.dp * t` and a
 * `0.25f * t` black dim overlay when a modal bottom sheet opens or the Fluid Player
 * expands over it (`sheet_backdrop.dart` / `RecedingPage`).
 */
@Composable
fun RecedingPage(
    sheetProgress: Float,
    expandDepth: Float = 0f,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduced = Motion.reducedOf()
    val animatedSheetT by animateFloatAsState(
        targetValue = sheetProgress.coerceIn(0f, 1f),
        animationSpec = tween(
            durationMillis = AppDurations.medium2,
            easing = AppCurves.inOutCubic,
        ),
        label = "recedingSheetT",
    )
    val t = if (reduced) {
        0f
    } else {
        max(animatedSheetT, expandDepth.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    }

    if (t <= 0.0005f) {
        Box(modifier = modifier.fillMaxSize()) {
            content()
        }
        return
    }

    val density = LocalDensity.current
    val topPadPx = with(density) {
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx()
    }
    val scale = 1f - (kRecedingScaleDrop * t)
    val radius = kRecedingCornerRadius * t
    val dimAlpha = kRecedingDimAlpha * t

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        // Aligns scale pivot so the scaled card's top edge sits just under the status bar.
        val pivotY = (topPadPx / (kRecedingScaleDrop * heightPx)).coerceIn(0f, 1f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, pivotY)
                }
                .then(if (radius > 0.5.dp) Modifier.clip(RoundedCornerShape(radius)) else Modifier),
        ) {
            content()
            if (dimAlpha > 0.001f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = dimAlpha)),
                )
            }
        }
    }
}
