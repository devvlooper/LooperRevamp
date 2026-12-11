package com.looper.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import com.looper.music.ui.components.ArtworkBox
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

@Composable
fun GestureArtwork(
    artworkPath: String?,
    title: String,
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    previousArtworkPath: String? = null,
    nextArtworkPath: String? = null,
    shape: Shape = RectangleShape,
    modifier: Modifier = Modifier,
    onTap: () -> Unit = {},
    onDoubleTapSeek: (deltaMs: Long) -> Unit = {},
    onSwipeNext: () -> Unit = {},
    onSwipePrevious: () -> Unit = {},
    onLongPress: () -> Unit = {},
    onExtendedHold: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Precache neighbor covers in Coil
    LaunchedEffect(previousArtworkPath, nextArtworkPath) {
        val loader = context.imageLoader
        listOfNotNull(previousArtworkPath, nextArtworkPath).forEach { path ->
            val model = if (path.startsWith("http")) path else File(path)
            loader.enqueue(ImageRequest.Builder(context).data(model).build())
        }
    }

    val playZoom by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.985f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
        label = "play_pause_zoom",
    )

    var widthPx by remember { mutableFloatStateOf(1f) }
    val dragX = remember { Animatable(0f) }
    var seekOverlay by remember { mutableIntStateOf(0) } // -10, +10, 0
    var showHoldHint by remember { mutableStateOf(false) }

    LaunchedEffect(seekOverlay) {
        if (seekOverlay != 0) {
            delay(650)
            seekOverlay = 0
        }
    }

    LaunchedEffect(showHoldHint) {
        if (showHoldHint) {
            delay(2200)
            showHoldHint = false
        }
    }

    val progress = (abs(dragX.value) / widthPx).coerceIn(0f, 1f)
    val outgoingScale = (1f - progress * 0.05f) * playZoom
    val outgoingAlpha = 1f - progress * 0.25f

    Box(
        modifier = modifier
            .clip(shape)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            // Horizontal swipe with vertical rejection (> 6px) + 0.30w threshold + 0.18w rubberBand
            .pointerInput(hasPrevious, hasNext) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockedHorizontal = false
                    var rejected = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (lockedHorizontal) {
                                val vx = tracker.calculateVelocity().x
                                val projected = dragX.value + vx * 0.15f
                                val threshold = widthPx * 0.30f
                                scope.launch {
                                    when {
                                        projected <= -threshold && hasNext -> {
                                            dragX.animateTo(-widthPx, tween(180))
                                            onSwipeNext()
                                            dragX.snapTo(0f)
                                        }
                                        projected >= threshold && hasPrevious -> {
                                            dragX.animateTo(widthPx, tween(180))
                                            onSwipePrevious()
                                            dragX.snapTo(0f)
                                        }
                                        else -> {
                                            dragX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                        }
                                    }
                                }
                            }
                            break
                        }

                        val dx = change.position.x - change.previousPosition.x
                        val dy = change.position.y - change.previousPosition.y
                        totalDx += dx
                        totalDy += dy
                        tracker.addPosition(change.uptimeMillis, change.position)

                        if (!lockedHorizontal && !rejected) {
                            if (abs(totalDy) > 6f && abs(totalDy) > abs(totalDx)) {
                                rejected = true
                            } else if (abs(totalDx) > 8f && abs(totalDx) > abs(totalDy)) {
                                lockedHorizontal = true
                            }
                        }

                        if (lockedHorizontal) {
                            change.consume()
                            val raw = dragX.value + dx
                            val maxEdge = widthPx * 0.18f
                            val clamped = when {
                                raw < 0f && !hasNext -> raw.coerceAtLeast(-maxEdge)
                                raw > 0f && !hasPrevious -> raw.coerceAtMost(maxEdge)
                                else -> raw.coerceIn(-widthPx, widthPx)
                            }
                            scope.launch { dragX.snapTo(clamped) }
                        }
                    }
                }
            }
            // Tap, double-tap ±10s, 500ms long-press, 3000ms extended hold
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { offset ->
                        if (offset.x < widthPx / 2f) {
                            seekOverlay = -10
                            onDoubleTapSeek(-10_000L)
                        } else {
                            seekOverlay = 10
                            onDoubleTapSeek(10_000L)
                        }
                    },
                    onLongPress = {
                        showHoldHint = true
                        onLongPress()
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val job = scope.launch {
                        delay(3000L)
                        showHoldHint = false
                        onExtendedHold()
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed || (change.position - down.position).getDistance() > 24f) {
                            job.cancel()
                            break
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Incoming neighbor artwork
        if (dragX.value < -2f && hasNext) {
            NeighborArtwork(
                path = nextArtworkPath,
                title = title,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = widthPx + dragX.value },
            )
        } else if (dragX.value > 2f && hasPrevious) {
            NeighborArtwork(
                path = previousArtworkPath,
                title = title,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = -widthPx + dragX.value },
            )
        }

        // Current artwork (GPU fade/scale + crossfade on track change)
        Crossfade(
            targetState = artworkPath,
            animationSpec = tween(220),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = dragX.value
                    scaleX = outgoingScale
                    scaleY = outgoingScale
                    alpha = outgoingAlpha
                },
            label = "gestureArtworkCrossfade",
        ) { path ->
            ArtworkBox(
                artPath = path,
                contentDescription = title,
                cornerRadius = 0.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // ±10s double-tap indicator
        AnimatedVisibility(
            visible = seekOverlay != 0,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(260)),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (seekOverlay < 0) Icons.Rounded.Replay10 else Icons.Rounded.Forward10,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = if (seekOverlay < 0) "-10s" else "+10s",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // 500ms hold hint for 3000ms style picker
        AnimatedVisibility(
            visible = showHoldHint,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(260)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp),
        ) {
            Text(
                text = "Hold for Player Styles",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun NeighborArtwork(
    path: String?,
    title: String,
    modifier: Modifier = Modifier,
) {
    if (!path.isNullOrBlank()) {
        val model = if (path.startsWith("http")) path else File(path)
        AsyncImage(
            model = model,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        ArtworkBox(artPath = null, contentDescription = title, modifier = modifier)
    }
}

/**
 * 1:1 port of `GestureArtworkWithFeedback` (`lib/ui/android/player/expanded/gesture_artwork.dart`).
 */
@Composable
fun GestureArtworkWithFeedback(
    artworkPath: String?,
    title: String,
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    previousArtworkPath: String? = null,
    nextArtworkPath: String? = null,
    shape: Shape = RectangleShape,
    modifier: Modifier = Modifier,
    onTap: () -> Unit = {},
    onDoubleTapSeek: (deltaMs: Long) -> Unit = {},
    onSwipeNext: () -> Unit = {},
    onSwipePrevious: () -> Unit = {},
    onLongPress: () -> Unit = {},
    onExtendedHold: () -> Unit = {},
) {
    GestureArtwork(
        artworkPath = artworkPath,
        title = title,
        isPlaying = isPlaying,
        hasPrevious = hasPrevious,
        hasNext = hasNext,
        previousArtworkPath = previousArtworkPath,
        nextArtworkPath = nextArtworkPath,
        shape = shape,
        modifier = modifier,
        onTap = onTap,
        onDoubleTapSeek = onDoubleTapSeek,
        onSwipeNext = onSwipeNext,
        onSwipePrevious = onSwipePrevious,
        onLongPress = onLongPress,
        onExtendedHold = onExtendedHold,
    )
}
