package com.looper.music.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ImageNotSupported
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.looper.music.R
import com.looper.music.core.navigation.CollectionType
import com.looper.music.core.theme.AppColors
import com.looper.music.data.db.SongEntity
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.MainViewModel
import com.looper.music.ui.components.CollectionScrollToEnd
import com.looper.music.ui.components.SongRow
import com.looper.music.ui.components.formatDuration
import com.looper.music.ui.sheets.AppMenuActionRow
import com.looper.music.ui.sheets.AppMenuSheet
import com.looper.music.ui.sheets.SortMenuSheet
import com.looper.music.ui.sheets.SortOption
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun CollectionDetailScreen(
    type: CollectionType,
    idOrName: String,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenSongInfo: (SongEntity) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    CollectionDetailView(
        type = type,
        idOrName = idOrName,
        viewModel = viewModel,
        onBack = onBack,
        onOpenSongInfo = onOpenSongInfo,
        modifier = modifier,
    )
}

/**
 * 1:1 port of `CollectionDetailView` (`lib/ui/widgets/collection_detail/collection_detail_view.dart`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionDetailView(
    type: CollectionType,
    idOrName: String,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenSongInfo: (SongEntity) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()
    val allSongs by viewModel.songs.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()

    val playlist = remember(type, idOrName, playlists) {
        if (type == CollectionType.PLAYLIST) {
            playlists.firstOrNull { it.id == idOrName.toLongOrNull() }
        } else {
            null
        }
    }

    var sortKey by remember(type) {
        mutableStateOf(
            when (type) {
                CollectionType.PLAYLIST -> "defaultOrder"
                CollectionType.ALBUM -> "trackNumber"
                else -> "title"
            },
        )
    }
    var sortAsc by remember { mutableStateOf(true) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }

    val baseSongs = remember(type, idOrName, allSongs, playlist) {
        when (type) {
            CollectionType.ALBUM -> allSongs.filter { it.album.equals(idOrName, ignoreCase = true) }
            CollectionType.ARTIST -> allSongs.filter { it.artist.equals(idOrName, ignoreCase = true) }
            CollectionType.GENRE -> allSongs.filter {
                (it.genre?.takeIf { g -> g.isNotBlank() } ?: "Other").equals(idOrName, ignoreCase = true)
            }
            CollectionType.FOLDER -> allSongs.filter { File(it.path).parent == idOrName }
            CollectionType.PLAYLIST -> {
                val byPath = allSongs.associateBy { it.path }
                playlist?.songPaths?.mapNotNull { byPath[it] } ?: emptyList()
            }
        }
    }

    val collectionSongs = remember(baseSongs, sortKey, sortAsc) {
        val sorted = when (sortKey) {
            "defaultOrder" -> baseSongs
            "trackNumber" -> baseSongs.sortedBy { it.trackNumber ?: Int.MAX_VALUE }
            "artist" -> baseSongs.sortedBy { (it.artist ?: "").lowercase() }
            "dateAdded" -> baseSongs.sortedBy { it.dateAdded }
            "duration" -> baseSongs.sortedBy { it.durationMs ?: 0L }
            "year" -> baseSongs.sortedBy { it.year ?: 0 }
            "playCount" -> baseSongs.sortedBy { it.playCount }
            else -> baseSongs.sortedBy { it.title.lowercase() }
        }
        if (sortKey == "defaultOrder" || sortAsc) sorted else sorted.reversed()
    }

    val title = remember(type, idOrName, playlist) {
        when (type) {
            CollectionType.PLAYLIST -> playlist?.name ?: "Playlist"
            CollectionType.FOLDER -> File(idOrName).name.ifBlank { idOrName }
            else -> idOrName
        }
    }

    val totalDurationMs = remember(collectionSongs) {
        collectionSongs.sumOf { it.durationMs ?: 0L }
    }
    val subtitle = "${type.name.lowercase().replaceFirstChar { it.uppercase() }} • ${collectionSongs.size} songs • ${formatDuration(totalDurationMs)}"
    val heroArt = playlist?.coverPath ?: collectionSongs.firstOrNull { !it.artPath.isNullOrBlank() }?.artPath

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
                    onSort = {
                        TouchHaptics.light(view)
                        showSortSheet = true
                    },
                    onMore = {
                        TouchHaptics.light(view)
                        showMoreSheet = true
                    },
                    onFollowToggle = if (type == CollectionType.ARTIST) {
                        { isFollowing = !isFollowing }
                    } else null,
                )
            }

            if (type == CollectionType.ARTIST && settings.artistGroupByAlbum) {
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

        CollectionScrollToEnd(
            listState = listState,
            itemCount = collectionSongs.size,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 150.dp),
        )
    }

    if (showSortSheet) {
        val options = buildList {
            if (type == CollectionType.PLAYLIST) add(SortOption("defaultOrder", "Default Order"))
            if (type == CollectionType.ALBUM) add(SortOption("trackNumber", "Track Number"))
            add(SortOption("title", "Title"))
            add(SortOption("artist", "Artist"))
            add(SortOption("dateAdded", "Date Added"))
            add(SortOption("duration", "Duration"))
            add(SortOption("year", "Year"))
            add(SortOption("playCount", "Play Count"))
        }
        SortMenuSheet(
            title = stringResource(R.string.sortBy),
            options = options,
            selectedOptionId = sortKey,
            ascending = sortAsc,
            onSelectOption = {
                sortKey = it
                showSortSheet = false
            },
            onToggleAscending = { sortAsc = it },
            onDismiss = { showSortSheet = false },
        )
    }

    if (showMoreSheet && type == CollectionType.PLAYLIST && playlist != null) {
        val pinKey = "playlist:${playlist.id}"
        val isPinned = pinKey in settings.libraryPins
        AppMenuSheet(
            onDismissRequest = { showMoreSheet = false },
            title = playlist.name,
        ) {
            AppMenuActionRow(
                title = "Rename",
                icon = Icons.Rounded.Edit,
                onClick = {
                    showMoreSheet = false
                    renameText = playlist.name
                    showRenameDialog = true
                },
            )
            AppMenuActionRow(
                title = stringResource(if (isPinned) R.string.unpinFromLibrary else R.string.pinToLibrary),
                icon = Icons.Rounded.PushPin,
                onClick = {
                    viewModel.toggleLibraryPin(pinKey)
                    showMoreSheet = false
                },
            )
            if (!playlist.coverPath.isNullOrBlank()) {
                AppMenuActionRow(
                    title = "Remove Cover",
                    icon = Icons.Rounded.ImageNotSupported,
                    onClick = {
                        viewModel.setPlaylistCover(playlist, null)
                        showMoreSheet = false
                    },
                )
            }
            AppMenuActionRow(
                title = "Delete Playlist",
                icon = Icons.Rounded.DeleteOutline,
                iconTint = Color(0xFFFF5252),
                onClick = {
                    viewModel.deletePlaylist(playlist.id)
                    showMoreSheet = false
                    onBack()
                },
            )
        }
    }

    if (showRenameDialog && playlist != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = AppColors.Grey14,
            title = { Text("Rename Playlist", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renamePlaylist(playlist, renameText)
                        showRenameDialog = false
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
