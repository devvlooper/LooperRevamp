package com.looper.music.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.looper.music.core.defaults.SongSortOption
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.SongRow

@Composable
fun SongsScreen(
    songs: List<SongEntity>,
    currentSongId: Long?,
    sortOption: SongSortOption,
    sortAscending: Boolean,
    showAlbum: Boolean,
    onChangeSort: (SongSortOption, Boolean) -> Unit,
    onShuffleAll: () -> Unit,
    onPlaySong: (SongEntity) -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Songs (${songs.size})",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onShuffleAll) {
                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle all", tint = MaterialTheme.colorScheme.primary)
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = AppSpacing.s16),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s8),
        ) {
            items(SongSortOption.entries) { option ->
                FilterChip(
                    selected = option == sortOption,
                    onClick = {
                        val nextAsc = if (option == sortOption) !sortAscending else true
                        onChangeSort(option, nextAsc)
                    },
                    label = { Text(option.label) },
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = AppSpacing.s8, bottom = 148.dp),
        ) {
            items(songs, key = { it.id }) { song ->
                SongRow(
                    song = song,
                    isCurrent = song.id == currentSongId,
                    showAlbum = showAlbum,
                    onClick = { onPlaySong(song) },
                    onFavoriteClick = { onToggleFavorite(song) },
                )
            }
        }
    }
}
