package com.looper.music.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.looper.music.BuildConfig
import com.looper.music.R
import com.looper.music.core.defaults.AlbumSortOption
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.defaults.ArtistSortOption
import com.looper.music.core.defaults.GenreSortOption
import com.looper.music.core.motion.DisableSystemOverscroll
import com.looper.music.core.motion.rubberBand
import com.looper.music.core.navigation.CollectionType
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppSprings
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.HomeOrder
import com.looper.music.data.settings.sheetShouldBlur
import com.looper.music.data.settings.statusBarBlurSigma
import com.looper.music.features.online.CollectionKind
import com.looper.music.features.online.OnlineCollection
import com.looper.music.features.online.OnlineShelf
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.MainViewModel
import com.looper.music.ui.components.AppLoadingIndicator
import com.looper.music.ui.components.AppRefreshIndicator
import com.looper.music.ui.components.EmptyStateCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun AndroidHomeTab(
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAccount: () -> Unit = onOpenSettings,
    onOpenSongsTab: () -> Unit = {},
    onOpenAnalyze: () -> Unit = {},
    onOpenCollection: (CollectionType, String) -> Unit = { _, _ -> },
    onOpenPlaylists: () -> Unit = { onOpenCollection(CollectionType.PLAYLIST, "") },
    onOpenAlbums: () -> Unit = { onOpenCollection(CollectionType.ALBUM, "") },
    onOpenArtists: () -> Unit = { onOpenCollection(CollectionType.ARTIST, "") },
    onOpenGenres: () -> Unit = { onOpenCollection(CollectionType.GENRE, "") },
    onOpenHistory: () -> Unit = onOpenSongsTab,
    onOpenOnlineSettings: () -> Unit = onOpenSettings,
    onOpenOnlineCollection: (OnlineCollection) -> Unit = { viewModel.playOnlineCollectionOrRadio(it) },
    onOpenOnlineViewAll: (OnlineShelf) -> Unit = {},
    onOpenTasteSetup: () -> Unit = {},
    onSongMore: (SongEntity) -> Unit = {},
    onReorderActiveChanged: ((() -> Unit)?) -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsState()
    val songs by viewModel.songs.collectAsState()
    val recentSongs by viewModel.recentSongs.collectAsState()
    val albumsRaw by viewModel.albums.collectAsState()
    val artistsRaw by viewModel.artists.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val scanProgress by viewModel.scanProgress.collectAsState()
    val onlineShelves by viewModel.onlineShelves.collectAsState()
    val onlineMoods by viewModel.onlineMoods.collectAsState()
    val activeOnlineMood by viewModel.activeOnlineMood.collectAsState()
    val onlineContinuation by viewModel.onlineContinuation.collectAsState()
    val isOnlineLoading by viewModel.isOnlineLoading.collectAsState()
    val isLoadingMoreOnline by viewModel.isLoadingMoreOnline.collectAsState()
    val onlineMoreFailed by viewModel.onlineMoreFailed.collectAsState()
    val onlineError by viewModel.onlineError.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()

    val isOnlineMode = BuildConfig.ENABLE_ONLINE_STREAMING && settings.enableInternet && settings.onlineEnabled
    val unknownLabel = stringResource(R.string.unknown)
    val onlineLoadFailedLabel = stringResource(R.string.onlineLoadFailed)

    var isRefreshing by remember { mutableStateOf(false) }
    var isReordering by remember { mutableStateOf(false) }
    var draftOrder by remember { mutableStateOf<List<String>>(emptyList()) }

    fun cancelReorder() {
        if (!isReordering) return
        isReordering = false
    }

    LaunchedEffect(isReordering) {
        onReorderActiveChanged(if (isReordering) ::cancelReorder else null)
    }
    DisposableEffect(Unit) {
        onDispose { onReorderActiveChanged(null) }
    }

    // Memoized sorting matching android_home_tab.dart
    val genresData = remember(songs, settings.genreSortOption, settings.showHomeGenres, unknownLabel) {
        if (!settings.showHomeGenres) {
            emptyList()
        } else {
            val map = LinkedHashMap<String, MutableList<SongEntity>>()
            for (s in songs) {
                val g = s.genre?.takeIf { it.isNotBlank() } ?: unknownLabel
                map.getOrPut(g) { mutableListOf() }.add(s)
            }
            val entries = map.entries.map { it.key to it.value.toList() }
            when (settings.genreSortOption) {
                GenreSortOption.NameAsc -> entries.sortedBy { it.first.lowercase() }
                GenreSortOption.NameDesc -> entries.sortedByDescending { it.first.lowercase() }
                GenreSortOption.SongCountDesc -> entries.sortedByDescending { it.second.size }
                GenreSortOption.SongCountAsc -> entries.sortedBy { it.second.size }
                GenreSortOption.DateAddedNewest -> entries.sortedByDescending { (_, list) -> list.maxOfOrNull { it.dateAdded } ?: 0L }
                GenreSortOption.DateAddedOldest -> entries.sortedBy { (_, list) -> list.minOfOrNull { it.dateAdded } ?: Long.MAX_VALUE }
                GenreSortOption.MostPlayed -> entries.sortedByDescending { (_, list) -> list.sumOf { it.playCount } }
                GenreSortOption.RecentlyPlayed -> entries.sortedByDescending { (_, list) -> list.maxOfOrNull { it.lastPlayed ?: 0L } ?: 0L }
            }
        }
    }

    val artists = remember(artistsRaw, songs, settings.artistSortOption, settings.showHomeArtists) {
        if (!settings.showHomeArtists) {
            emptyList()
        } else {
            val byArtist = songs.groupBy { it.artist.orEmpty().lowercase() }
            when (settings.artistSortOption) {
                ArtistSortOption.NameAsc -> artistsRaw.sortedBy { it.name.lowercase() }
                ArtistSortOption.NameDesc -> artistsRaw.sortedByDescending { it.name.lowercase() }
                ArtistSortOption.SongCountDesc -> artistsRaw.sortedByDescending { byArtist[it.name.lowercase()]?.size ?: 0 }
                ArtistSortOption.SongCountAsc -> artistsRaw.sortedBy { byArtist[it.name.lowercase()]?.size ?: 0 }
                ArtistSortOption.DateAddedNewest -> artistsRaw.sortedByDescending { a -> byArtist[a.name.lowercase()]?.maxOfOrNull { it.dateAdded } ?: 0L }
                ArtistSortOption.DateAddedOldest -> artistsRaw.sortedBy { a -> byArtist[a.name.lowercase()]?.minOfOrNull { it.dateAdded } ?: Long.MAX_VALUE }
                ArtistSortOption.MostPlayed -> artistsRaw.sortedByDescending { a -> byArtist[a.name.lowercase()]?.sumOf { it.playCount } ?: 0 }
                ArtistSortOption.RecentlyPlayed -> artistsRaw.sortedByDescending { a -> byArtist[a.name.lowercase()]?.maxOfOrNull { it.lastPlayed ?: 0L } ?: 0L }
            }
        }
    }

    val albums = remember(albumsRaw, songs, settings.albumSortOption, settings.showHomeAlbums) {
        if (!settings.showHomeAlbums) {
            emptyList()
        } else {
            val byAlbum = songs.groupBy { it.album.orEmpty().lowercase() }
            when (settings.albumSortOption) {
                AlbumSortOption.NameAsc -> albumsRaw.sortedBy { it.name.lowercase() }
                AlbumSortOption.NameDesc -> albumsRaw.sortedByDescending { it.name.lowercase() }
                AlbumSortOption.DateAddedNewest -> albumsRaw.sortedByDescending { it.dateAdded }
                AlbumSortOption.DateAddedOldest -> albumsRaw.sortedBy { it.dateAdded }
                AlbumSortOption.YearNewest -> albumsRaw.sortedByDescending { it.year ?: 0 }
                AlbumSortOption.YearOldest -> albumsRaw.sortedBy { it.year ?: Int.MAX_VALUE }
                AlbumSortOption.SongCountDesc -> albumsRaw.sortedByDescending { byAlbum[it.name.lowercase()]?.size ?: 0 }
                AlbumSortOption.SongCountAsc -> albumsRaw.sortedBy { byAlbum[it.name.lowercase()]?.size ?: 0 }
                AlbumSortOption.MostPlayed -> albumsRaw.sortedByDescending { a -> byAlbum[a.name.lowercase()]?.sumOf { it.playCount } ?: 0 }
                AlbumSortOption.RecentlyPlayed -> albumsRaw.sortedByDescending { a -> byAlbum[a.name.lowercase()]?.maxOfOrNull { it.lastPlayed ?: 0L } ?: 0L }
            }
        }
    }

    val songsById = remember(songs) { songs.associateBy { it.id } }
    val songsByPath = remember(songs) { songs.associateBy { it.path } }

    // Quick Picks (most played + recent mix up to 18) and Recently Added (newest first)
    val allQuickPicks = remember(songs) {
        val played = songs.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
        val pool = if (played.size >= 8) {
            (played.take(12) + songs.sortedByDescending { it.dateAdded }.take(12)).distinctBy { it.id }
        } else {
            songs
        }
        pool.take(18)
    }
    val dateAddedSongs = remember(songs) { songs.sortedByDescending { it.dateAdded } }

    if (scanProgress.isScanning && songs.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            AppLoadingIndicator(size = 38.dp)
        }
        return
    }

    if (songs.isEmpty() && !isOnlineMode) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            EmptyStateCard(
                icon = Icons.Rounded.MusicNote,
                title = stringResource(R.string.noSongsFound),
                subtitle = stringResource(R.string.emptyLibraryDesc),
            )
        }
        return
    }

    val onlineFirstLoad = isOnlineMode && isOnlineLoading && onlineShelves.isEmpty()
    val onlineArtists = remember(onlineShelves) {
        onlineShelves
            .flatMap { it.collections }
            .filter { it.kind == CollectionKind.ARTIST }
            .distinctBy { it.browseId }
    }
    val hasOnlineArtists = isOnlineMode && onlineArtists.isNotEmpty()
    val hasOnlineMore = isOnlineMode && onlineShelves.size > 2

    val sectionOrder = remember(settings.homeSectionOrder) {
        HomeOrder.withHomeRowIds(
            settings.homeSectionOrder.ifEmpty { AppDefaults.defaultHomeSectionOrder },
        )
    }

    val visibleRows = remember(
        sectionOrder,
        allQuickPicks,
        isOnlineMode,
        hasOnlineArtists,
        hasOnlineMore,
        onlineFirstLoad,
        dateAddedSongs,
        settings.showHomePlaylists,
        playlists,
        settings.showHomeArtists,
        artists,
        settings.showHomeAlbums,
        albums,
        settings.showHomeGenres,
        genresData,
        settings.showHomeRecent,
        recentSongs,
    ) {
        sectionOrder.filter { section ->
            when (section) {
                "quick_picks" -> allQuickPicks.isNotEmpty()
                "online_feed" -> isOnlineMode
                "online_artists" -> isOnlineMode && (onlineMoods.isNotEmpty() || hasOnlineArtists || onlineFirstLoad)
                "online_more" -> isOnlineMode && (hasOnlineMore || onlineFirstLoad || onlineContinuation != null)
                "songs" -> dateAddedSongs.isNotEmpty()
                "playlists" -> settings.showHomePlaylists && playlists.isNotEmpty()
                "artists" -> settings.showHomeArtists && artists.isNotEmpty()
                "albums" -> settings.showHomeAlbums && albums.isNotEmpty()
                "genres" -> settings.showHomeGenres && genresData.isNotEmpty()
                "recent" -> settings.showHomeRecent && recentSongs.isNotEmpty()
                else -> false
            }
        }
    }

    val holdAllowed = !isReordering && !onlineFirstLoad && visibleRows.size >= 2
    val listState = rememberLazyListState()
    var stretchFingerPx by remember { mutableFloatStateOf(0f) }
    val stretchDimensionPx = with(density) { 260.dp.toPx() }
    val stretchPx = rubberBand(stretchFingerPx.coerceAtLeast(0f), stretchDimensionPx)
    val stretchNestedScroll = remember(isReordering, stretchDimensionPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!isReordering && source == NestedScrollSource.UserInput && available.y < 0f && stretchFingerPx > 0f) {
                    val consumed = (-available.y).coerceAtMost(stretchFingerPx)
                    stretchFingerPx = (stretchFingerPx - consumed).coerceAtLeast(0f)
                    return Offset(0f, -consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!isReordering && source == NestedScrollSource.UserInput && available.y > 0f &&
                    listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                ) {
                    stretchFingerPx = (stretchFingerPx + available.y).coerceAtMost(stretchDimensionPx * 2f)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (stretchFingerPx > 0f) {
                    val anim = Animatable(stretchFingerPx)
                    anim.animateTo(0f, animationSpec = AppSprings.rubberBand) {
                        stretchFingerPx = value
                    }
                    stretchFingerPx = 0f
                }
                return Velocity.Zero
            }
        }
    }
    val tuckDistancePx = with(density) { 120.dp.toPx() }
    val scrollOffsetPx by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, tuckDistancePx)
            } else {
                tuckDistancePx
            }
        }
    }

    val accent = MaterialTheme.colorScheme.primary
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val tabBg = if (settings.enableDynamicTheming || settings.keepBackgroundGradient) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.surface
    }

    val heroMix = allQuickPicks
    val heroLibrary = songs

    val reorderListState = rememberLazyListState()

    HoldBloom(
        enabled = holdAllowed,
        isScrolling = listState.isScrollInProgress,
        onTriggered = {
            if (!isReordering) {
                draftOrder = visibleRows
                isReordering = true
            }
        },
        modifier = modifier,
    ) {
        AppRefreshIndicator(
            isRefreshing = isRefreshing,
            onRefresh = {
                if (isReordering) return@AppRefreshIndicator
                scope.launch {
                    isRefreshing = true
                    val startMs = System.currentTimeMillis()
                    viewModel.refreshLibrary()
                    if (isOnlineMode) {
                        val ok = withTimeoutOrNull(15_000L) {
                            viewModel.refreshOnlineFeedAndWait(force = true)
                        }
                        if (ok != true && snackbarHostState != null) {
                            snackbarHostState.showSnackbar(onlineLoadFailedLabel)
                        }
                    }
                    val elapsed = System.currentTimeMillis() - startMs
                    if (elapsed < 350L) delay(350L - elapsed)
                    isRefreshing = false
                }
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tabBg),
            ) {
                if (isReordering) {
                    val reorderRows = remember(draftOrder, visibleRows) {
                        draftOrder.filter { it in visibleRows }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = statusBarTop),
                    ) {
                        HomeReorderBar(
                            accent = accent,
                            onCancel = { cancelReorder() },
                            onDone = {
                                val saved = settings.homeSectionOrder.ifEmpty { AppDefaults.defaultHomeSectionOrder }
                                viewModel.setHomeSectionOrder(HomeOrder.mergeHomeOrder(saved, reorderRows))
                                isReordering = false
                            },
                        )
                        HomeReorderLazyList(
                            rows = reorderRows,
                            onMove = { from, to ->
                                if (from != to && from in reorderRows.indices && to in reorderRows.indices) {
                                    val mutable = reorderRows.toMutableList()
                                    val item = mutable.removeAt(from)
                                    mutable.add(to, item)
                                    draftOrder = mutable
                                }
                            },
                            accent = accent,
                            listState = reorderListState,
                            allQuickPicks = allQuickPicks,
                            dateAddedSongs = dateAddedSongs,
                            recentSongs = recentSongs,
                            albums = albums,
                            artists = artists,
                            playlists = playlists,
                            genres = genresData,
                            songs = songs,
                            onlineShelves = onlineShelves,
                            onlineArtists = onlineArtists,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    DisableSystemOverscroll {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(stretchNestedScroll),
                            contentPadding = PaddingValues(bottom = 0.dp),
                        ) {
                        item(key = "hero") {
                            HomeHero(
                                songs = heroLibrary,
                                mix = heroMix,
                                topArtists = artistsRaw,
                                weeklyMixSongs = recentSongs.take(30),
                                stretchPx = stretchPx,
                                onPlayTodayMix = {
                                    if (heroMix.isNotEmpty()) {
                                        viewModel.playSong(heroMix.first(), heroMix.shuffled())
                                    }
                                },
                                onPlayArtistPick = { artist ->
                                    val artistSongs = heroLibrary.filter {
                                        it.artist?.equals(artist.name, ignoreCase = true) == true
                                    }
                                    if (artistSongs.isNotEmpty()) {
                                        viewModel.playSong(artistSongs.first(), artistSongs.shuffled())
                                    }
                                },
                                onPlayWeeklyMix = {
                                    val mix = recentSongs.ifEmpty { heroLibrary.take(30) }
                                    if (mix.isNotEmpty()) {
                                        viewModel.playSong(mix.first(), mix.shuffled())
                                    }
                                },
                                onPlayCover = { queue, index ->
                                    TouchHaptics.light(view)
                                    if (queue.isNotEmpty()) {
                                        val safeIdx = index.coerceIn(0, queue.lastIndex)
                                        viewModel.playSong(queue[safeIdx], queue)
                                    }
                                },
                                onSurpriseMe = { pick ->
                                    val shuffled = heroLibrary.shuffled()
                                    val queue = listOf(pick) + shuffled.filter { it.path != pick.path }
                                    viewModel.playSong(pick, queue)
                                },
                                onTileSongClick = { song ->
                                    viewModel.playSong(song, heroLibrary)
                                },
                            )
                        }

                        items(visibleRows, key = { it }) { sectionId ->
                            val isFirst = visibleRows.firstOrNull() == sectionId
                            when (sectionId) {
                                "quick_picks" -> {
                                    QuickPicksSection(
                                        songs = allQuickPicks,
                                        showAlbum = settings.showAlbumNextToArtist && settings.showAlbumInQuickPicks,
                                        isFirstSection = isFirst,
                                        currentSongId = playbackState.currentSong?.id,
                                        isPlaying = playbackState.isPlaying,
                                        onSongClick = { song -> viewModel.playSong(song, allQuickPicks) },
                                        onPlayFromIndex = { queue, idx ->
                                            if (queue.isNotEmpty()) {
                                                viewModel.playSong(queue[idx.coerceIn(0, queue.lastIndex)], queue)
                                            }
                                        },
                                        onSongMore = onSongMore,
                                        onPlayAll = {
                                            if (allQuickPicks.isNotEmpty()) {
                                                viewModel.playSong(allQuickPicks.first(), allQuickPicks)
                                            }
                                        },
                                    )
                                }

                                "online_feed" -> {
                                    val topShelves = onlineShelves.take(2)
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        OnlineFeedTopStatus(
                                            isLoading = isOnlineLoading,
                                            hasShelves = onlineShelves.isNotEmpty(),
                                            isOffline = false,
                                            hasError = onlineError != null && onlineShelves.isEmpty(),
                                            showPersonalize = !settings.tasteSetupCompleted,
                                            onRetry = { viewModel.refreshOnlineFeed(force = true) },
                                            onOpenPersonalize = onOpenTasteSetup,
                                        )
                                        AnimatedContent(
                                            targetState = onlineFirstLoad,
                                            transitionSpec = {
                                                fadeIn(tween(AppDurations.medium2, easing = AppCurves.standard)) togetherWith
                                                    fadeOut(tween(AppDurations.medium2, easing = AppCurves.exit))
                                            },
                                            label = "onlineFeedSwitch",
                                        ) { firstLoading ->
                                            if (firstLoading) {
                                                Column {
                                                    OnlineShelfSkeleton()
                                                    OnlineShelfSkeleton()
                                                }
                                            } else {
                                                Column {
                                                    topShelves.forEach { shelf ->
                                                        OnlineShelfView(
                                                            shelf = shelf,
                                                            currentSongPath = playbackState.currentSong?.path,
                                                            isPlaying = playbackState.isPlaying,
                                                            onPlaySongs = { list, idx ->
                                                                val song = list.getOrNull(idx) ?: return@OnlineShelfView
                                                                viewModel.playOnlineSong(song, list)
                                                            },
                                                            onSongMore = { s -> onSongMore(s.toSongEntity()) },
                                                            onOpenCollection = onOpenOnlineCollection,
                                                            onPlayCollection = { viewModel.playOnlineCollectionOrRadio(it) },
                                                            onViewAll = onOpenOnlineViewAll,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                "online_artists" -> {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        OnlineMoodChipsSection(
                                            moods = onlineMoods,
                                            activeMood = activeOnlineMood,
                                            isLoading = isOnlineLoading,
                                            isFirstLoad = onlineFirstLoad,
                                            onSelectMood = { viewModel.selectOnlineMood(it) },
                                        )
                                        if (hasOnlineArtists || onlineFirstLoad) {
                                            OnlineArtistsForYouSection(
                                                artists = onlineArtists,
                                                isLoading = onlineFirstLoad,
                                                onArtistClick = onOpenOnlineCollection,
                                                onViewAll = {
                                                    onOpenOnlineViewAll(
                                                        OnlineShelf(
                                                            title = "Artists for you",
                                                            collections = onlineArtists,
                                                        ),
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }

                                "online_more" -> {
                                    val remaining = onlineShelves.drop(2)
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        if (onlineFirstLoad) {
                                            OnlineShelfSkeleton()
                                        } else {
                                            remaining.forEach { shelf ->
                                                OnlineShelfView(
                                                    shelf = shelf,
                                                    currentSongPath = playbackState.currentSong?.path,
                                                    isPlaying = playbackState.isPlaying,
                                                    onPlaySongs = { list, idx ->
                                                        val song = list.getOrNull(idx) ?: return@OnlineShelfView
                                                        viewModel.playOnlineSong(song, list)
                                                    },
                                                    onSongMore = { s -> onSongMore(s.toSongEntity()) },
                                                    onOpenCollection = onOpenOnlineCollection,
                                                    onPlayCollection = { viewModel.playOnlineCollectionOrRadio(it) },
                                                    onViewAll = onOpenOnlineViewAll,
                                                )
                                            }
                                            OnlineContinuationFooter(
                                                hasContinuation = onlineContinuation != null,
                                                isLoadingMore = isLoadingMoreOnline,
                                                moreFailed = onlineMoreFailed,
                                                onLoadMore = { viewModel.loadMoreOnline() },
                                            )
                                        }
                                    }
                                }

                                "playlists" -> {
                                    HomePlaylistsSection(
                                        playlists = playlists,
                                        songsById = songsById,
                                        songsByPath = songsByPath,
                                        onPlaylistClick = { pl ->
                                            onOpenCollection(CollectionType.PLAYLIST, pl.id.toString())
                                        },
                                        onViewAll = onOpenPlaylists,
                                    )
                                }

                                "songs" -> {
                                    HomeSongsSection(
                                        songs = dateAddedSongs,
                                        currentSongId = playbackState.currentSong?.id,
                                        isPlaying = playbackState.isPlaying,
                                        onSongClick = { song -> viewModel.playSong(song, dateAddedSongs) },
                                        onFavoriteClick = { song -> viewModel.toggleFavorite(song) },
                                        onSongMore = onSongMore,
                                        onViewAll = onOpenSongsTab,
                                    )
                                }

                                "albums" -> {
                                    HomeAlbumsSection(
                                        albums = albums,
                                        onAlbumClick = { album ->
                                            onOpenCollection(CollectionType.ALBUM, album.name)
                                        },
                                        onViewAll = onOpenAlbums,
                                    )
                                }

                                "artists" -> {
                                    HomeArtistsSection(
                                        artists = artists,
                                        onArtistClick = { artist ->
                                            onOpenCollection(CollectionType.ARTIST, artist.name)
                                        },
                                        onViewAll = onOpenArtists,
                                    )
                                }

                                "genres" -> {
                                    HomeGenresSection(
                                        genres = genresData,
                                        onGenreClick = { genre ->
                                            onOpenCollection(CollectionType.GENRE, genre)
                                        },
                                        onViewAll = onOpenGenres,
                                    )
                                }

                                "recent" -> {
                                    HomeRecentSection(
                                        songs = recentSongs,
                                        currentSongId = playbackState.currentSong?.id,
                                        isPlaying = playbackState.isPlaying,
                                        onSongClick = { song -> viewModel.playSong(song, recentSongs) },
                                        onViewAll = onOpenHistory,
                                    )
                                }
                            }
                        }

                        if (!isOnlineMode) {
                            item(key = "online_disabled_footer") {
                                OnlineDisabledHomeFooter(onOpenOnlineSettings = onOpenOnlineSettings)
                            }
                        }

                        item(key = "analyze_card") {
                            LooperAnalyzeEntryCard(
                                totalSongs = songs.size,
                                onClick = onOpenAnalyze,
                            )
                        }

                        item(key = "bottom_pad") {
                            Spacer(Modifier.height(200.dp))
                        }
                    }
                    }

                    HomeTopBar(
                        scrollOffsetPx = scrollOffsetPx,
                        isOnlineMode = isOnlineMode,
                        navbarStyle = settings.navbarStyle,
                        profilePhotoPath = settings.userPhotoPath,
                        blur = settings.statusBarBlur && settings.sheetShouldBlur,
                        statusBarBlurSigma = settings.statusBarBlurSigma,
                        selectedAvatarAsset = settings.selectedAvatarAsset,
                        avatarDynamicColor = settings.avatarDynamicColor,
                        showHeaderProfilePhoto = settings.showHeaderProfilePhoto,
                        onToggleOnlineMode = {
                            val next = !isOnlineMode
                            viewModel.setOnlineEnabled(next)
                            if (next && !settings.enableInternet) {
                                viewModel.setEnableInternet(true)
                            }
                        },
                        onSearchClick = onOpenSearch,
                        onProfileClick = onOpenAccount,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }
        }
    }
}
