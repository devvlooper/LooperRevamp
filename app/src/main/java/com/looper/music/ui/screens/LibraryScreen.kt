package com.looper.music.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.SongRow

@Composable
fun LibraryScreen(
    songs: List<SongEntity>,
    favorites: List<SongEntity>,
    albums: List<AlbumEntity>,
    artists: List<ArtistEntity>,
    playlists: List<PlaylistEntity>,
    currentSongId: Long?,
    onPlaySong: (SongEntity, List<SongEntity>) -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCreatePlaylist(newPlaylistName)
                        newPlaylistName = ""
                        showCreateDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 148.dp, top = AppSpacing.s12),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s12),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s16),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create playlist", tint = Color.White)
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s16),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s10),
            ) {
                StatPill(
                    icon = Icons.Rounded.Favorite,
                    label = "Favorites",
                    count = favorites.size,
                    modifier = Modifier.weight(1f),
                    onClick = { favorites.firstOrNull()?.let { onPlaySong(it, favorites) } },
                )
                StatPill(
                    icon = Icons.Rounded.Album,
                    label = "Albums",
                    count = albums.size,
                    modifier = Modifier.weight(1f),
                    onClick = {},
                )
                StatPill(
                    icon = Icons.Rounded.Person,
                    label = "Artists",
                    count = artists.size,
                    modifier = Modifier.weight(1f),
                    onClick = {},
                )
            }
        }

        if (playlists.isNotEmpty()) {
            item {
                Text(
                    text = "Playlists",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s4),
                )
            }
            items(playlists, key = { it.id }) { playlist ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.s16)
                        .clickable {
                            val playlistSongs = songs.filter { it.path in playlist.songPaths }
                            playlistSongs.firstOrNull()?.let { onPlaySong(it, playlistSongs) }
                        },
                    shape = RoundedCornerShape(AppRadius.tile),
                    color = AppColors.Grey14,
                ) {
                    Row(
                        modifier = Modifier.padding(AppSpacing.s14),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = AppSpacing.s12),
                        ) {
                            Text(playlist.name, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(
                                "${playlist.songPaths.size} songs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = AppColors.Grey80)
                        }
                    }
                }
            }
        }

        if (favorites.isNotEmpty()) {
            item {
                Text(
                    text = "Favorite Songs",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s4),
                )
            }
            items(favorites, key = { "fav_${it.id}" }) { song ->
                SongRow(
                    song = song,
                    isCurrent = song.id == currentSongId,
                    onClick = { onPlaySong(song, favorites) },
                    onFavoriteClick = { onToggleFavorite(song) },
                )
            }
        }
    }
}

@Composable
private fun StatPill(
    icon: ImageVector,
    label: String,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(AppRadius.card),
        color = AppColors.Grey14,
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.s12),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(count.toString(), style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
