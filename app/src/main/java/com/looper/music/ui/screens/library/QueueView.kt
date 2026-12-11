package com.looper.music.ui.screens.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.OptimizedImage

/**
 * 1:1 port of `QueueView` (`lib/features/library/presentation/screens/queue_view.dart`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueView(
    queue: List<SongEntity>,
    currentSongPath: String?,
    onPlayAtIndex: (Int) -> Unit,
    onRemoveAtIndex: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val assets = LocalContext.current.assets
    val accent = MaterialTheme.colorScheme.primary
    val q = CategorySearch.query()
    val searching = q.isNotEmpty()

    val displayedQueue = remember(queue, currentSongPath, q) {
        val currentIdx = queue.indexOfFirst { it.path == currentSongPath }
        val rotated = if (currentIdx != -1) {
            queue.subList(currentIdx, queue.size) + queue.subList(0, currentIdx)
        } else {
            queue
        }
        if (q.isEmpty()) {
            rotated
        } else {
            rotated.filter { CategorySearch.matches(q, it.title, it.artist, it.album) }
        }
    }

    val content: @Composable () -> Unit = {
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s24, vertical = AppSpacing.s12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                if (queue.isNotEmpty()) {
                    TextButton(onClick = onClearQueue) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = Color.Red,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(AppSpacing.s6))
                        Text(
                            text = stringResource(R.string.clearQueue),
                            color = Color.Red,
                        )
                    }
                }
            }

            if (displayedQueue.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(if (searching) R.string.noSongsFound else R.string.queueIsEmpty),
                        style = AppFonts.familyStyle(
                            assets = assets,
                            familyName = AppFonts.JOST,
                            color = Color.Gray,
                            fontSize = 16.sp,
                        ),
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = AppSpacing.s24,
                        end = AppSpacing.s24,
                        top = AppSpacing.s16,
                        bottom = 200.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s8),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    itemsIndexed(
                        items = displayedQueue,
                        key = { index, song -> "queue_view_${song.path}_$index" },
                    ) { _, song ->
                        val isCurrent = currentSongPath == song.path
                        val originalIndex = queue.indexOfFirst { it.path == song.path }
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.EndToStart && originalIndex >= 0) {
                                    onRemoveAtIndex(originalIndex)
                                    true
                                } else {
                                    false
                                }
                            },
                        )

                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = false,
                            backgroundContent = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(AppRadius.lg))
                                        .background(Color.Red.copy(alpha = 0.1f))
                                        .padding(end = AppSpacing.s24),
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = Color.Red,
                                    )
                                }
                            },
                        ) {
                            val bg by animateColorAsState(
                                targetValue = if (isCurrent) {
                                    accent.copy(alpha = 0.5f)
                                } else {
                                    Color.White.copy(alpha = 0.02f)
                                },
                                animationSpec = tween(AppDurations.Medium2, easing = AppCurves.standard),
                                label = "queueTileBg",
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(AppRadius.lg))
                                    .background(bg)
                                    .clickable {
                                        if (originalIndex >= 0) onPlayAtIndex(originalIndex)
                                    }
                                    .padding(horizontal = AppSpacing.s12, vertical = AppSpacing.s8),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(AppRadius.md)),
                                ) {
                                    OptimizedImage(
                                        imagePath = song.artPath,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Spacer(Modifier.width(AppSpacing.s12))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = AppFonts.familyStyle(
                                            assets = assets,
                                            familyName = AppFonts.JOST,
                                            color = if (isCurrent) accent else Color.White,
                                            fontSize = 15.sp,
                                        ),
                                    )
                                    Text(
                                        text = song.artist ?: stringResource(R.string.unknownArtist),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = AppFonts.familyStyle(
                                            assets = assets,
                                            familyName = AppFonts.JOST,
                                            fontSize = 12.sp,
                                            color = Color.White.copy(alpha = 0.6f),
                                        ),
                                    )
                                }
                                if (!searching) {
                                    if (isCurrent) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = null,
                                            tint = Color.Yellow,
                                            modifier = Modifier
                                                .padding(end = AppSpacing.s20)
                                                .size(20.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.DragHandle,
                                            contentDescription = null,
                                            tint = Color.Gray,
                                            modifier = Modifier
                                                .padding(end = AppSpacing.s20)
                                                .size(24.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (onBack != null) {
        val totalMin = (queue.sumOf { it.durationMs ?: 0L } / 60000L).toInt()
        val stats = if (totalMin > 0) {
            "${queue.size} ${stringResource(R.string.songs)} · $totalMin Min"
        } else {
            "${queue.size} ${stringResource(R.string.songs)}"
        }
        CategoryDetailWrapper(
            title = "Queue",
            stats = stats,
            onBack = onBack,
        ) {
            content()
        }
    } else {
        content()
    }
}
