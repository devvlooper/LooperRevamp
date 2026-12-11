package com.looper.music.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun FavoriteButtonWithGlow(
    isFavorite: Boolean,
    onToggle: () -> Unit,
    accentColor: Color = AppColors.Red,
    celebrationEnabled: Boolean = true,
    onTriggerCelebration: ((Boolean) -> Unit)? = null,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val glowProgress = remember { Animatable(1f) }
    var lastFav by remember { mutableStateOf(isFavorite) }

    LaunchedEffect(isFavorite) {
        if (isFavorite != lastFav) {
            lastFav = isFavorite
            if (celebrationEnabled && onTriggerCelebration != null) {
                onTriggerCelebration(isFavorite)
            } else if (isFavorite) {
                glowProgress.snapTo(0f)
                glowProgress.animateTo(1f, tween(1000, easing = FastOutSlowInEasing))
            }
        }
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        if (glowProgress.value < 0.99f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val p = glowProgress.value
                val r = this.size.minDimension * (0.35f + p * 0.55f)
                val alpha = (1f - p).coerceIn(0f, 1f)
                for (i in 0 until 12) {
                    val a = (i * 2.0 * PI / 12.0).toFloat()
                    drawCircle(
                        color = accentColor.copy(alpha = alpha * 0.85f),
                        radius = 2.5.dp.toPx() * (1f - p * 0.5f),
                        center = Offset(center.x + cos(a) * r, center.y + sin(a) * r),
                    )
                }
            }
        }
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle()
            },
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                tint = if (isFavorite) accentColor else Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

/**
 * Full-screen overlay slot hosting the 1320ms Like celebration (bezier flight +
 * 6-lobe shockwaves + 14 orbiting stars) and 400ms DislikeRecoil.
 */
@Composable
fun LikeCelebrationSlot(
    triggerId: Int,
    isLike: Boolean,
    accentColor: Color = AppColors.Red,
    modifier: Modifier = Modifier,
) {
    if (triggerId == 0) return

    val progress = remember { Animatable(0f) }
    var activeKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(triggerId) {
        activeKey = triggerId
        progress.snapTo(0f)
        val duration = if (isLike) 1320 else 400
        progress.animateTo(1f, tween(duration, easing = LinearEasing))
        activeKey = 0
    }

    if (activeKey == 0) return

    val p = progress.value
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (isLike) {
                val centerTarget = Offset(w / 2f, h * 0.36f)
                val startPos = Offset(w * 0.82f, h * 0.72f)
                val ctrl = Offset(w * 0.90f, h * 0.48f)

                val heartPos = when {
                    p < 0.258f -> { // 0..340ms: quadratic bezier lift
                        val t = p / 0.258f
                        val u = 1f - t
                        Offset(
                            u * u * startPos.x + 2 * u * t * ctrl.x + t * t * centerTarget.x,
                            u * u * startPos.y + 2 * u * t * ctrl.y + t * t * centerTarget.y,
                        )
                    }
                    p < 0.652f -> centerTarget // 340..860ms: bloom + shockwaves + stars
                    else -> { // 860..1320ms: return bezier
                        val t = (p - 0.652f) / 0.348f
                        val u = 1f - t
                        Offset(
                            u * u * centerTarget.x + 2 * u * t * ctrl.x + t * t * startPos.x,
                            u * u * centerTarget.y + 2 * u * t * ctrl.y + t * t * startPos.y,
                        )
                    }
                }

                // 5-dot stardust trail during flight
                if (p < 0.258f || p > 0.652f) {
                    for (i in 1..5) {
                        drawCircle(
                            color = accentColor.copy(alpha = (0.7f - i * 0.12f).coerceAtLeast(0.1f)),
                            radius = (5 - i).dp.toPx(),
                            center = heartPos + Offset(i * 6f, i * 8f),
                        )
                    }
                }

                // 3 harmonic 6-lobe wavy shockwave rings + 14 orbiting mini-stars
                if (p in 0.258f..0.75f) {
                    val bp = ((p - 0.258f) / 0.492f).coerceIn(0f, 1f)
                    val alpha = (1f - bp).coerceIn(0f, 1f)
                    for (ring in 0 until 3) {
                        val ringR = (36.dp.toPx() + bp * (90f + ring * 34f).dp.toPx())
                        val path = Path()
                        val steps = 48
                        for (s in 0..steps) {
                            val a = (s.toFloat() / steps) * 2f * PI.toFloat()
                            val wave = sin(a * 6f + bp * 4f) * 6.dp.toPx() * (1f - bp)
                            val rr = ringR + wave
                            val pt = Offset(centerTarget.x + cos(a) * rr, centerTarget.y + sin(a) * rr)
                            if (s == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                        }
                        path.close()
                        drawPath(
                            path = path,
                            color = accentColor.copy(alpha = alpha * (0.65f - ring * 0.15f)),
                            style = Stroke(width = 2.5.dp.toPx()),
                        )
                    }
                    for (star in 0 until 14) {
                        val a = (star.toFloat() / 14f) * 2f * PI.toFloat() + bp * 2.2f
                        val r = 44.dp.toPx() + bp * 76.dp.toPx()
                        drawCircle(
                            color = Color.White.copy(alpha = alpha * 0.9f),
                            radius = 3.dp.toPx() * (1f - bp * 0.4f),
                            center = Offset(centerTarget.x + cos(a) * r, centerTarget.y + sin(a) * r),
                        )
                    }
                }

                drawCircle(
                    color = accentColor.copy(alpha = (1f - (p - 0.85f).coerceAtLeast(0f) * 6f).coerceIn(0f, 1f)),
                    radius = 18.dp.toPx(),
                    center = heartPos,
                )
            } else {
                // DislikeRecoil (400ms): 6 burst shards + shrinking 5-lobe ring
                val alpha = (1f - p).coerceIn(0f, 1f)
                val r = (1f - p) * 42.dp.toPx() + 12.dp.toPx()
                for (i in 0 until 6) {
                    val a = (i.toFloat() / 6f) * 2f * PI.toFloat()
                    val shardR = 16.dp.toPx() + p * 44.dp.toPx()
                    drawCircle(
                        color = Color.White.copy(alpha = alpha * 0.7f),
                        radius = 2.5.dp.toPx(),
                        center = Offset(center.x + cos(a) * shardR, center.y + sin(a) * shardR),
                    )
                }
                drawCircle(
                    color = Color.White.copy(alpha = alpha * 0.5f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

/**
 * 1:1 port of `LikedGlowPainter` (`lib/ui/android/player/expanded/favorite_button.dart`).
 */
@Composable
fun LikedGlowPainter(
    color: Color,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val alpha = (0.35f * progress).coerceIn(0f, 1f)
        drawCircle(
            color = color.copy(alpha = alpha),
            radius = size.minDimension * 0.45f,
            center = center,
        )
    }
}
