package com.looper.music.ui.screens.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.motion.AppRoutes
import com.looper.music.core.navigation.CollectionType
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppMotion
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperAssetIcon
import com.looper.music.data.db.SongEntity
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.MainViewModel
import com.looper.music.ui.components.AppRefreshIndicator
import com.looper.music.ui.components.LargeTabHeader
import com.looper.music.ui.components.OptimizedImage
import com.looper.music.ui.components.SongArtwork
import com.looper.music.ui.components.TabHeaderFade
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

// Panel = the dark rounded group; tile = the lighter card inside it.
// android_library_tab.dart:L33-L35
private val PanelColor = Color.White.copy(alpha = 0.06f)
private val TileColor = Color.White.copy(alpha = 0.11f)
private val GhostColor = Color.White.copy(alpha = 0.16f)

private enum class LibrarySubView {
    Hub,
    Favorites,
    RecentlyPlayed,
    Downloads,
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
    AndroidLibraryTab(
        viewModel = viewModel,
        onOpenSearch = onOpenSearch,
        onOpenSettings = onOpenSettings,
        onOpenCollection = onOpenCollection,
        modifier = modifier,
    )
}

/**
 * 1:1 port of `AndroidLibraryTab` (`lib/ui/android/tabs/library/android_library_tab.dart`).
 */
@Composable
fun AndroidLibraryTab(
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenCollection: (CollectionType, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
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

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val showFade by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 }
    }

    val songsById = remember(songs) { songs.associateBy { it.id } }
    val songsByPath = remember(songs) { songs.associateBy { it.path } }
    val genres = remember(songs) {
        songs.groupBy { it.genre?.takeIf { g -> g.isNotBlank() } ?: "Unknown" }
            .entries
            .sortedByDescending { it.value.size }
            .map { it.key to it.value }
    }
    val foldersCount = remember(songs) {
        songs.mapNotNull { File(it.path).parent }.distinct().size
    }
    val downloadSongs = remember(songs) {
        songs.filter { !it.isRemote && it.path.contains("/Download", ignoreCase = true) }
    }
    val hasDownloads = downloadSongs.isNotEmpty()
    val showDownloads = hasDownloads && !settings.libraryPins.contains("downloads")

    val favoriteArt = remember(favoriteSongs) { distinctArts(favoriteSongs.map { it.artPath }) }
    val playlistArt = remember(playlists, songsByPath) {
        distinctArts(
            playlists.map { it.coverPath } +
                playlists.take(4).flatMap { pl -> pl.songPaths.mapNotNull { songsByPath[it]?.artPath } },
        )
    }
    val artistArt = remember(artists) { distinctArts(artists.map { it.artPath }) }
    val albumArt = remember(albums) { distinctArts(albums.map { it.artPath }) }

    val reducedMotion = AppMotion.isReducedMotion()

    fun go(target: LibrarySubView) {
        TouchHaptics.light(view)
        subView = target
    }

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
                FavoritesView(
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
                RecentlyPlayedView(
                    songs = recentSongs,
                    currentSongId = playbackState.currentSong?.id,
                    isPlaying = playbackState.isPlaying,
                    onSongClick = { viewModel.playSong(it, recentSongs) },
                    onFavoriteClick = { viewModel.toggleFavorite(it) },
                    onBack = { subView = LibrarySubView.Hub },
                    modifier = modifier,
                )
            }
            LibrarySubView.Downloads -> {
                DownloadsView(
                    songs = downloadSongs,
                    currentSongId = playbackState.currentSong?.id,
                    isPlaying = playbackState.isPlaying,
                    onSongClick = { viewModel.playSong(it, downloadSongs) },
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
                    songs = songs,
                    onArtistClick = { a -> onOpenCollection(CollectionType.ARTIST, a.name) },
                    onBack = { subView = LibrarySubView.Hub },
                    modifier = modifier,
                )
            }
            LibrarySubView.Albums -> {
                AlbumsGrid(
                    albums = albums,
                    songs = songs,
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
                val tabBg = if (settings.enableDynamicTheming || settings.keepBackgroundGradient) {
                    Color.Transparent
                } else {
                    MaterialTheme.colorScheme.surface
                }
                Column(
                    modifier = modifier
                        .fillMaxSize()
                        .background(tabBg),
                ) {
                    LargeTabHeader(
                        eyebrow = stringResource(R.string.yourLibraryEyebrow),
                        title = stringResource(R.string.library),
                        navbarStyle = settings.navbarStyle,
                        profilePhotoPath = null,
                        onSearchClick = onOpenSearch,
                        onProfileClick = onOpenSettings,
                    )

                    Box(modifier = Modifier.weight(1f)) {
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
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = AppSpacing.s17,
                                    top = AppSpacing.s8,
                                    end = AppSpacing.s17,
                                    bottom = 200.dp,
                                ),
                            ) {
                                item(key = "pins") {
                                    LibraryPinsPanel(
                                        pinnedIds = settings.libraryPins,
                                        playlists = playlists,
                                        songsByPath = songsByPath,
                                        hasDownloads = hasDownloads,
                                        onPinClick = { pin ->
                                            when {
                                                pin == "favorites" -> go(LibrarySubView.Favorites)
                                                pin == "downloads" -> go(LibrarySubView.Downloads)
                                                pin.startsWith("playlist:") -> {
                                                    onOpenCollection(CollectionType.PLAYLIST, pin.removePrefix("playlist:"))
                                                }
                                            }
                                        },
                                        onOpenCustomize = {
                                            TouchHaptics.light(view)
                                            showCustomizeSheet = true
                                        },
                                    )
                                }

                                item(key = "recently_played") {
                                    LibraryPanel(
                                        padding = PaddingValues(bottom = AppSpacing.s10),
                                    ) {
                                        RecentlyPlayedPanelContent(
                                            songs = recentSongs,
                                            onOpen = { go(LibrarySubView.RecentlyPlayed) },
                                            onPlaySong = { index ->
                                                TouchHaptics.light(view)
                                                viewModel.playSong(recentSongs[index], recentSongs)
                                            },
                                        )
                                    }
                                    Spacer(Modifier.height(AppSpacing.s22))
                                }

                                item(key = "cat_grid_1") {
                                    LibraryPanel {
                                        Column {
                                            Row {
                                                CategoryTile(
                                                    title = stringResource(R.string.favorites),
                                                    svgAsset = AppIcons.libraryStar,
                                                    svgRight = (-20).dp,
                                                    svgTop = (-29).dp,
                                                    onClick = { go(LibrarySubView.Favorites) },
                                                    bottom = { ArtStrip(paths = favoriteArt) },
                                                )
                                                Spacer(Modifier.width(AppSpacing.s8))
                                                CategoryTile(
                                                    title = stringResource(R.string.playlists),
                                                    svgAsset = AppIcons.libraryPlaylist,
                                                    svgRight = (-13.5).dp,
                                                    svgTop = (-13.8).dp,
                                                    onClick = { go(LibrarySubView.Playlists) },
                                                    bottom = { ArtStrip(paths = playlistArt) },
                                                )
                                            }
                                            Spacer(Modifier.height(AppSpacing.s8))
                                            Row {
                                                CategoryTile(
                                                    title = stringResource(R.string.artists),
                                                    svgAsset = AppIcons.libraryMic,
                                                    svgRight = (-6).dp,
                                                    svgTop = (-9).dp,
                                                    onClick = { go(LibrarySubView.Artists) },
                                                    count = artists.size,
                                                    bottom = {
                                                        ArtStrip(
                                                            paths = artistArt,
                                                            circle = true,
                                                            alignEnd = true,
                                                        )
                                                    },
                                                )
                                                Spacer(Modifier.width(AppSpacing.s8))
                                                CategoryTile(
                                                    title = stringResource(R.string.albums),
                                                    icon = Icons.Rounded.Album,
                                                    onClick = { go(LibrarySubView.Albums) },
                                                    bottom = { ArtStrip(paths = albumArt) },
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(AppSpacing.s22))
                                }

                                item(key = "cat_grid_2") {
                                    LibraryPanel {
                                        Row {
                                            CategoryTile(
                                                title = stringResource(R.string.folders),
                                                icon = Icons.Rounded.FolderCopy,
                                                iconAtBottom = true,
                                                onClick = { go(LibrarySubView.Folders) },
                                                count = foldersCount,
                                            )
                                            Spacer(Modifier.width(AppSpacing.s8))
                                            CategoryTile(
                                                title = stringResource(R.string.genres),
                                                icon = Icons.Rounded.Apps,
                                                iconAtBottom = true,
                                                onClick = { go(LibrarySubView.Genres) },
                                                count = genres.size,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(AppSpacing.s22))
                                }

                                item(key = "bottom_links") {
                                    LibraryPanel(padding = PaddingValues(0.dp)) {
                                        Column {
                                            if (showDownloads) {
                                                LinkRow(
                                                    icon = Icons.Rounded.Download,
                                                    title = stringResource(R.string.downloads),
                                                    onClick = { go(LibrarySubView.Downloads) },
                                                )
                                            }
                                            LinkRow(
                                                icon = Icons.Rounded.PushPin,
                                                title = stringResource(R.string.customizeLibrary),
                                                onClick = {
                                                    TouchHaptics.light(view)
                                                    showCustomizeSheet = true
                                                },
                                            )
                                        }
                                    }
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

    if (showCustomizeSheet) {
        CustomizeLibrarySheet(
            pinnedIds = settings.libraryPins,
            playlists = playlists,
            songsByPath = songsByPath,
            hasDownloads = hasDownloads,
            onTogglePin = { key -> viewModel.toggleLibraryPin(key) },
            onReorderPins = { next -> viewModel.updateLibraryPins(next) },
            onDismiss = { showCustomizeSheet = false },
        )
    }
}

private fun distinctArts(paths: Iterable<String?>): List<String> =
    paths.filterNotNull().filter { it.isNotEmpty() }.distinct().take(4)

@Composable
private fun LibraryPanel(
    padding: PaddingValues = PaddingValues(AppSpacing.s8),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(PanelColor)
            .padding(padding),
    ) {
        content()
    }
}

@Composable
private fun RecentlyPlayedPanelContent(
    songs: List<SongEntity>,
    onOpen: () -> Unit,
    onPlaySong: (Int) -> Unit,
) {
    val assets = LocalContext.current.assets
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen),
        ) {
            LooperAssetIcon(
                assetPath = AppIcons.libraryRecent,
                contentDescription = null,
                tint = Color.Unspecified,
                size = 64.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 7.dp, y = (-18).dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.s17,
                        top = AppSpacing.s16,
                        end = AppSpacing.s17,
                        bottom = AppSpacing.s16,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.recentlyPlayed),
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Spacer(Modifier.width(AppSpacing.s4))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        HorizontalDivider(
            thickness = 0.6.dp,
            color = Color.White.copy(alpha = 0.1f),
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(AppSpacing.s10))

        if (songs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.noRecentlyPlayedTracks),
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        color = Color.White.copy(alpha = 0.3f),
                        fontSize = 13.sp,
                    ),
                )
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = AppSpacing.s8),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s7),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                    RecentCard(
                        song = song,
                        onClick = { onPlaySong(index) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentCard(
    song: SongEntity,
    onClick: () -> Unit,
) {
    val assets = LocalContext.current.assets
    Row(
        modifier = Modifier
            .width(164.dp)
            .height(50.dp)
            .clip(RoundedCornerShape(AppRadius.lg))
            .background(TileColor)
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.s11),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SongArtwork(
            artPath = song.artPath,
            isCurrent = false,
            isPlaying = false,
            size = 34.dp,
            borderRadius = RoundedCornerShape(AppRadius.xs),
            indicatorSize = 18.dp,
        )
        Spacer(Modifier.width(AppSpacing.s9))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppFonts.familyStyle(
                    assets = assets,
                    familyName = AppFonts.JOST,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp,
                ),
            )
            if (!song.artist.isNullOrEmpty()) {
                Text(
                    text = song.artist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 13.sp,
                        lineHeight = 15.sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun RowScope.CategoryTile(
    title: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    svgAsset: String? = null,
    svgRight: Dp = 0.dp,
    svgTop: Dp = 0.dp,
    count: Int? = null,
    iconAtBottom: Boolean = false,
    bottom: (@Composable () -> Unit)? = null,
) {
    val assets = LocalContext.current.assets
    Box(
        modifier = Modifier
            .weight(1f)
            .height(if (iconAtBottom) 85.dp else 87.dp)
            .clip(RoundedCornerShape(AppRadius.lg))
            .background(TileColor)
            .clipToBounds()
            .clickable(onClick = onClick),
    ) {
        if (svgAsset != null) {
            LooperAssetIcon(
                assetPath = svgAsset,
                contentDescription = null,
                tint = Color.Unspecified,
                size = 64.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = -svgRight, y = svgTop),
            )
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = GhostColor,
                modifier = Modifier
                    .align(if (iconAtBottom) Alignment.BottomEnd else Alignment.TopEnd)
                    .offset(
                        x = if (iconAtBottom) (-4).dp else 6.dp,
                        y = if (iconAtBottom) 12.dp else (-8).dp,
                    )
                    .rotate(if (iconAtBottom) 0f else -20f)
                    .size(64.dp),
            )
        }

        if (count != null) {
            Text(
                text = count.toString(),
                style = AppFonts.familyStyle(
                    assets = assets,
                    familyName = AppFonts.JOST,
                    color = GhostColor,
                    fontSize = 76.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 76.sp,
                ),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 14.dp, y = 26.dp),
            )
        }

        if (bottom != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 14.dp),
            ) {
                bottom()
            }
        }

        Text(
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 14.dp, top = 16.dp, end = 48.dp),
        )
    }
}

@Composable
private fun ArtStrip(
    paths: List<String>,
    circle: Boolean = false,
    alignEnd: Boolean = false,
) {
    if (paths.isEmpty()) return
    val size = 44.dp
    val step = 28.dp
    val visible = 30.dp
    val shown = if (alignEnd) paths.take(3) else paths
    val width = size + step * (shown.size - 1)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (alignEnd) Alignment.BottomEnd else Alignment.BottomStart,
    ) {
        Box(
            modifier = Modifier
                .width(width)
                .height(visible),
        ) {
            shown.forEachIndexed { index, path ->
                val shape = if (circle) CircleShape else RoundedCornerShape(AppRadius.xs)
                Box(
                    modifier = Modifier
                        .offset(x = step * index, y = 0.dp)
                        .size(size)
                        .shadow(elevation = 6.dp, shape = shape, clip = false)
                        .clip(shape),
                ) {
                    OptimizedImage(
                        imagePath = path,
                        width = size,
                        height = size,
                        cacheWidth = 132,
                    )
                }
            }
        }
    }
}

@Composable
private fun LinkRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
) {
    val assets = LocalContext.current.assets
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.s18, vertical = AppSpacing.s16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(AppSpacing.s14))
        Text(
            text = title,
            style = AppFonts.familyStyle(
                assets = assets,
                familyName = AppFonts.JOST,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            ),
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.size(18.dp),
        )
    }
}
