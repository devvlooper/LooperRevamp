package com.looper.music.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.looper.music.core.navigation.CollectionType
import com.looper.music.ui.MainViewModel
import com.looper.music.ui.components.SongRow
import com.looper.music.ui.components.formatDuration
import java.io.File

@Composable
fun CollectionDetailScreen(
    type: CollectionType,
    idOrName: String,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenSongInfo: (com.looper.music.data.db.SongEntity) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val allSongs by viewModel.songs.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()

    val collectionSongs = remember(type, idOrName, allSongs, playlists) {
        when (type) {
            CollectionType.ALBUM -> allSongs.filter { it.album.equals(idOrName, ignoreCase = true) }
                .sortedBy { it.trackNumber ?: Int.MAX_VALUE }
            CollectionType.ARTIST -> allSongs.filter { it.artist.equals(idOrName, ignoreCase = true) }
            CollectionType.GENRE -> allSongs.filter {
                (it.genre?.takeIf { g -> g.isNotBlank() } ?: "Other").equals(idOrName, ignoreCase = true)
            }
            CollectionType.FOLDER -> allSongs.filter { File(it.path).parent == idOrName }
            CollectionType.PLAYLIST -> {
                val plId = idOrName.toLongOrNull()
                val pl = playlists.firstOrNull { it.id == plId }
                val byId = allSongs.associateBy { it.path }
                pl?.songIds?.mapNotNull { byId[it] } ?: emptyList()
            }
        }
    }

    val title = remember(type, idOrName, playlists) {
        when (type) {
            CollectionType.PLAYLIST -> playlists.firstOrNull { it.id == idOrName.toLongOrNull() }?.name ?: "Playlist"
            CollectionType.FOLDER -> File(idOrName).name.ifBlank { idOrName }
            else -> idOrName
        }
    }

    val totalDurationMs = remember(collectionSongs) {
        collectionSongs.sumOf { it.durationMs ?: 0L }
    }
    val subtitle = "${type.name.lowercase().replaceFirstChar { it.uppercase() }} • ${collectionSongs.size} songs • ${formatDuration(totalDurationMs)}"
    val heroArt = collectionSongs.firstOrNull { !it.artPath.isNullOrBlank() }?.artPath

    var isFollowing by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val showPinnedBar by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 280 }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 140.dp),
        ) {
            item(key = "hero") {
                CollectionHero(
                    type = type,
                    title = title,
                    subtitle = subtitle,
                    artPath = heroArt,
                    isFollowing = isFollowing,
                    onPlay = {
                        if (collectionSongs.isNotEmpty()) {
                            viewModel.playSong(collectionSongs.first(), collectionSongs)
                        }
                    },
                    onShuffle = {
                        val shuffled = collectionSongs.shuffled()
                        if (shuffled.isNotEmpty()) {
                            viewModel.playSong(shuffled.first(), shuffled)
                        }
                    },
                    onSort = {},
                    onMore = {},
                    onFollowToggle = if (type == CollectionType.ARTIST) {
                        { isFollowing = !isFollowing }
                    } else null,
                )
            }

            if (type == CollectionType.ARTIST) {
                val groups = groupSongsByAlbum(collectionSongs)
                groups.forEach { (albumName, albumSongs) ->
                    item(key = "group_$albumName") {
                        AlbumGroupHeader(
                            albumName = albumName,
                            year = albumSongs.firstOrNull()?.year,
                            songCount = albumSongs.size,
                            artPath = albumSongs.firstOrNull { !it.artPath.isNullOrBlank() }?.artPath,
                            onPlayAlbum = {
                                if (albumSongs.isNotEmpty()) {
                                    viewModel.playSong(albumSongs.first(), albumSongs)
                                }
                            },
                        )
                    }
                    itemsIndexed(albumSongs, key = { idx, s -> "${albumName}_${s.id}_$idx" }) { idx, song ->
                        SongRow(
                            song = song,
                            isCurrent = playbackState.currentSong?.id == song.id,
                            isPlaying = playbackState.isPlaying && playbackState.currentSong?.id == song.id,
                            collectionIndex = idx + 1,
                            showAlbum = false,
                            onClick = { viewModel.playSong(song, albumSongs) },
                            onFavoriteClick = { viewModel.toggleFavorite(song) },
                            onMoreClick = { onOpenSongInfo(song) },
                        )
                    }
                }
            } else {
                itemsIndexed(collectionSongs, key = { idx, s -> "${s.id}_$idx" }) { idx, song ->
                    SongRow(
                        song = song,
                        isCurrent = playbackState.currentSong?.id == song.id,
                        isPlaying = playbackState.isPlaying && playbackState.currentSong?.id == song.id,
                        collectionIndex = if (type == CollectionType.ALBUM) idx + 1 else null,
                        showAlbum = type != CollectionType.ALBUM,
                        onClick = { viewModel.playSong(song, collectionSongs) },
                        onFavoriteClick = { viewModel.toggleFavorite(song) },
                        onMoreClick = { onOpenSongInfo(song) },
                    )
                }
            }
        }

        CollectionPinnedBar(
            visible = showPinnedBar,
            title = title,
            artPath = heroArt,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}
