package com.looper.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.platform.TouchHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The first letter of [text] as a fast-scroll section label: an upper-case Unicode letter,
 * or `#` for anything else (digits, symbols, empty).
 */
fun fastScrollLetter(text: String?): String {
    val trimmed = text?.trim().orEmpty()
    if (trimmed.isEmpty()) return "#"
    val firstCodePoint = trimmed.codePointAt(0)
    val upper = Character.toUpperCase(firstCodePoint)
    return if (Character.isLetter(upper)) String(Character.toChars(upper)) else "#"
}

@Composable
fun FastScroller(
    listState: LazyListState,
    itemCount: Int,
    labelForIndex: (Int) -> String,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(top = 12.dp, bottom = 12.dp, end = 4.dp),
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary

    var isDragging by remember { mutableStateOf(false) }
    var isVisible by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var lastHapticLabel by remember { mutableStateOf("") }

    val shouldShowScroller by remember(itemCount) {
        derivedStateOf {
            val visibleCount = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
            itemCount >= visibleCount * 3
        }
    }

    val scrollFraction by remember(itemCount) {
        derivedStateOf {
            if (itemCount <= 1) 0f
            else (listState.firstVisibleItemIndex.toFloat() / (itemCount - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(listState.isScrollInProgress, isDragging) {
        if (listState.isScrollInProgress || isDragging) {
            isVisible = true
        } else if (isVisible) {
            delay(1400L)
            if (!isDragging && !listState.isScrollInProgress) {
                isVisible = false
            }
        }
    }

    if (!shouldShowScroller) return

    val activeFraction = if (isDragging) dragFraction else scrollFraction
    val currentIndex = (activeFraction * (itemCount - 1).coerceAtLeast(0)).roundToInt().coerceIn(0, (itemCount - 1).coerceAtLeast(0))
    val currentLabel = if (itemCount > 0) labelForIndex(currentIndex) else ""

    LaunchedEffect(currentLabel, isDragging) {
        if (isDragging && currentLabel.isNotBlank() && currentLabel != lastHapticLabel) {
            lastHapticLabel = currentLabel
            TouchHaptics.tick(view)
        }
    }

    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 5.dp,
        animationSpec = tween(durationMillis = 120),
        label = "thumbWidth",
    )

    AnimatedVisibility(
        visible = isVisible || isDragging,
        enter = fadeIn(tween(AppDurations.short4)),
        exit = fadeOut(tween(AppDurations.short4)),
        modifier = modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            val density = LocalDensity.current
            val trackHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
            val thumbHeightPx = with(density) { 52.dp.toPx() }
            val maxOffsetPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
            val thumbOffsetPx = (activeFraction * maxOffsetPx).roundToInt()
            val bubbleGapPx = with(density) { 48.dp.toPx() }.roundToInt()

            // Draggable right-edge track
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(36.dp)
                    .pointerInput(itemCount, maxOffsetPx) {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                isVisible = true
                                val frac = (offset.y / trackHeightPx).coerceIn(0f, 1f)
                                dragFraction = frac
                                val idx = (frac * (itemCount - 1).coerceAtLeast(0)).roundToInt()
                                scope.launch { listState.scrollToItem(idx) }
                            },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                val frac = (change.position.y / trackHeightPx).coerceIn(0f, 1f)
                                dragFraction = frac
                                val idx = (frac * (itemCount - 1).coerceAtLeast(0)).roundToInt()
                                scope.launch { listState.scrollToItem(idx) }
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false },
                        )
                    },
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = AppSpacing.s4)
                        .offset { IntOffset(0, thumbOffsetPx) }
                        .size(width = thumbWidth, height = 52.dp)
                        .clip(RoundedCornerShape(AppRadius.md))
                        .background(if (isDragging) accent else Color.White.copy(alpha = 0.45f)),
                )
            }

            // 56.dp LabelBubble when dragging (`_LabelBubble`)
            if (isDragging && currentLabel.isNotBlank()) {
                val bubbleShape = RoundedCornerShape(AppRadius.xxl)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(x = -bubbleGapPx, y = (thumbOffsetPx - 2).coerceAtLeast(0)) }
                        .defaultMinSize(minWidth = 56.dp)
                        .widthIn(max = 220.dp)
                        .height(56.dp)
                        .shadow(elevation = 12.dp, shape = bubbleShape, ambientColor = Color.Black.copy(alpha = 0.38f), spotColor = Color.Black.copy(alpha = 0.38f))
                        .clip(bubbleShape)
                        .background(accent)
                        .padding(horizontal = AppSpacing.s16),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = currentLabel,
                        style = AppFonts.familyStyle(
                            assets = assets,
                            familyName = AppFonts.JOST,
                            color = Color.White,
                            fontSize = if (currentLabel.length > 2) 16.sp else 24.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
