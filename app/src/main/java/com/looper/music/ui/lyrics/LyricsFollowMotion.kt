package com.looper.music.ui.lyrics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 1:1 port of `LyricsFollowMotion` (`lyrics_follow_motion.dart`).
 */
typealias LyricsFollowMotion = LyricsFollowMotionState

/**
 * 1:1 port of `LyricsFollowOffset` (`lyrics_follow_motion.dart`).
 */
@Composable
fun LyricsFollowOffset(
    offsetY: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.graphicsLayer {
            translationY = offsetY
        },
    ) {
        content()
    }
}

/**
 * Coordinates upper-third auto-scroll (`470ms` target, staggered `34ms` wave up to `6` steps),
 * user-drag pause (`isBrowsing = true`), idle auto-resume, and the `"Resume sync"` pill.
 */
@Stable
class LyricsFollowMotionState(
    val listState: LazyListState,
) {
    var isBrowsing by mutableStateOf(false)
        private set

    fun pauseForBrowsing() {
        isBrowsing = true
    }

    fun resumeSync() {
        isBrowsing = false
    }

    /**
     * Returns the staggered wave delay in ms for a line at [index] relative to [activeIndex].
     */
    fun waveDelayMs(index: Int, activeIndex: Int): Int {
        val distance = abs(index - activeIndex).coerceAtMost(6)
        return distance * 34
    }

    companion object {
        const val FOLLOW_DURATION_MS = 470
        const val WAVE_STEP_MS = 34
        const val MAX_WAVE_STEPS = 6
        const val IDLE_RESUME_MS = 4000L
    }
}

@Composable
fun rememberLyricsFollowMotion(
    listState: LazyListState,
    activeIndex: Int,
    isSynced: Boolean,
): LyricsFollowMotionState {
    val motion = remember(listState) { LyricsFollowMotionState(listState) }

    // Detect user drag
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            motion.pauseForBrowsing()
        }
    }

    // Auto-resume after idle timeout
    LaunchedEffect(motion.isBrowsing) {
        if (motion.isBrowsing) {
            delay(LyricsFollowMotionState.IDLE_RESUME_MS)
            motion.resumeSync()
        }
    }

    // Auto-scroll active line toward upper-third of viewport
    LaunchedEffect(activeIndex, motion.isBrowsing, isSynced) {
        if (!isSynced || motion.isBrowsing || activeIndex < 0) return@LaunchedEffect
        val viewportHeight = listState.layoutInfo.viewportSize.height
        val upperThirdOffset = if (viewportHeight > 0) -(viewportHeight / 4) else 0
        listState.animateScrollToItem(
            index = activeIndex.coerceAtLeast(0),
            scrollOffset = upperThirdOffset,
        )
    }

    return motion
}

@Composable
fun ResumeSyncPill(
    visible: Boolean,
    accentColor: Color,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier,
    ) {
        Surface(
            shape = CircleShape,
            color = accentColor.copy(alpha = 0.92f),
            contentColor = Color.Black,
            shadowElevation = 6.dp,
            modifier = Modifier.clickable {
                scope.launch { onResume() }
            },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = "Resume sync",
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "Resume sync",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
