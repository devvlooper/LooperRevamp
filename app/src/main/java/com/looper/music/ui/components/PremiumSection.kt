package com.looper.music.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations

val LocalTransitionInProgress = compositionLocalOf { false }

object TransitionStatusProvider {
    @Composable
    fun of(): Boolean = LocalTransitionInProgress.current
}

/**
 * Shared glass/surface container matching `premium_section.dart`:
 * - Border: `#FFFFFF @ 0.05f`, `0.8.dp`
 * - Blur fill: `#FFFFFF @ 0.05f` (with API 31+ `Modifier.blur` when active)
 * - Non-blur / disabled-blur fallback: `surfaceContainer` (or `#FFFFFF @ 0.05f` when `!keepSurfaceOnDisableBlur`)
 * - Shadow: `#000000 @ 0.40f`, `elevation = 15.dp`
 * - Optional tap with [BouncyTap] (`1.0f -> 0.95f`).
 */
@Composable
fun PremiumSection(
    borderRadius: Shape,
    modifier: Modifier = Modifier,
    onTap: (() -> Unit)? = null,
    padding: Dp = 0.dp,
    backgroundColor: Color? = null,
    showBorder: Boolean = true,
    showShadow: Boolean = false,
    blurAmount: Float = 3f,
    useBlur: Boolean = false,
    forceNoBlur: Boolean = false,
    forceBlur: Boolean = false,
    keepSurfaceOnDisableBlur: Boolean = false,
    disableBlurSetting: Boolean = false,
    honorDisableBlur: Boolean = true,
    animate: Boolean = false,
    useCenter: Boolean = true,
    forceTransparent: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val disableBlur = disableBlurSetting && honorDisableBlur
    val isTransitioning = TransitionStatusProvider.of()
    val isBlurActive = (useBlur || forceBlur) && !disableBlur && !isTransitioning
    val enableBlur = isBlurActive && !forceNoBlur && !forceTransparent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val targetBg = when {
        forceTransparent -> Color.Transparent
        backgroundColor != null -> backgroundColor
        isBlurActive -> Color.White.copy(alpha = 0.05f)
        (useBlur || forceBlur) -> when {
            isTransitioning -> Color.Black.copy(alpha = 0.12f)
            disableBlur && !keepSurfaceOnDisableBlur -> Color.White.copy(alpha = 0.05f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        }
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val resolvedBg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = if (animate) AppDurations.medium4 else 0, easing = AppCurves.standard),
        label = "premiumSectionBg",
    )

    val boxModifier = modifier
        .then(
            if (showShadow) {
                Modifier.shadow(
                    elevation = 15.dp,
                    shape = borderRadius,
                    ambientColor = Color.Black.copy(alpha = 0.4f),
                    spotColor = Color.Black.copy(alpha = 0.4f),
                )
            } else {
                Modifier
            },
        )
        .clip(borderRadius)
        .then(
            if (enableBlur && blurAmount > 0f) {
                Modifier.blur(blurAmount.coerceIn(0f, 40f).dp)
            } else {
                Modifier
            },
        )
        .background(resolvedBg, borderRadius)
        .then(
            if (showBorder && !forceTransparent) {
                Modifier.border(BorderStroke(0.8.dp, Color.White.copy(alpha = 0.05f)), borderRadius)
            } else {
                Modifier
            },
        )
        .padding(padding)

    val body: @Composable () -> Unit = {
        Box(
            modifier = boxModifier,
            contentAlignment = if (useCenter) Alignment.Center else Alignment.TopStart,
            content = content,
        )
    }

    if (onTap != null) {
        BouncyTap(onTap = onTap) {
            body()
        }
    } else {
        body()
    }
}

@Composable
fun BouncyTap(
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1.0f,
        animationSpec = tween(durationMillis = AppDurations.short2, easing = AppCurves.standard),
        label = "bouncyTapScale",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(onTap) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        val released = tryAwaitRelease()
                        pressed = false
                        if (released) onTap()
                    },
                )
            },
    ) {
        content()
    }
}
