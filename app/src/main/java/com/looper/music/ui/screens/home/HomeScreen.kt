package com.looper.music.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.unit.dp
import com.looper.music.core.navigation.CollectionType
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.MainViewModel
import com.looper.music.ui.components.AppRefreshIndicator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenSongsTab: () -> Unit = {},
    onOpenAnalyze: () -> Unit = {},
    onOpenCollection: (CollectionType, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsState()
    val songs by viewModel.songs.collectAsState()
    val recentSongs by viewModel.recentSongs.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val onlineResults by viewModel.onlineSearchResults.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()

    val scope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }
    var isReorderMode by remember { mutableStateOf(false) }
    var isOnlineMode by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val scrollOffsetPx by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat()
            } else {
                1000f
            }
        }
    }

    val songsById = remember(songs) { songs.associateBy { it.id } }
    val genres = remember(songs) {
        songs.groupBy { it.genre?.takeIf { g -> g.isNotBlank() } ?: "Other" }
            .entries
            .sortedByDescending { it.value.size }
            .map { it.key to it.value }
    }

    val sectionOrder = remember(settings.homeSectionOrder) {
        settings.homeSectionOrder.ifEmpty {
            listOf(
                "quick_picks",
                "online_feed",
                "online_artists",
                "online_more",
                "playlists",
                "songs",
                "albums",
                "artists",
                "genres",
                "recent",
            )
        }
    }

    if (isReorderMode) {
        HomeReorderScreen(
            initialOrder = sectionOrder,
            songs = songs,
            onCancel = { isReorderMode = false },
            onDone = { newOrder ->
                isReorderMode = false
                viewModel.setHomeSectionOrder(newOrder)
            },
            modifier = modifier,
        )
        return
    }

    HoldBloom(
        enabled = !isReorderMode,
        onTriggered = { isReorderMode = true },
        modifier = modifier,
    ) {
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
        ) {
            val tabBg = if (settings.enableDynamicTheming || settings.keepBackgroundGradient) {
                Color.Transparent
            } else {
                androidx.compose.material3.MaterialTheme.colorScheme.surface
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tabBg),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 140.dp),
                ) {
                    item(key = "hero") {
                        HomeHero(
                            songs = songs,
                            topArtists = artists,
                            weeklyMixSongs = recentSongs.take(30),
                            onPlayTodayMix = {
                                if (songs.isNotEmpty()) {
                                    viewModel.playSong(songs.first(), songs)
                                }
                            },
                            onPlayArtistPick = { artist ->
                                val artistSongs = songs.filter {
                                    it.artist?.equals(artist.name, ignoreCase = true) == true
                                }
                                if (artistSongs.isNotEmpty()) {
                                    viewModel.playSong(artistSongs.first(), artistSongs)
                                }
                            },
                            onPlayWeeklyMix = {
                                val mix = recentSongs.ifEmpty { songs.take(30) }
                                if (mix.isNotEmpty()) {
                                    viewModel.playSong(mix.first(), mix)
                                }
                            },
                            onSurpriseMe = { song ->
                                val shuffled = songs.shuffled()
                                val queue = listOf(song) + shuffled.filter { it.id != song.id }
                                viewModel.playSong(song, queue)
                            },
                            onTileSongClick = { song -> viewModel.playSong(song, songs) },
                        )
                    }

                    items(sectionOrder, key = { it }) { sectionId ->
                        when (sectionId) {
                            "quick_picks" -> {
                                QuickPicksSection(
                                    songs = songs,
                                    showAlbum = settings.showAlbumInQuickPicks,
                                    onSongClick = { song -> viewModel.playSong(song, songs) },
                                    onPlayAll = {
                                        if (songs.isNotEmpty()) viewModel.playSong(songs.first(), songs)
                                    },
                                )
                                Spacer(Modifier.height(16.dp))
                            }
                            "online_feed", "online_artists", "online_more" -> {
                                val title = when (sectionId) {
                                    "online_artists" -> "Online Artists"
                                    "online_more" -> "Discover More"
                                    else -> "Online Picks"
                                }
                                OnlineFeedSection(
                                    title = title,
                                    tracks = onlineResults,
                                    isOnlineMode = isOnlineMode,
                                    onTrackClick = { track -> viewModel.playOnlineTrack(track) },
                                )
                                Spacer(Modifier.height(16.dp))
                            }
                            "playlists" -> if (settings.showHomePlaylists) {
                                HomePlaylistsSection(
                                    playlists = playlists,
                                    songsById = songsById,
                                    onPlaylistClick = { pl ->
                                        onOpenCollection(CollectionType.PLAYLIST, pl.id.toString())
                                    },
                                    onViewAll = {
                                        onOpenCollection(CollectionType.PLAYLIST, "")
                                    },
                                )
                                Spacer(Modifier.height(16.dp))
                            }
                            "songs" -> {
                                HomeSongsSection(
                                    songs = songs,
                                    currentSongId = playbackState.currentSong?.id,
                                    isPlaying = playbackState.isPlaying,
                                    onSongClick = { song -> viewModel.playSong(song, songs) },
                                    onFavoriteClick = { song -> viewModel.toggleFavorite(song) },
                                    onViewAll = onOpenSongsTab,
                                )
                                Spacer(Modifier.height(16.dp))
                            }
                            "albums" -> if (settings.showHomeAlbums) {
                                HomeAlbumsSection(
                                    albums = albums,
                                    onAlbumClick = { album ->
                                        onOpenCollection(CollectionType.ALBUM, album.name)
                                    },
                                    onViewAll = {
                                        onOpenCollection(CollectionType.ALBUM, "")
                                    },
                                )
                                Spacer(Modifier.height(16.dp))
                            }
                            "artists" -> if (settings.showHomeArtists) {
                                HomeArtistsSection(
                                    artists = artists,
                                    onArtistClick = { artist ->
                                        onOpenCollection(CollectionType.ARTIST, artist.name)
                                    },
                                    onViewAll = {
                                        onOpenCollection(CollectionType.ARTIST, "")
                                    },
                                )
                                Spacer(Modifier.height(16.dp))
                            }
                            "genres" -> if (settings.showHomeGenres) {
                                HomeGenresSection(
                                    genres = genres,
                                    onGenreClick = { genre ->
                                        onOpenCollection(CollectionType.GENRE, genre)
                                    },
                                )
                                Spacer(Modifier.height(16.dp))
                            }
                            "recent" -> if (settings.showHomeRecent) {
                                HomeRecentSection(
                                    songs = recentSongs,
                                    onSongClick = { song -> viewModel.playSong(song, recentSongs) },
                                )
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }

                    item(key = "analyze_card") {
                        LooperAnalyzeEntryCard(
                            totalSongs = songs.size,
                            onClick = onOpenAnalyze,
                        )
                    }
                }

                HomeTopBar(
                    scrollOffsetPx = scrollOffsetPx,
                    isOnlineMode = isOnlineMode,
                    navbarStyle = settings.navbarStyle,
                    profilePhotoPath = null,
                    onToggleOnlineMode = { isOnlineMode = !isOnlineMode },
                    onSearchClick = onOpenSearch,
                    onProfileClick = onOpenSettings,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
}
