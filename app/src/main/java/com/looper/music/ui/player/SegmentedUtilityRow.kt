package com.looper.music.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.looper.music.core.defaults.RepeatMode

/**
 * 4 equal-width glass pills: Shuffle, Repeat, Next Up, Lyrics.
 */
@Composable
fun SegmentedUtilityRow(
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    accentColor: Color,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    height: Dp = 56.dp,
    gap: Dp = 6.dp,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UtilityGlassPill(
            icon = Icons.Rounded.Shuffle,
            contentDescription = "Shuffle",
            active = shuffleEnabled,
            accentColor = accentColor,
            onClick = onToggleShuffle,
            height = height,
            modifier = Modifier.weight(1f),
        )
        UtilityGlassPill(
            icon = if (repeatMode == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            contentDescription = "Repeat",
            active = repeatMode != RepeatMode.Off,
            accentColor = accentColor,
            onClick = onCycleRepeat,
            height = height,
            modifier = Modifier.weight(1f),
        )
        UtilityGlassPill(
            icon = Icons.Rounded.QueueMusic,
            contentDescription = "Next Up",
            active = false,
            accentColor = accentColor,
            onClick = onOpenQueue,
            height = height,
            modifier = Modifier.weight(1f),
        )
        UtilityGlassPill(
            icon = Icons.Rounded.Lyrics,
            contentDescription = "Lyrics",
            active = false,
            accentColor = accentColor,
            onClick = onOpenLyrics,
            height = height,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun UtilityGlassPill(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(if (active) accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
            .border(0.8.dp, Color.White.copy(alpha = if (active) 0.22f else 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) accentColor else Color.White.copy(alpha = 0.84f),
            modifier = Modifier.size(21.dp),
        )
    }
}
