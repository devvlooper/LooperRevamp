package com.looper.music.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.PlayEventEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.data.scanner.ScanProgress
import com.looper.music.ui.components.ArtworkBox
import com.looper.music.ui.components.SongRow

@Composable
fun HomeScreen(
    songs: List<SongEntity>,
    recentSongs: List<SongEntity>,
    albums: List<AlbumEntity>,
    artists: List<ArtistEntity>,
    playEvents: List<PlayEventEntity>,
    currentSongId: Long?,
    scanProgress: ScanProgress,
    onScanLibrary: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlaySong: (SongEntity, List<SongEntity>) -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s20),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Looper Music",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White)
                }
                IconButton(onClick = onScanLibrary) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Scan", tint = Color.White)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
                }
            }
        }

        if (songs.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.s16),
                    shape = RoundedCornerShape(AppRadius.card),
                    color = AppColors.Grey14,
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.s20),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s10),
                    ) {
                        Text(
                            text = if (scanProgress.isScanning) "Scanning audio library…" else "Build your local library",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                        )
                        Text(
                            text = "Tap Scan Library to index your FLAC, MP3, M4A, and Opus tracks with embedded artwork and synced lyrics.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = onScanLibrary, enabled = !scanProgress.isScanning) {
                            Text(if (scanProgress.isScanning) "Scanning (${scanProgress.scannedCount}/${scanProgress.totalCount})" else "Scan Library")
                        }
                    }
                }
            }
        }

        if (songs.isNotEmpty()) {
            item {
                SectionHeader(title = "Quick Picks")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = AppSpacing.s16),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
                ) {
                    items(songs.take(12), key = { it.id }) { song ->
                        Column(
                            modifier = Modifier
                                .width(136.dp)
                                .clickable { onPlaySong(song, songs) },
                        ) {
                            ArtworkBox(
                                artPath = song.artPath,
                                contentDescription = song.title,
                                size = 136.dp,
                                cornerRadius = AppRadius.card,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = song.artist ?: "Unknown Artist",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (recentSongs.isNotEmpty()) {
            item { SectionHeader(title = "Recently Played") }
            items(recentSongs.take(5), key = { "recent_${it.id}" }) { song ->
                SongRow(
                    song = song,
                    isCurrent = song.id == currentSongId,
                    onClick = { onPlaySong(song, recentSongs) },
                    onFavoriteClick = { onToggleFavorite(song) },
                )
            }
        }

        if (albums.isNotEmpty()) {
            item {
                SectionHeader(title = "Albums")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = AppSpacing.s16),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
                ) {
                    items(albums.take(15), key = { it.id }) { album ->
                        Column(
                            modifier = Modifier
                                .width(120.dp)
                                .clickable {
                                    val albumSongs = songs.filter { it.album == album.name }
                                    albumSongs.firstOrNull()?.let { onPlaySong(it, albumSongs) }
                                },
                        ) {
                            ArtworkBox(
                                artPath = album.artPath,
                                contentDescription = album.name,
                                size = 120.dp,
                                cornerRadius = AppRadius.lg,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = album.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = album.artist ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (artists.isNotEmpty()) {
            item {
                SectionHeader(title = "Artists")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = AppSpacing.s16),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
                ) {
                    items(artists.take(15), key = { it.id }) { artist ->
                        Column(
                            modifier = Modifier
                                .width(104.dp)
                                .clickable {
                                    val artistSongs = songs.filter { it.artist == artist.name }
                                    artistSongs.firstOrNull()?.let { onPlaySong(it, artistSongs) }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ArtworkBox(
                                artPath = artist.artPath,
                                contentDescription = artist.name,
                                size = 96.dp,
                                cornerRadius = AppRadius.pill,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        item {
            val totalMinutes = playEvents.sumOf { it.listenedMs } / 60_000L
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s16),
                shape = RoundedCornerShape(AppRadius.card),
                color = AppColors.Grey14,
            ) {
                Row(
                    modifier = Modifier.padding(AppSpacing.s16),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Looper Analyze", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            "$totalMinutes min listened • ${playEvents.size} plays • ${songs.size} tracks",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = Color.White,
        modifier = Modifier.padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s6),
    )
}
