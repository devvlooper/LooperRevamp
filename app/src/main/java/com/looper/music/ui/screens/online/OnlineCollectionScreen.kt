package com.looper.music.ui.screens.online

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import com.looper.music.ui.sheets.AppDropdownMenu
import com.looper.music.ui.sheets.AppDropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.ui.components.ArtworkBox

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineCollectionScreen(
    title: String,
    subtitle: String,
    tracks: List<OnlineShelfItemUi>,
    suggestedTracks: List<OnlineShelfItemUi> = emptyList(),
    hasMore: Boolean = false,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onDownloadAll: () -> Unit,
    onTrackClick: (OnlineShelfItemUi) -> Unit,
    onPlayNext: (OnlineShelfItemUi) -> Unit,
    onAddToQueue: (OnlineShelfItemUi) -> Unit,
    onLoadMore: () -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (subtitle.isNotBlank()) {
                        Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onPlayAll, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play All")
                        }
                        OutlinedButton(onClick = onDownloadAll, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Download")
                        }
                    }
                }
            }

            itemsIndexed(tracks) { index, track ->
                CollectionTrackRow(
                    index = index + 1,
                    track = track,
                    onClick = { onTrackClick(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                )
            }

            if (hasMore) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(AppSpacing.md), contentAlignment = Alignment.Center) {
                        TextButton(onClick = onLoadMore) { Text("Load more") }
                    }
                }
            }

            if (suggestedTracks.isNotEmpty()) {
                item {
                    Text(
                        text = "Suggested Songs",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                    )
                }
                itemsIndexed(suggestedTracks) { index, track ->
                    CollectionTrackRow(
                        index = index + 1,
                        track = track,
                        onClick = { onTrackClick(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(AppSpacing.xl)) }
        }
    }
}

@Composable
private fun CollectionTrackRow(
    index: Int,
    track: OnlineShelfItemUi,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.md, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$index",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(28.dp),
        )
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(AppRadius.sm))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (!track.artworkUrl.isNullOrBlank()) {
                ArtworkBox(
                    artPath = track.artworkUrl,
                    contentDescription = track.title,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (track.subtitle.isNotBlank()) {
                Text(track.subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More")
            }
            AppDropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                AppDropdownMenuItem(
                    text = "Play Next",
                    icon = Icons.Rounded.PlayArrow,
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    },
                )
                AppDropdownMenuItem(
                    text = "Add to Queue",
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    },
                )
            }
        }
    }
}

/**
 * 1:1 port of `OnlineArtistByName` (`online_collection_screen.dart`).
 */
@Composable
fun OnlineArtistByName(
    artistName: String,
    tracks: List<OnlineShelfItemUi>,
    suggestedTracks: List<OnlineShelfItemUi> = emptyList(),
    hasMore: Boolean = false,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onDownloadAll: () -> Unit,
    onTrackClick: (OnlineShelfItemUi) -> Unit,
    onPlayNext: (OnlineShelfItemUi) -> Unit,
    onAddToQueue: (OnlineShelfItemUi) -> Unit,
    onLoadMore: () -> Unit = {},
) {
    OnlineCollectionScreen(
        title = artistName,
        subtitle = "Artist",
        tracks = tracks,
        suggestedTracks = suggestedTracks,
        hasMore = hasMore,
        onBack = onBack,
        onPlayAll = onPlayAll,
        onDownloadAll = onDownloadAll,
        onTrackClick = onTrackClick,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onLoadMore = onLoadMore,
    )
}
