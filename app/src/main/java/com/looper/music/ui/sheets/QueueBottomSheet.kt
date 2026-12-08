package com.looper.music.ui.sheets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.ArtworkBox
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun AnimatedDiceButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var spinCount by remember { mutableIntStateOf(0) }
    val rotation by animateFloatAsState(
        targetValue = spinCount * 360f,
        animationSpec = tween(durationMillis = 380),
        label = "diceSpin",
    )

    IconButton(
        onClick = {
            spinCount += 1
            onClick()
        },
        modifier = modifier,
    ) {
        Icon(
            imageVector = Icons.Rounded.Casino,
            contentDescription = "Shuffle / Refresh",
            tint = Color.White,
            modifier = Modifier.graphicsLayer { rotationZ = rotation },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    currentSong: SongEntity?,
    isPlaying: Boolean,
    upcomingQueue: List<SongEntity>,
    relatedSongs: List<SongEntity>,
    onTogglePlayPause: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onShuffleQueue: () -> Unit,
    onRefreshRelated: () -> Unit,
    onAddRelatedToQueue: (SongEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Next Up, 1 = Related

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.78f)
                .padding(horizontal = AppSpacing.s16),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s12),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        0 to "Next Up (${upcomingQueue.size})",
                        1 to "Related",
                    ).forEach { (idx, label) ->
                        val selected = selectedTab == idx
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) accent else Color.Transparent)
                                .clickable { selectedTab = idx }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.Black else AppColors.textSub,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                AnimatedDiceButton(
                    onClick = {
                        if (selectedTab == 0) onShuffleQueue() else onRefreshRelated()
                    },
                )
            }

            if (currentSong != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadius.r16),
                    color = AppColors.glassTile,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.s10),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s10),
                    ) {
                        ArtworkBox(
                            artPath = currentSong.artPath,
                            contentDescription = currentSong.title,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(AppRadius.r10)),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                currentSong.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                currentSong.artist ?: "Unknown Artist",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onTogglePlayPause) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s6),
                ) {
                    itemsIndexed(upcomingQueue, key = { idx, s -> "${s.id}_$idx" }) { idx, song ->
                        var offsetX by remember(song.id, idx) { mutableFloatStateOf(0f) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset { IntOffset(offsetX.roundToInt(), 0) }
                                .clip(RoundedCornerShape(AppRadius.r12))
                                .background(AppColors.glassTile)
                                .pointerInput(song.id, idx) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            if (abs(offsetX) > 160f) {
                                                onRemoveQueueItem(idx)
                                            }
                                            offsetX = 0f
                                        },
                                        onDragCancel = { offsetX = 0f },
                                        onHorizontalDrag = { _, dragAmount ->
                                            offsetX += dragAmount
                                        },
                                    )
                                }
                                .clickable { onPlayQueueItem(idx) }
                                .padding(horizontal = AppSpacing.s10, vertical = AppSpacing.s8),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s10),
                        ) {
                            ArtworkBox(
                                artPath = song.artPath,
                                contentDescription = song.title,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(AppRadius.r8)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    song.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    song.artist ?: "Unknown Artist",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = "Reorder",
                                tint = AppColors.textMuted,
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s6),
                ) {
                    itemsIndexed(relatedSongs, key = { idx, s -> "rel_${s.id}_$idx" }) { _, song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadius.r12))
                                .background(AppColors.glassTile)
                                .padding(horizontal = AppSpacing.s10, vertical = AppSpacing.s8),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s10),
                        ) {
                            ArtworkBox(
                                artPath = song.artPath,
                                contentDescription = song.title,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(AppRadius.r8)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    song.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    song.artist ?: "Unknown Artist",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onAddRelatedToQueue(song) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = "Add to queue",
                                    tint = accent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
