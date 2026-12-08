package com.looper.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.looper.music.core.defaults.RepeatMode

private val EXTRAS_OFFSETS = listOf(50, 99, 148, 197, 246, 295)

/**
 * Group A Extras Menu: dims backdrop 80% black + staggers 6 circular action buttons
 * at offsets `[50, 99, 148, 197, 246, 295] * s`: Repeat, Shuffle, Lyrics (tap=inline,
 * long-press=screen), Player Style, Gesture Tips, Song Menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExtrasMenuOverlay(
    visible: Boolean,
    scale: Float,
    anchorX: Dp,
    anchorBottom: Dp,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    accentColor: Color,
    onDismiss: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onTapLyrics: () -> Unit,
    onLongPressLyrics: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onOpenGestureTips: () -> Unit,
    onOpenSongMenu: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.80f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            val circleSize = (34f * scale).dp
            val items = listOf(
                Triple(
                    if (repeatMode == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    repeatMode != RepeatMode.Off,
                    onCycleRepeat,
                ),
                Triple(Icons.Rounded.Shuffle, shuffleEnabled, onToggleShuffle),
                Triple(Icons.Rounded.Lyrics, false, onTapLyrics),
                Triple(Icons.Rounded.Palette, false, onOpenStylePicker),
                Triple(Icons.Rounded.HelpOutline, false, onOpenGestureTips),
                Triple(Icons.Rounded.MoreHoriz, false, onOpenSongMenu),
            )

            items.forEachIndexed { index, (icon, active, action) ->
                val yOffset = (EXTRAS_OFFSETS[index] * scale).dp
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = anchorX - circleSize / 2f, y = -(anchorBottom + yOffset))
                        .size(circleSize)
                        .clip(CircleShape)
                        .background(if (active) accentColor else Color(0xFF262626))
                        .combinedClickable(
                            onClick = {
                                action()
                                onDismiss()
                            },
                            onLongClick = if (index == 2) {
                                {
                                    onLongPressLyrics()
                                    onDismiss()
                                }
                            } else null,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) Color.Black else Color.White,
                        modifier = Modifier.size((18f * scale).dp),
                    )
                }
            }
        }
    }
}
