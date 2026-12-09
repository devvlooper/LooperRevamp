package com.looper.music.ui.screens.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.motion.AppRoutes
import com.looper.music.core.motion.subtlePressScale
import com.looper.music.core.navigation.CollectionType
import com.looper.music.core.theme.AppMotion
import com.looper.music.core.theme.AppRadius
import com.looper.music.ui.MainViewModel
import com.looper.music.ui.components.AppRefreshIndicator
import com.looper.music.ui.components.ArtworkBox
import com.looper.music.ui.components.LargeTabHeader
import com.looper.music.ui.components.TabHeaderFade
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private enum class LibrarySubView {
    Hub,
    Favorites,
    RecentlyPlayed,
    Playlists,
    Artists,
    Albums,
    Folders,
    Genres,
}

@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenCollection: (CollectionType, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsState()
    val songs by viewModel.songs.collectAsState()
    val favoriteSongs by viewModel.favoriteSongs.collectAsState()
    val recentSongs by viewModel.recentSongs.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()

    var subView by remember { mutableStateOf(LibrarySubView.Hub) }
    var isRefreshing by remember { mutableStateOf(false) }
    var showCustomizeSheet by remember { mutableStateOf(false) }
    var pinnedIds by remember { mutableStateOf(listOf("favorites")) }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val showFade by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 }
    }

    val songsById = remember(songs) { songs.associateBy { it.id } }
    val genres = remember(songs) {
        songs.groupBy { it.genre?.takeIf { g -> g.isNotBlank() } ?: "Other" }
            .entries
            .sortedByDescending { it.value.size }
            .map { it.key to it.value }
    }
    val foldersCount = remember(songs) {
        songs.mapNotNull { File(it.path).parent }.distinct().size
    }
    val reducedMotion = AppMotion.isReducedMotion()

    BackHandler(enabled = subView != LibrarySubView.Hub) {
        subView = LibrarySubView.Hub
    }

    AnimatedContent(
        targetState = subView,
        transitionSpec = {
            AppRoutes.drillContentTransform(
                isPop = targetState == LibrarySubView.Hub,
                reducedMotion = reducedMotion,
            )
        },
        label = "librarySubViewTransition",
    ) { currentSubView ->
        when (currentSubView) {
            LibrarySubView.Favorites -> {
                SmartSongsView(
                    title = "Favorites",
                    songs = favoriteSongs,
                    currentSongId = playbackState.currentSong?.id,
                    isPlaying = playbackState.isPlaying,
                    onSongClick = { viewModel.playSong(it, favoriteSongs) },
                    onFavoriteClick = { viewModel.toggleFavorite(it) },
                    onBack = { subView = LibrarySubView.Hub },
                    modifier = modifier,
                )
            }
            LibrarySubView.RecentlyPlayed -> {
                SmartSongsView(
                    title = "Recently Played",
                    songs = recentSongs,
                    currentSongId = playbackState.currentSong?.id,
                    isPlaying = playbackState.isPlaying,
                    onSongClick = { viewModel.playSong(it, recentSongs) },
                    onFavoriteClick = { viewModel.toggleFavorite(it) },
                    onBack = { subView = LibrarySubView.Hub },
                    modifier = modifier,
                )
            }
            LibrarySubView.Playlists -> {
                PlaylistsScreen(
                    playlists = playlists,
                    songsById = songsById,
                    onPlaylistClick = { pl -> onOpenCollection(CollectionType.PLAYLIST, pl.id.toString()) },
                    onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                    onBack = { subView = LibrarySubView.Hub },
                    modifier = modifier,
                )
            }
            LibrarySubView.Artists -> {
                ArtistsGrid(
                    artists = artists,
                    onArtistClick = { a -> onOpenCollection(CollectionType.ARTIST, a.name) },
                    onBack = { subView = LibrarySubView.Hub },
                    modifier = modifier,
                )
            }
            LibrarySubView.Albums -> {
                AlbumsGrid(
                    albums = albums,
                    onAlbumClick = { al -> onOpenCollection(CollectionType.ALBUM, al.name) },
                    onBack = { subView = LibrarySubView.Hub },
                    modifier = modifier,
                )
            }
            LibrarySubView.Folders -> {
                FoldersList(
                    songs = songs,
                    onFolderClick = { path -> onOpenCollection(CollectionType.FOLDER, path) },
                    onBack = { subView = LibrarySubView.Hub },
                    modifier = modifier,
                )
            }
            LibrarySubView.Genres -> {
                GenresGrid(
                    genres = genres,
                    onGenreClick = { g -> onOpenCollection(CollectionType.GENRE, g) },
                    onBack = { subView = LibrarySubView.Hub },
                    modifier = modifier,
                )
            }
            LibrarySubView.Hub -> {
                AppRefreshIndicator(
        isRefreshing = isRefreshing,
        onRefresh = {
            scope.launch {
                isRefreshing = true
                viewModel.refreshLibrary()
                delay(350L)
                isRefreshing = false
            }
        },
        modifier = modifier,
    ) {
        val tabBg = if (settings.enableDynamicTheming || settings.keepBackgroundGradient) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.surface
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(tabBg),
        ) {
            LargeTabHeader(
                eyebrow = "Your",
                title = "Library",
                navbarStyle = settings.navbarStyle,
                profilePhotoPath = null,
                onSearchClick = onOpenSearch,
                onProfileClick = onOpenSettings,
            )

            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (pinnedIds.isNotEmpty()) {
                        item(key = "pins") {
                            LibraryPinsPanel(
                                pinnedIds = pinnedIds,
                                playlists = playlists,
                                favoritesCount = favoriteSongs.size,
                                downloadsCount = 0,
                                onPinClick = { pin ->
                                    when {
                                        pin == "favorites" -> subView = LibrarySubView.Favorites
                                        pin.startsWith("playlist:") -> {
                                            onOpenCollection(CollectionType.PLAYLIST, pin.removePrefix("playlist:"))
                                        }
                                    }
                                },
                                onOpenCustomize = { showCustomizeSheet = true },
                            )
                        }
                    }

                    if (recentSongs.isNotEmpty()) {
                        item(key = "recent_strip") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Recently Played",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                    )
                                    Text(
                                        text = "View All",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable { subView = LibrarySubView.RecentlyPlayed },
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(recentSongs.take(12), key = { it.id }) { song ->
                                        Row(
                                            modifier = Modifier
                                                .width(164.dp)
                                                .height(50.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .clickable { viewModel.playSong(song, recentSongs) }
                                                .padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ArtworkBox(
                                                artPath = song.artPath,
                                                contentDescription = song.title,
                                                size = 34.dp,
                                                cornerRadius = 6.dp,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = song.title,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = song.artist ?: "Unknown",
                                                    fontSize = 11.sp,
                                                    color = Color.White.copy(alpha = 0.55f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Category Grid Group 1: Favorites, Playlists, Artists, Albums
                    item(key = "cat_grid_1") {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LibraryCategoryTile(
                                    title = "Favorites",
                                    count = favoriteSongs.size,
                                    artPaths = favoriteSongs.mapNotNull { it.artPath }.take(4),
                                    onClick = { subView = LibrarySubView.Favorites },
                                    modifier = Modifier.weight(1f),
                                )
                                LibraryCategoryTile(
                                    title = "Playlists",
                                    count = playlists.size,
                                    artPaths = songs.mapNotNull { it.artPath }.take(4),
                                    onClick = { subView = LibrarySubView.Playlists },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LibraryCategoryTile(
                                    title = "Artists",
                                    count = artists.size,
                                    artPaths = artists.mapNotNull { it.artPath }.take(4),
                                    onClick = { subView = LibrarySubView.Artists },
                                    modifier = Modifier.weight(1f),
                                )
                                LibraryCategoryTile(
                                    title = "Albums",
                                    count = albums.size,
                                    artPaths = albums.mapNotNull { it.artPath }.take(4),
                                    onClick = { subView = LibrarySubView.Albums },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // Category Grid Group 2: Folders, Genres
                    item(key = "cat_grid_2") {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LibraryCategoryTile(
                                title = "Folders",
                                count = foldersCount,
                                artPaths = emptyList(),
                                onClick = { subView = LibrarySubView.Folders },
                                modifier = Modifier.weight(1f),
                            )
                            LibraryCategoryTile(
                                title = "Genres",
                                count = genres.size,
                                artPaths = emptyList(),
                                onClick = { subView = LibrarySubView.Genres },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Bottom Customize Library row
                    item(key = "customize_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clip(RoundedCornerShape(AppRadius.tile))
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(AppRadius.tile))
                                .clickable { showCustomizeSheet = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Customize Library",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }

                TabHeaderFade(
                    visible = showFade,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
            }
        }
    }

    if (showCustomizeSheet) {
        CustomizeLibrarySheet(
            pinnedIds = pinnedIds,
            playlists = playlists,
            onTogglePin = { id ->
                pinnedIds = if (id in pinnedIds) pinnedIds - id else pinnedIds + id
            },
            onDismiss = { showCustomizeSheet = false },
        )
    }
}

@Composable
private fun LibraryCategoryTile(
    title: String,
    count: Int,
    artPaths: List<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(87.dp)
            .subtlePressScale(pressedScale = 0.96f)
            .clip(RoundedCornerShape(AppRadius.tile))
            .background(Color.White.copy(alpha = 0.11f))
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Text(
            text = count.toString(),
            fontSize = 76.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.16f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 6.dp, y = 18.dp),
        )
        Column(
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            if (artPaths.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Box(modifier = Modifier.height(44.dp)) {
                    artPaths.take(4).forEachIndexed { idx, path ->
                        ArtworkBox(
                            artPath = path,
                            contentDescription = null,
                            size = 44.dp,
                            cornerRadius = 8.dp,
                            modifier = Modifier.offset(x = (idx * 28).dp),
                        )
                    }
                }
            }
        }
    }
}
