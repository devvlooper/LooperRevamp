package com.looper.music.ui.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppMotion
import com.looper.music.core.theme.AppSprings

/**
 * Scales the underlying page `1f - 0.08f * t` with corner radius `28.dp * t`
 * smoothly using spring physics when a modal bottom sheet opens (`t` in 0f..1f).
 */
@Composable
fun RecedingPage(
    sheetProgress: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduced = AppMotion.isReducedMotion()
    val animatedT by animateFloatAsState(
        targetValue = sheetProgress.coerceIn(0f, 1f),
        animationSpec = AppSprings.fluid,
        label = "recedingSheetT",
    )
    val t = if (reduced) 0f else animatedT.coerceIn(0f, 1f)
    val scale = 1f - (0.06f * t)
    val radius = 24.dp * t

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (radius > 0.5.dp) Modifier.clip(RoundedCornerShape(radius)) else Modifier),
    ) {
        content()
    }
}
