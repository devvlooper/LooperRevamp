package com.looper.music.ui.screens.songs

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.BuildConfig
import com.looper.music.R
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperAssetIcon
import com.looper.music.data.db.SongEntity
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.MainViewModel
import com.looper.music.ui.components.AppSkeleton
import com.looper.music.ui.components.EmptyStateCard
import com.looper.music.ui.components.LargeTabHeader
import com.looper.music.ui.components.PremiumSection
import com.looper.music.ui.sheets.AddToPlaylistSheet
import com.looper.music.ui.sheets.EditSongSheet
import com.looper.music.ui.sheets.SleepTimerSheetContent
import com.looper.music.ui.sheets.SongDetailsBottomSheet
import com.looper.music.ui.sheets.SongOptionsBottomSheet
import com.looper.music.ui.welcome.FirstScanStage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Android Songs tab matching `lib/ui/android/tabs/songs/android_songs_tab.dart`.
 */
@Composable
fun AndroidSongsTab(
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenSongInfo: (SongEntity) -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val songs by viewModel.songs.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val scanProgress by viewModel.scanProgress.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()
    val isInitialized by viewModel.isLibraryInitialized.collectAsState()
    val pendingEnrichmentCount by viewModel.pendingEnrichmentCount.collectAsState()
    val cachedOnlineIds by viewModel.cachedOnlineIds.collectAsState()

    val listState = rememberLazyListState()
    var shownSkeleton by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var isSelecting by remember { mutableStateOf(false) }

    var optionsSong by remember { mutableStateOf<SongEntity?>(null) }
    var detailsSong by remember { mutableStateOf<SongEntity?>(null) }
    var editSong by remember { mutableStateOf<SongEntity?>(null) }
    var playlistPickerSong by remember { mutableStateOf<SongEntity?>(null) }
    var deleteConfirmSong by remember { mutableStateOf<SongEntity?>(null) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }

    // Wait 2s after cold start before refreshing stale library so Home first frames settle.
    LaunchedEffect(Unit) {
        delay(2000L)
        viewModel.refreshIfStale()
    }

    // Track scroll direction + 50.dp threshold for the floating Shuffle FAB.
    val density = LocalDensity.current
    val hideThresholdPx = with(density) { 50.dp.toPx() }
    var lastOffsetPx by remember { mutableIntStateOf(0) }
    var isShuffleVisible by remember { mutableStateOf(true) }
    val scrollPosition by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
    }
    LaunchedEffect(scrollPosition) {
        val (index, offset) = scrollPosition
        val approxOffset = if (index > 0) Int.MAX_VALUE / 2 else offset
        when {
            approxOffset <= 0 -> isShuffleVisible = true
            approxOffset > lastOffsetPx && approxOffset > hideThresholdPx -> isShuffleVisible = false
            approxOffset < lastOffsetPx -> isShuffleVisible = true
        }
        lastOffsetPx = approxOffset
    }

    val onlineActive = BuildConfig.ENABLE_ONLINE_STREAMING && settings.enableInternet && settings.onlineEnabled
    val uncachedVideoIds = remember(songs, onlineActive, cachedOnlineIds) {
        if (onlineActive) {
            emptySet()
        } else {
            songs.mapNotNull { s ->
                val vid = s.videoId
                if (s.isOnline && vid != null && vid !in cachedOnlineIds) vid else null
            }.toSet()
        }
    }

    val transparentBg = settings.enableDynamicTheming || settings.keepBackgroundGradient
    val hasCurrentSong = playbackState.currentSong != null

    val loadState = when {
        !isInitialized && songs.isEmpty() -> {
            shownSkeleton = true
            "loading"
        }
        scanProgress.isScanning && songs.isEmpty() -> "scanning"
        songs.isEmpty() -> "empty"
        else -> "content"
    }

    fun showMessage(message: String) {
        scope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = if (transparentBg) Color.Transparent else MaterialTheme.colorScheme.surface,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = if (hasCurrentSong) 144.dp else 88.dp),
            )
        },
    ) { _ ->
        AnimatedContent(
            targetState = loadState,
            transitionSpec = {
                fadeIn(tween(AppDurations.medium2, easing = AppCurves.standard)) togetherWith
                    fadeOut(tween(AppDurations.medium2, easing = AppCurves.exit))
            },
            label = "songsLoadStateSwitcher",
        ) { state ->
            when (state) {
                "loading" -> SongsSkeletonView()
                "scanning" -> SongsScanningView()
                "empty" -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateCard(
                        icon = Icons.Rounded.MusicNote,
                        title = stringResource(R.string.noSongsFound),
                    )
                }
                else -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (transparentBg) Color.Transparent else MaterialTheme.colorScheme.surface,
                        ),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LargeTabHeader(
                            eyebrow = stringResource(R.string.allSongsEyebrow),
                            title = stringResource(R.string.songs),
                            navbarStyle = settings.navbarStyle,
                            profilePhotoPath = settings.userPhotoPath,
                            onSearchClick = onOpenSearch,
                            onProfileClick = onOpenSettings,
                        )

                        SongsList(
                            songs = songs,
                            listState = listState,
                            currentSongId = playbackState.currentSong?.id,
                            isPlaying = playbackState.isPlaying,
                            sortStrategy = settings.songSortStrategy,
                            showAlbumNextToArtist = settings.showAlbumNextToArtist,
                            isLibrarySongs = true,
                            showEnrichmentIndicator = true,
                            pendingEnrichmentCount = pendingEnrichmentCount,
                            wave = !shownSkeleton,
                            isRefreshing = isRefreshing,
                            seeThroughBackground = transparentBg,
                            playlists = playlists,
                            uncachedVideoIds = uncachedVideoIds,
                            onSongClick = { song ->
                                viewModel.playSong(song, songs)
                            },
                            onRefresh = {
                                scope.launch {
                                    isRefreshing = true
                                    viewModel.refreshLibrary()
                                    delay(350L)
                                    isRefreshing = false
                                }
                            },
                            onOpenSort = { showSortSheet = true },
                            onOpenArtist = onOpenArtist,
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onMoreClick = { optionsSong = it },
                            onBulkFavorite = { picked, fav ->
                                viewModel.setSongsFavorite(picked, fav)
                            },
                            onBulkAddToPlaylist = { playlist, picked ->
                                viewModel.addSongsToPlaylist(playlist, picked)
                            },
                            onCreatePlaylistWithSongs = { name, picked ->
                                viewModel.createPlaylist(name, picked)
                            },
                            onBulkShare = { picked ->
                                viewModel.shareSongs(context, picked)
                            },
                            onBulkDelete = { picked ->
                                scope.launch {
                                    viewModel.deleteSongs(picked)
                                }
                            },
                            onShowMessage = ::showMessage,
                            onSelectionStateChanged = { selecting, _ -> isSelecting = selecting },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // 48x48 blurred Shuffle FAB matching `android_songs_tab.dart:164-221`.
                    val bottomPadding by animateDpAsState(
                        targetValue = if (hasCurrentSong) 200.dp else 120.dp,
                        animationSpec = tween(durationMillis = AppDurations.medium1, easing = AppCurves.inOut),
                        label = "shuffleFabBottom",
                    )

                    AnimatedVisibility(
                        visible = isShuffleVisible && songs.isNotEmpty() && !isSelecting,
                        enter = fadeIn(tween(AppDurations.medium2)) +
                            slideInVertically(tween(AppDurations.medium2)) { it * 2 },
                        exit = fadeOut(tween(AppDurations.medium2)) +
                            slideOutVertically(tween(AppDurations.medium2)) { it * 2 },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = bottomPadding, end = AppSpacing.s40),
                    ) {
                        PremiumSection(
                            borderRadius = RoundedCornerShape(48.dp),
                            useBlur = true,
                            disableBlurSetting = settings.disableBlur,
                            backgroundColor = Color.White.copy(alpha = 0.04f),
                            onTap = {
                                TouchHaptics.medium(view)
                                if (songs.isNotEmpty()) {
                                    val shuffled = songs.shuffled()
                                    viewModel.playSong(shuffled.first(), shuffled)
                                }
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            LooperAssetIcon(
                                assetPath = AppIcons.shuffleHome,
                                contentDescription = stringResource(R.string.shuffleTitle),
                                tint = null,
                                size = 40.dp,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSortSheet) {
        SortBottomSheet(
            selectedStrategy = settings.songSortStrategy,
            isAscending = settings.sortAscending,
            onSelectStrategy = { strategy -> viewModel.setSongSortStrategy(strategy) },
            onToggleSortOrder = { viewModel.toggleSortOrder() },
            onDismiss = { showSortSheet = false },
        )
    }

    optionsSong?.let { song ->
        val liveSong = songs.firstOrNull { it.id == song.id } ?: song
        SongOptionsBottomSheet(
            song = liveSong,
            isFavorite = liveSong.isFavorite,
            isOnline = liveSong.isOnline,
            onShowDetails = {
                optionsSong = null
                detailsSong = liveSong
            },
            onAddToPlaylists = {
                optionsSong = null
                playlistPickerSong = liveSong
            },
            onDownloadOrPlayNext = {
                optionsSong = null
                viewModel.playback.addNext(liveSong)
                showMessage(context.getString(R.string.willPlayNext))
            },
            onOpenEqualizer = {
                optionsSong = null
                onOpenEqualizer()
            },
            onPlayNext = {
                optionsSong = null
                viewModel.playback.addNext(liveSong)
                showMessage(context.getString(R.string.willPlayNext))
            },
            onAddToQueue = {
                optionsSong = null
                viewModel.playback.addToQueue(liveSong)
                showMessage(context.getString(R.string.addedToQueue))
            },
            onToggleFavorite = {
                optionsSong = null
                viewModel.toggleFavorite(liveSong)
            },
            onOpenSleepTimer = {
                optionsSong = null
                showSleepTimerSheet = true
            },
            onShare = {
                optionsSong = null
                viewModel.shareSongs(context, listOf(liveSong))
            },
            onOpenTechnicalInfo = {
                optionsSong = null
                onOpenSongInfo(liveSong)
            },
            onEditSong = {
                optionsSong = null
                editSong = liveSong
            },
            onDeleteSong = {
                optionsSong = null
                deleteConfirmSong = liveSong
            },
            onDismiss = { optionsSong = null },
        )
    }

    detailsSong?.let { song ->
        SongDetailsBottomSheet(
            song = song,
            onDismiss = { detailsSong = null },
        )
    }

    editSong?.let { song ->
        EditSongSheet(
            song = song,
            initialLyrics = song.lyrics.orEmpty(),
            onSave = { result ->
                viewModel.updateSongMetadata(song, result)
                editSong = null
                showMessage(context.getString(R.string.songInfoUpdated))
            },
            onDismiss = { editSong = null },
        )
    }

    playlistPickerSong?.let { song ->
        val memberIds = playlists.filter { song.path in it.songPaths }.map { it.id }.toSet()
        AddToPlaylistSheet(
            playlists = playlists,
            memberPlaylistIds = memberIds,
            onTogglePlaylist = { pl, add ->
                if (add) {
                    viewModel.addSongsToPlaylist(pl, listOf(song))
                    showMessage(context.getString(R.string.addedTo, pl.name))
                } else {
                    viewModel.removeSongFromPlaylist(pl, song)
                    showMessage(context.getString(R.string.removedFromPlaylist))
                }
            },
            onCreatePlaylist = { newName ->
                viewModel.createPlaylist(newName, listOf(song))
                showMessage(context.getString(R.string.addedTo, newName))
            },
            onDismiss = { playlistPickerSong = null },
        )
    }

    if (showSleepTimerSheet) {
        SleepTimerSheetContent(
            remainingMs = playbackState.sleepTimerRemainingMs,
            remainingSongs = playbackState.sleepTimerSongsRemaining,
            onSelectMinutes = { mins ->
                viewModel.playback.startSleepTimer(minutes = mins)
            },
            onEndOfCurrentSong = {
                viewModel.playback.startSleepTimer(songCount = 1)
            },
            onSelectSongCount = { count ->
                viewModel.playback.startSleepTimer(songCount = count)
            },
            onCancelTimer = {
                viewModel.playback.startSleepTimer(minutes = 0)
            },
            onDismiss = { showSleepTimerSheet = false },
        )
    }

    deleteConfirmSong?.let { song ->
        AlertDialog(
            onDismissRequest = { deleteConfirmSong = null },
            title = { Text(stringResource(R.string.deleteSong)) },
            text = { Text(stringResource(R.string.deleteSongConfirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteConfirmSong = null
                        scope.launch {
                            val remaining = viewModel.deleteSongs(listOf(song))
                            showMessage(
                                context.getString(
                                    if (remaining.isEmpty()) R.string.songDeletedSuccess else R.string.songDeleteFailed,
                                ),
                            )
                        }
                    },
                ) {
                    Text(stringResource(R.string.delete), color = Color.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmSong = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SongsSkeletonView() {
    AppSkeleton {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = AppSpacing.s20),
        ) {
            for (i in 0 until 10) {
                SongRowSkeleton(index = i)
            }
        }
    }
}

@Composable
private fun SongsScanningView() {
    val assets = LocalContext.current.assets
    val phases = listOf(
        stringResource(R.string.loadingPhase1),
        stringResource(R.string.loadingPhase2),
        stringResource(R.string.loadingPhase3),
        stringResource(R.string.loadingPhase4),
    )
    var phaseIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(4000L)
            phaseIndex = (phaseIndex + 1) % phases.size
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.s32),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White.copy(alpha = 0.02f), RoundedCornerShape(AppRadius.x4l))
                .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(AppRadius.x4l))
                .padding(AppSpacing.s32),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            FirstScanStage()
            Spacer(Modifier.height(AppSpacing.s36))
            Text(
                text = stringResource(R.string.loadingMusicLibrary),
                textAlign = TextAlign.Center,
                style = AppFonts.familyStyle(
                    assets = assets,
                    familyName = AppFonts.JOST,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.5.sp,
                ),
            )
            Spacer(Modifier.height(AppSpacing.s12))
            AnimatedContent(
                targetState = phaseIndex,
                transitionSpec = {
                    fadeIn(tween(AppDurations.long2)) togetherWith fadeOut(tween(AppDurations.long2))
                },
                label = "songsLoadingPhase",
            ) { idx ->
                Text(
                    text = phases[idx],
                    textAlign = TextAlign.Center,
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        color = Color.White.copy(alpha = 0.35f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.5.sp,
                    ),
                )
            }
        }
    }
}
