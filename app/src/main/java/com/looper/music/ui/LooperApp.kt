package com.looper.music.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.motion.AppRoutes
import com.looper.music.core.motion.SubtleZoomSwap
import com.looper.music.core.navigation.CollectionType
import com.looper.music.core.navigation.RootTab
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppMotion
import com.looper.music.core.theme.LooperTheme
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.lyrics.AndroidLyricsScreen
import com.looper.music.ui.lyrics.LyricsStylePickerScreen
import com.looper.music.ui.player.PlayerStylePickerScreen
import com.looper.music.ui.screens.EqualizerScreen
import com.looper.music.ui.screens.NowPlayingScreen
import com.looper.music.ui.screens.analyze.AnalyzeScreen
import com.looper.music.ui.screens.home.HomeScreen
import com.looper.music.ui.screens.library.CollectionDetailScreen
import com.looper.music.ui.screens.library.LibraryScreen
import com.looper.music.ui.screens.online.AccountManagementScreen
import com.looper.music.ui.screens.online.MusicSourceUi
import com.looper.music.ui.screens.online.OnlineCollectionScreen
import com.looper.music.ui.screens.online.OnlineShelfItemUi
import com.looper.music.ui.screens.online.OnlineViewAllScreen
import com.looper.music.ui.screens.online.SourcesScreen
import com.looper.music.ui.screens.online.TasteProfileUiState
import com.looper.music.ui.screens.online.TasteProfilesScreen
import com.looper.music.ui.screens.search.SearchScreen
import com.looper.music.ui.screens.settings.AccountSettingsScreen
import com.looper.music.ui.screens.settings.SettingsCategoryScreen
import com.looper.music.ui.screens.settings.SettingsRootScreen
import com.looper.music.ui.screens.songinfo.SongInfoScreen
import com.looper.music.ui.screens.songs.SongsScreen
import com.looper.music.ui.sheets.LocalSheetBackdropState
import com.looper.music.ui.sheets.SheetBackdropState
import com.looper.music.ui.shell.AndroidShell
import com.looper.music.ui.shell.musicbar.MiniPlayerData
import com.looper.music.ui.shell.musicbar.rememberFluidPlayerState
import com.looper.music.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch
import java.io.File

private sealed interface PushRoute {
    data object Search : PushRoute
    data class CollectionDetail(val type: CollectionType, val idOrName: String) : PushRoute
    data class SongInfo(val song: SongEntity) : PushRoute
    data object Equalizer : PushRoute
    data object Analyze : PushRoute
    data object SettingsRoot : PushRoute
    data class SettingsCategory(val categoryId: String, val categoryTitle: String) : PushRoute
    data object AccountSettings : PushRoute
    data class OnlineCollection(
        val title: String,
        val subtitle: String,
        val tracks: List<OnlineShelfItemUi>,
    ) : PushRoute
    data class OnlineViewAll(
        val title: String,
        val items: List<OnlineShelfItemUi>,
    ) : PushRoute
    data object TasteProfiles : PushRoute
    data object AccountManagement : PushRoute
    data object Sources : PushRoute
    data object PlayerStylePicker : PushRoute
    data object LyricsStylePicker : PushRoute
    data object Lyrics : PushRoute
}

private sealed interface AppScreenDest {
    data class Tab(val tab: RootTab) : AppScreenDest
    data class Push(val route: PushRoute, val depth: Int) : AppScreenDest
}

private fun isRisePushRoute(route: PushRoute): Boolean = when (route) {
    PushRoute.Search,
    PushRoute.Equalizer,
    PushRoute.Analyze,
    PushRoute.SettingsRoot,
    PushRoute.PlayerStylePicker,
    PushRoute.LyricsStylePicker,
    PushRoute.Lyrics -> true
    else -> false
}

@Composable
fun LooperApp(
    viewModel: MainViewModel,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val sheetBackdropState = remember { SheetBackdropState() }

    val settings by viewModel.settings.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()
    val songs by viewModel.songs.collectAsState()
    val analyzeSnapshot by viewModel.analyzeSnapshot.collectAsState()
    val palette by viewModel.artworkPalette.collectAsState()
    val audioInfo by viewModel.audioSystemInfo.collectAsState()
    val dspConfig by viewModel.dspConfig.collectAsState()
    val autoEqResults by viewModel.autoEqResults.collectAsState()
    val selectedAutoEqName by viewModel.selectedAutoEqName.collectAsState()
    val latestRelease by viewModel.latestRelease.collectAsState()
    val onlineError by viewModel.onlineError.collectAsState()

    LaunchedEffect(playbackState.errorMessage) {
        val msg = playbackState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearPlaybackError()
        }
    }

    LaunchedEffect(onlineError) {
        val msg = onlineError
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearOnlineError()
        }
    }

    val showWelcome = !(
        settings.welcomeCompleted ||
            settings.onlineEnabled ||
            settings.libraryFolders.isNotEmpty() ||
            songs.isNotEmpty()
        )
    var playHomeReveal by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableStateOf(RootTab.Home) }
    val tabHistory = remember { mutableStateListOf<RootTab>() }
    val backStack = remember { mutableStateListOf<PushRoute>() }
    var isPopTransition by remember { mutableStateOf(false) }
    val fluidState = rememberFluidPlayerState()
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    fun selectTab(tab: RootTab) {
        isPopTransition = false
        if (tab != selectedTab) {
            tabHistory.add(selectedTab)
            selectedTab = tab
        }
        backStack.clear()
    }

    fun push(route: PushRoute) {
        isPopTransition = false
        backStack.add(route)
    }

    fun pop() {
        isPopTransition = true
        if (backStack.isNotEmpty()) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    fun openSearch() {
        if (settings.navbarStyle == NavbarStyle.Classic) {
            push(PushRoute.Search)
        } else {
            selectTab(RootTab.Search)
        }
    }

    val currentSong = playbackState.currentSong
    val miniPlayerData = remember(
        currentSong?.id,
        currentSong?.title,
        currentSong?.artist,
        currentSong?.artPath,
        playbackState.isPlaying,
        playbackState.positionMs,
        playbackState.durationMs,
    ) {
        currentSong?.let { song ->
            val progress = if (playbackState.durationMs > 0L) {
                (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val artModel: Any? = song.artPath?.takeIf { it.isNotBlank() }?.let { path ->
                if (path.startsWith("http")) path else File(path)
            }
            MiniPlayerData(
                title = song.title,
                artist = song.artist ?: "Unknown Artist",
                artworkModel = artModel,
                isPlaying = playbackState.isPlaying,
                progress = progress,
            )
        }
    }

    LooperTheme(
        accentColor = if (settings.enableDynamicTheming) palette.primary else com.looper.music.core.theme.AppColors.Lime,
        tertiaryColor = if (settings.enableDynamicTheming) palette.secondary else com.looper.music.core.theme.AppColors.Sand,
    ) {
        CompositionLocalProvider(LocalSheetBackdropState provides sheetBackdropState) {
            SubtleZoomSwap(
                targetState = showWelcome,
                durationMs = AppDurations.Medium2,
                enterScale = 0.96f,
                exitScale = 1.03f,
                label = "welcomeOrMainTransition",
            ) { inWelcome ->
                if (inWelcome) {
                    WelcomeScreen(
                        onEnableOnlineAndScan = {
                            viewModel.setEnableInternet(true)
                            if (hasAudioPermission) {
                                viewModel.refreshLibrary()
                            } else {
                                onRequestAudioPermission()
                            }
                        },
                        onComplete = {
                            viewModel.completeWelcome()
                            playHomeReveal = true
                        },
                    )
                } else {
                    val reducedMotion = AppMotion.isReducedMotion()
                    val currentDest: AppScreenDest = backStack.lastOrNull()?.let { route ->
                        AppScreenDest.Push(route = route, depth = backStack.size)
                    } ?: AppScreenDest.Tab(selectedTab)

                    BackHandler {
                        when {
                            fluidState.expandProgress.value > 0.01f -> {
                                scope.launch { fluidState.collapse() }
                            }
                            backStack.isNotEmpty() -> {
                                pop()
                            }
                            tabHistory.isNotEmpty() -> {
                                isPopTransition = true
                                selectedTab = tabHistory.removeAt(tabHistory.lastIndex)
                            }
                            else -> {
                                val now = System.currentTimeMillis()
                                if (now - lastBackPressMs <= 2000L) {
                                    (context as? Activity)?.finish()
                                } else {
                                    lastBackPressMs = now
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Press back again to exit")
                                    }
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidShell(
                            selectedTab = selectedTab,
                            onSelectTab = ::selectTab,
                            navbarStyle = settings.navbarStyle,
                            musicBarStyle = settings.musicBarStyle,
                            frostedMusicBar = settings.frostedMusicBar,
                            enableSlideGesture = settings.enableSlideGesture,
                            enableDynamicTheming = settings.enableDynamicTheming,
                            keepBackgroundGradient = settings.keepBackgroundGradient,
                            playHomeReveal = playHomeReveal,
                            sheetProgress = sheetBackdropState.progress,
                            miniPlayerData = miniPlayerData,
                            fluidState = fluidState,
                            onPlayPause = { viewModel.playback.togglePlayPause() },
                            onNext = { viewModel.playback.skipNext() },
                            onPrevious = { viewModel.playback.skipPrevious() },
                            expandedPlayerContent = { expandProgress ->
                                NowPlayingScreen(
                                    state = playbackState,
                                    playerStyle = settings.playerStyle,
                                    lyricsStyle = settings.lyricsStyle,
                                    tertiaryColor = palette.secondary,
                                    expandProgress = expandProgress,
                                    onDismiss = { scope.launch { fluidState.collapse() } },
                                    onPlayPause = { viewModel.playback.togglePlayPause() },
                                    onNext = { viewModel.playback.skipNext() },
                                    onPrevious = { viewModel.playback.skipPrevious() },
                                    onSeek = { viewModel.playback.seekTo(it) },
                                    onToggleShuffle = { viewModel.playback.toggleShuffle() },
                                    onCycleRepeat = { viewModel.playback.cycleRepeatMode() },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                                    onSelectQueueSong = { song ->
                                        val idx = playbackState.queue.indexOfFirst { it.id == song.id }
                                        if (idx >= 0) viewModel.playback.playQueue(playbackState.queue, idx)
                                    },
                                    onSetSleepTimer = { mins -> viewModel.playback.startSleepTimer(mins) },
                                    visualizerType = com.looper.music.ui.player.ArtworkVisualizerType.entries.getOrElse(
                                        settings.artworkVisualizerType,
                                    ) { com.looper.music.ui.player.ArtworkVisualizerType.NONE },
                                    onSelectPlayerStyle = { viewModel.setPlayerStyle(it) },
                                )
                            },
                        ) {
                            AnimatedContent(
                                targetState = currentDest,
                                transitionSpec = {
                                    val destInitial = initialState
                                    val destTarget = targetState
                                    when {
                                        destInitial is AppScreenDest.Tab && destTarget is AppScreenDest.Tab -> {
                                            AppRoutes.tabContentTransform(reducedMotion = reducedMotion)
                                        }
                                        !isPopTransition && destTarget is AppScreenDest.Push && isRisePushRoute(destTarget.route) -> {
                                            AppRoutes.riseContentTransform(isPop = false, reducedMotion = reducedMotion)
                                        }
                                        isPopTransition && destInitial is AppScreenDest.Push && isRisePushRoute(destInitial.route) -> {
                                            AppRoutes.riseContentTransform(isPop = true, reducedMotion = reducedMotion)
                                        }
                                        else -> {
                                            AppRoutes.drillContentTransform(isPop = isPopTransition, reducedMotion = reducedMotion)
                                        }
                                    }
                                },
                                label = "appScreenTransition",
                            ) { dest ->
                                when (dest) {
                                    is AppScreenDest.Tab -> {
                                        when (dest.tab) {
                                            RootTab.Home -> HomeScreen(
                                                viewModel = viewModel,
                                                onOpenSearch = ::openSearch,
                                                onOpenSettings = { push(PushRoute.SettingsRoot) },
                                                onOpenSongsTab = { selectTab(RootTab.Songs) },
                                                onOpenAnalyze = { push(PushRoute.Analyze) },
                                                onOpenCollection = { type, id ->
                                                    push(PushRoute.CollectionDetail(type, id))
                                                },
                                            )
                                            RootTab.Search -> SearchScreen(
                                                viewModel = viewModel,
                                                onOpenCollection = { type, id ->
                                                    push(PushRoute.CollectionDetail(type, id))
                                                },
                                            )
                                            RootTab.Songs -> SongsScreen(
                                                viewModel = viewModel,
                                                onOpenSearch = ::openSearch,
                                                onOpenSettings = { push(PushRoute.SettingsRoot) },
                                                onOpenArtist = { artist ->
                                                    push(PushRoute.CollectionDetail(CollectionType.ARTIST, artist))
                                                },
                                                onOpenSongInfo = { song ->
                                                    push(PushRoute.SongInfo(song))
                                                },
                                            )
                                            RootTab.Library -> LibraryScreen(
                                                viewModel = viewModel,
                                                onOpenSearch = ::openSearch,
                                                onOpenSettings = { push(PushRoute.SettingsRoot) },
                                                onOpenCollection = { type, id ->
                                                    push(PushRoute.CollectionDetail(type, id))
                                                },
                                            )
                                        }
                                    }

                                    is AppScreenDest.Push -> when (val topRoute = dest.route) {
                                        PushRoute.Search -> SearchScreen(
                                            viewModel = viewModel,
                                            onOpenCollection = { type, id ->
                                                push(PushRoute.CollectionDetail(type, id))
                                            },
                                        )

                                        is PushRoute.CollectionDetail -> CollectionDetailScreen(
                                            type = topRoute.type,
                                            idOrName = topRoute.idOrName,
                                            viewModel = viewModel,
                                            onBack = ::pop,
                                            onOpenSongInfo = { song -> push(PushRoute.SongInfo(song)) },
                                        )

                                        is PushRoute.SongInfo -> SongInfoScreen(
                                            song = topRoute.song,
                                            onBack = ::pop,
                                        )

                                        PushRoute.Equalizer -> EqualizerScreen(
                                            dspConfig = dspConfig,
                                            autoEqResults = autoEqResults,
                                            selectedAutoEqName = selectedAutoEqName,
                                            onBack = ::pop,
                                            onToggleEnabled = { viewModel.setEqualizerEnabled(it) },
                                            onBandChanged = { idx, db -> viewModel.updateEqSlot(idx, db) },
                                            onPreampChanged = { viewModel.updateEqSlot(0, it) },
                                            onBassChanged = { viewModel.updateEqSlot(1, it) },
                                            onTrebleChanged = { viewModel.updateEqSlot(2, it) },
                                            onResetFlat = { viewModel.resetEqFlat() },
                                            onSearchAutoEq = { viewModel.searchAutoEq(it) },
                                            onSelectAutoEq = { viewModel.applyAutoEq(it) },
                                            onUpdateSlot = { slot, db -> viewModel.updateEqSlot(slot, db) },
                                        )

                                        PushRoute.Analyze -> AnalyzeScreen(
                                            snapshot = analyzeSnapshot,
                                            onBack = ::pop,
                                            onPlaySong = { song -> viewModel.playSong(song) },
                                            onOpenArtist = { artist ->
                                                push(PushRoute.CollectionDetail(CollectionType.ARTIST, artist))
                                            },
                                            onOpenAlbum = { album ->
                                                push(PushRoute.CollectionDetail(CollectionType.ALBUM, album))
                                            },
                                        )

                                        PushRoute.SettingsRoot -> SettingsRootScreen(
                                            settings = settings,
                                            audioSystemInfo = audioInfo,
                                            currentIconId = viewModel.currentLauncherIcon(),
                                            latestRelease = latestRelease,
                                            onBack = ::pop,
                                            onOpenEqualizer = { push(PushRoute.Equalizer) },
                                            onOpenAnalyze = { push(PushRoute.Analyze) },
                                            onDarkThemeChanged = { viewModel.setDarkTheme(it) },
                                            onDynamicThemingChanged = { viewModel.setDynamicTheming(it) },
                                            onEnableInternetChanged = { viewModel.setEnableInternet(it) },
                                            onFontChanged = { viewModel.setFontFamily(it) },
                                            onOpenSources = { push(PushRoute.Sources) },
                                            onOpenAccountManagement = { push(PushRoute.AccountManagement) },
                                            onOpenTasteProfiles = { push(PushRoute.TasteProfiles) },
                                        )

                                        is PushRoute.SettingsCategory -> SettingsCategoryScreen(
                                            categoryId = topRoute.categoryId,
                                            categoryTitle = topRoute.categoryTitle,
                                            settings = settings,
                                            currentIconId = viewModel.currentLauncherIcon(),
                                            onBack = ::pop,
                                            onDarkThemeChanged = { viewModel.setDarkTheme(it) },
                                            onDynamicThemingChanged = { viewModel.setDynamicTheming(it) },
                                            onEnableInternetChanged = { viewModel.setEnableInternet(it) },
                                            onFontChanged = { viewModel.setFontFamily(it) },
                                            onOpenEqualizer = { push(PushRoute.Equalizer) },
                                            onOpenSources = { push(PushRoute.Sources) },
                                            onOpenAccountManagement = { push(PushRoute.AccountManagement) },
                                            onOpenTasteProfiles = { push(PushRoute.TasteProfiles) },
                                        )

                                        PushRoute.AccountSettings -> AccountSettingsScreen(
                                            displayName = settings.userName,
                                            avatarId = "default",
                                            avatarDynamicColor = settings.avatarDynamicColor,
                                            headerProfilePhoto = false,
                                            onBack = ::pop,
                                            onDisplayNameChange = {},
                                            onAvatarChange = {},
                                            onAvatarDynamicColorChange = {},
                                            onHeaderProfilePhotoChange = {},
                                            onOpenAccountManagement = { push(PushRoute.AccountManagement) },
                                        )

                                        is PushRoute.OnlineCollection -> OnlineCollectionScreen(
                                            title = topRoute.title,
                                            subtitle = topRoute.subtitle,
                                            tracks = topRoute.tracks,
                                            onBack = ::pop,
                                            onPlayAll = {},
                                            onDownloadAll = {},
                                            onTrackClick = {},
                                            onPlayNext = {},
                                            onAddToQueue = {},
                                        )

                                        is PushRoute.OnlineViewAll -> OnlineViewAllScreen(
                                            title = topRoute.title,
                                            items = topRoute.items,
                                            onBack = ::pop,
                                            onItemClick = {},
                                        )

                                        PushRoute.TasteProfiles -> TasteProfilesScreen(
                                            state = TasteProfileUiState(),
                                            onBack = ::pop,
                                        )

                                        PushRoute.AccountManagement -> AccountManagementScreen(
                                            isSignedIn = false,
                                            accountName = settings.userName.takeIf { it.isNotBlank() },
                                            accountEmail = null,
                                            lastSyncedText = null,
                                            onBack = ::pop,
                                            onSignIn = {},
                                            onSignOut = {},
                                            onSyncNow = {},
                                        )

                                        PushRoute.Sources -> SourcesScreen(
                                            sources = listOf(
                                                MusicSourceUi(
                                                    id = "ytm",
                                                    name = "YouTube Music",
                                                    kind = "Built-in",
                                                    enabled = settings.onlineEnabled,
                                                    statusText = if (settings.onlineEnabled) "Active" else "Disabled",
                                                    isBuiltIn = true,
                                                ),
                                            ),
                                            onBack = ::pop,
                                            onToggleSource = { _, enabled ->
                                                viewModel.setOnlineEnabled(enabled)
                                                viewModel.setEnableInternet(enabled)
                                            },
                                            onMoveUp = {},
                                            onMoveDown = {},
                                            onEditSource = {},
                                            onAddSource = {},
                                        )

                                        PushRoute.PlayerStylePicker -> PlayerStylePickerScreen(
                                            currentStyle = settings.playerStyle,
                                            song = currentSong,
                                            accentColor = palette.primary,
                                            onSelectStyle = { viewModel.setPlayerStyle(it) },
                                            onDismiss = ::pop,
                                        )

                                        PushRoute.LyricsStylePicker -> LyricsStylePickerScreen(
                                            selectedStyle = settings.lyricsStyle,
                                            accentColor = palette.primary,
                                            onSelectStyle = { viewModel.setLyricsStyle(it) },
                                            onDismiss = ::pop,
                                        )

                                        PushRoute.Lyrics -> AndroidLyricsScreen(
                                            style = settings.lyricsStyle,
                                            playbackState = playbackState,
                                            tertiaryColor = palette.secondary,
                                            onSelectStyle = { viewModel.setLyricsStyle(it) },
                                            onDismiss = ::pop,
                                            onPlayPause = { viewModel.playback.togglePlayPause() },
                                            onNext = { viewModel.playback.skipNext() },
                                            onPrevious = { viewModel.playback.skipPrevious() },
                                            onSeek = { viewModel.playback.seekTo(it) },
                                        )
                                    }
                                }
                            }
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 140.dp),
                        )
                    }
                }
            }
        }
    }
}
