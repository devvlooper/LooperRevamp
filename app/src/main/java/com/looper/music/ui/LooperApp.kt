package com.looper.music.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.looper.music.R
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.defaults.RepeatMode
import com.looper.music.core.motion.AppRoutes
import com.looper.music.core.motion.SubtleZoomSwap
import com.looper.music.core.navigation.CollectionType
import com.looper.music.core.navigation.RootTab
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperTheme
import com.looper.music.core.utils.Motion
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.appBackgroundMode
import com.looper.music.data.settings.appBlurStyle
import com.looper.music.data.settings.musicBarBlurSigma
import com.looper.music.data.settings.musicBarShouldBlur
import com.looper.music.data.settings.navbarBlurSigma
import com.looper.music.data.settings.navbarShouldBlur
import com.looper.music.platform.TouchHaptics
import com.looper.music.platform.showHapticSnackbar
import com.looper.music.ui.lyrics.AndroidLyricsScreen
import com.looper.music.ui.lyrics.LyricsStylePickerScreen
import com.looper.music.ui.player.ArtworkVisualizerType
import com.looper.music.ui.player.PlayerStylePickerScreen
import com.looper.music.ui.screens.EqualizerScreen
import com.looper.music.ui.screens.NowPlayingScreen
import com.looper.music.ui.screens.analyze.AnalyzeScreen
import com.looper.music.ui.screens.home.HomeScreen
import com.looper.music.ui.screens.library.AlbumsGrid
import com.looper.music.ui.screens.library.ArtistsGrid
import com.looper.music.ui.screens.library.CollectionDetailScreen
import com.looper.music.ui.screens.library.FoldersList
import com.looper.music.ui.screens.library.GenresGrid
import com.looper.music.ui.screens.library.LibraryScreen
import com.looper.music.ui.screens.library.PlaylistsScreen
import com.looper.music.ui.screens.library.SmartSongsView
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
import com.looper.music.ui.screens.settings.AccountView
import com.looper.music.ui.screens.settings.SettingsCategoryScreen
import com.looper.music.ui.screens.settings.SettingsRootScreen
import com.looper.music.ui.screens.songinfo.SongInfoScreen
import com.looper.music.ui.screens.songs.SongsScreen
import com.looper.music.ui.sheets.LocalSheetBackdropState
import com.looper.music.ui.sheets.SheetBackdropState
import com.looper.music.ui.shell.AndroidShell
import com.looper.music.ui.shell.isCompactShellHeight
import com.looper.music.ui.shell.musicBarHeight
import com.looper.music.ui.shell.musicbar.MiniPlayerData
import com.looper.music.ui.shell.musicbar.rememberFluidPlayerState
import com.looper.music.ui.shell.navbarHeight
import com.looper.music.ui.welcome.WelcomeBypassed
import com.looper.music.ui.welcome.WelcomeEntryPoint
import com.looper.music.ui.welcome.WelcomeScreen
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch
import java.io.File

private sealed interface PushRoute {
    data object Search : PushRoute
    data class CollectionDetail(val type: CollectionType, val idOrName: String) : PushRoute
    data object Favorites : PushRoute
    data object Albums : PushRoute
    data object Artists : PushRoute
    data object Genres : PushRoute
    data object Folders : PushRoute
    data object RecentlyPlayed : PushRoute
    data object Downloads : PushRoute
    data object Playlists : PushRoute
    data object Queue : PushRoute
    data class SongInfo(val song: SongEntity) : PushRoute
    data object Equalizer : PushRoute
    data object Analyze : PushRoute
    data object SettingsRoot : PushRoute
    data class SettingsCategory(val categoryId: String, val categoryTitle: String) : PushRoute
    data object AccountView : PushRoute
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
    data object RootTabs : AppScreenDest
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
    is PushRoute.SongInfo -> true
    else -> false
}

private val TabFadeOutEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

/**
 * Keeps root tabs mounted across switches and runs the 300ms Material fade-through
 * (`outgoing 1->0` over first 30%, `incoming 0->1` + `0.96->1.0` scale over last 70%).
 */
@Composable
private fun RootTabFadeStack(
    activeTab: RootTab,
    classicNavbar: Boolean,
    reducedMotion: Boolean,
    tabContent: @Composable (RootTab) -> Unit,
) {
    val visibleTabs = remember(classicNavbar) {
        if (classicNavbar) {
            listOf(RootTab.Home, RootTab.Songs, RootTab.Library)
        } else {
            listOf(RootTab.Home, RootTab.Search, RootTab.Songs, RootTab.Library)
        }
    }
    var currentTab by remember { mutableStateOf(activeTab) }
    var previousTab by remember { mutableStateOf<RootTab?>(null) }
    val fadeAnim = remember { Animatable(1f) }

    LaunchedEffect(activeTab) {
        if (activeTab != currentTab) {
            previousTab = currentTab
            currentTab = activeTab
            fadeAnim.snapTo(0f)
            fadeAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (reducedMotion) 100 else AppDurations.medium2,
                ),
            )
            previousTab = null
        }
    }

    val t = fadeAnim.value
    Box(modifier = Modifier.fillMaxSize()) {
        visibleTabs.forEach { tab ->
            key(tab) {
                val isCurrent = tab == currentTab
                val isPrevious = tab == previousTab
                val participates = isCurrent || isPrevious

                val opacity = when {
                    isCurrent -> {
                        if (t <= 0.3f) 0f
                        else {
                            val local = ((t - 0.3f) / 0.7f).coerceIn(0f, 1f)
                            AppCurves.emphasized.transform(local)
                        }
                    }
                    isPrevious -> {
                        if (t >= 0.3f) 0f
                        else {
                            val local = (t / 0.3f).coerceIn(0f, 1f)
                            1f - TabFadeOutEasing.transform(local)
                        }
                    }
                    else -> 0f
                }
                val scale = if (isCurrent && !reducedMotion) {
                    if (t <= 0.3f) 0.96f
                    else {
                        val local = ((t - 0.3f) / 0.7f).coerceIn(0f, 1f)
                        0.96f + 0.04f * AppCurves.emphasized.transform(local)
                    }
                } else {
                    1f
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (isCurrent) 2f else if (isPrevious) 1f else 0f)
                        .then(
                            if (!participates) {
                                Modifier.layout { _, _ -> layout(0, 0) {} }
                            } else {
                                Modifier
                            },
                        )
                        .graphicsLayer {
                            alpha = opacity
                            scaleX = scale
                            scaleY = scale
                        }
                        .drawWithContent {
                            if (participates && opacity > 0.001f) drawContent()
                        },
                ) {
                    tabContent(tab)
                }
            }
        }
    }
}

@Composable
fun LooperApp(
    viewModel: MainViewModel,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val sheetBackdropState = remember { SheetBackdropState() }

    val settings by viewModel.settings.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()
    val songs by viewModel.songs.collectAsState()
    val favoriteSongs by viewModel.favoriteSongs.collectAsState()
    val recentSongs by viewModel.recentSongs.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val analyzeSnapshot by viewModel.analyzeSnapshot.collectAsState()
    val palette by viewModel.artworkPalette.collectAsState()
    val audioInfo by viewModel.audioSystemInfo.collectAsState()
    val dspConfig by viewModel.dspConfig.collectAsState()
    val autoEqResults by viewModel.autoEqResults.collectAsState()
    val selectedAutoEqName by viewModel.selectedAutoEqName.collectAsState()
    val latestRelease by viewModel.latestRelease.collectAsState()
    val onlineError by viewModel.onlineError.collectAsState()

    SideEffect {
        TouchHaptics.enabled = !settings.disableHaptics
        TouchHaptics.strength = settings.hapticStrength
    }

    LaunchedEffect(playbackState.errorMessage) {
        val msg = playbackState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showHapticSnackbar(
                context = context,
                message = msg,
                haptic = TouchHaptics::warning,
                view = view,
            )
            viewModel.clearPlaybackError()
        }
    }

    LaunchedEffect(onlineError) {
        val msg = onlineError
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showHapticSnackbar(
                context = context,
                message = msg,
                haptic = TouchHaptics::warning,
                view = view,
            )
            viewModel.clearOnlineError()
        }
    }

    val forceWelcomeHandle = remember(context.applicationContext) {
        runCatching {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                WelcomeEntryPoint::class.java,
            ).forceWelcome()
        }.getOrNull()
    }
    val forceWelcomeActive = forceWelcomeHandle?.state?.collectAsState()?.value ?: false
    val showWelcome = !WelcomeBypassed.evaluate(
        forceWelcome = forceWelcomeActive,
        welcomeCompleted = settings.welcomeCompleted,
        onlineEnabled = settings.onlineEnabled,
        libraryFolders = settings.libraryFolders,
        songs = songs,
    )
    var playHomeReveal by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableStateOf(RootTab.Home) }
    val tabHistory = remember { mutableStateListOf<RootTab>() }
    val backStack = remember { mutableStateListOf<PushRoute>() }
    var isPopTransition by remember { mutableStateOf(false) }
    val fluidState = rememberFluidPlayerState()
    var isClassicPlayerExpanded by remember { mutableStateOf(false) }
    var activeSelectionOrReorderCancel by remember { mutableStateOf<(() -> Unit)?>(null) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    val unknownLabel = stringResource(R.string.unknown)
    val pressBackExitLabel = stringResource(R.string.pressBackExit)

    fun selectTab(tab: RootTab) {
        isPopTransition = false
        if (tab == RootTab.Home) {
            tabHistory.clear()
            selectedTab = RootTab.Home
        } else if (tab != selectedTab) {
            tabHistory.removeAll { it == tab }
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
    LaunchedEffect(currentSong?.id) {
        if (currentSong == null) {
            isClassicPlayerExpanded = false
        }
    }

    val miniPlayerData = remember(
        currentSong?.id,
        currentSong?.title,
        currentSong?.artist,
        currentSong?.artPath,
        playbackState.isPlaying,
        playbackState.isBuffering,
        playbackState.positionMs,
        playbackState.durationMs,
        palette.primary,
        unknownLabel,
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
                artist = song.artist?.takeIf { it.isNotBlank() } ?: unknownLabel,
                artworkModel = artModel,
                isPlaying = playbackState.isPlaying,
                isBuffering = playbackState.isBuffering,
                progress = progress,
                primaryColor = palette.primary,
            )
        }
    }

    val hasNext = playbackState.repeatMode == RepeatMode.All ||
        (playbackState.currentIndex >= 0 && playbackState.currentIndex < playbackState.queue.lastIndex)
    val hasPrev = playbackState.repeatMode == RepeatMode.All ||
        playbackState.currentIndex > 0

    LooperTheme(
        accentColor = if (settings.enableDynamicTheming) palette.primary else AppColors.Lime,
        tertiaryColor = if (settings.enableDynamicTheming) palette.secondary else AppColors.Sand,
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
                            viewModel.setOnlineEnabled(true)
                        },
                        onComplete = {
                            viewModel.completeWelcome()
                            viewModel.refreshOnlineFeed(force = true)
                            playHomeReveal = true
                        },
                    )
                } else {
                    val reducedMotion = Motion.reducedOf()
                    val isAtRoot = backStack.isEmpty()
                    val currentDest: AppScreenDest = backStack.lastOrNull()?.let { route ->
                        AppScreenDest.Push(route = route, depth = backStack.size)
                    } ?: AppScreenDest.RootTabs

                    BackHandler {
                        when {
                            settings.enableSlideGesture && fluidState.expandProgress.value > 0.01f -> {
                                lastBackPressMs = 0L
                                fluidState.bumpCollapseTrigger()
                            }
                            !settings.enableSlideGesture && isClassicPlayerExpanded -> {
                                lastBackPressMs = 0L
                                isClassicPlayerExpanded = false
                            }
                            activeSelectionOrReorderCancel != null -> {
                                activeSelectionOrReorderCancel?.invoke()
                                activeSelectionOrReorderCancel = null
                            }
                            backStack.isNotEmpty() -> {
                                pop()
                            }
                            tabHistory.isNotEmpty() -> {
                                isPopTransition = true
                                selectedTab = tabHistory.removeAt(tabHistory.lastIndex)
                            }
                            selectedTab != RootTab.Home -> {
                                isPopTransition = true
                                selectedTab = RootTab.Home
                            }
                            else -> {
                                val now = System.currentTimeMillis()
                                if (now - lastBackPressMs <= 2000L) {
                                    (context as? Activity)?.finish()
                                } else {
                                    lastBackPressMs = now
                                    scope.launch {
                                        snackbarHostState.showHapticSnackbar(
                                            context = context,
                                            message = pressBackExitLabel,
                                            haptic = TouchHaptics::tick,
                                            view = view,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val compact = isCompactShellHeight()
                    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val navH = navbarHeight(settings.navbarStyle, compact) + navBottomInset
                    val barH = if (compact && !settings.enableSlideGesture) {
                        56.dp
                    } else {
                        musicBarHeight(settings.musicBarStyle, compact)
                    }
                    val barsTop = if (miniPlayerData != null) {
                        (if (isAtRoot) navH + 4.dp else 16.dp + navBottomInset) + barH
                    } else {
                        if (isAtRoot) navH else navBottomInset
                    }
                    val snackbarBottomPadding = (barsTop + 10.dp).coerceAtLeast(navBottomInset + 16.dp)

                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidShell(
                            selectedTab = selectedTab,
                            onSelectTab = ::selectTab,
                            isAtRoot = isAtRoot,
                            navbarStyle = settings.navbarStyle,
                            musicBarStyle = settings.musicBarStyle,
                            blurEnabled = settings.navbarShouldBlur,
                            musicBarShouldBlur = settings.musicBarShouldBlur,
                            frostedMusicBar = settings.frostedMusicBar,
                            navbarBlurIntensity = settings.navbarBlurSigma,
                            musicBarBlurIntensity = settings.musicBarBlurSigma,
                            enableSlideGesture = settings.enableSlideGesture,
                            backgroundMode = settings.appBackgroundMode,
                            blurStyle = settings.appBlurStyle,
                            enableDynamicTheming = settings.enableDynamicTheming,
                            keepBackgroundGradient = settings.keepBackgroundGradient,
                            animateBackgroundGradient = settings.animateBackgroundGradient,
                            homeDarkness = settings.homeDarkness,
                            songsDarkness = settings.songsDarkness,
                            libraryDarkness = settings.libraryDarkness,
                            musicDarkness = settings.musicDarkness,
                            secondaryColor = palette.secondary,
                            playHomeReveal = playHomeReveal,
                            sheetProgress = sheetBackdropState.progress,
                            miniPlayerData = miniPlayerData,
                            fluidState = fluidState,
                            hasNext = hasNext,
                            hasPrev = hasPrev,
                            isClassicPlayerExpanded = isClassicPlayerExpanded,
                            onOpenClassicExpanded = { isClassicPlayerExpanded = true },
                            onDismissClassicExpanded = { isClassicPlayerExpanded = false },
                            onDismissMiniBar = { viewModel.playback.clearQueue() },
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
                                    onDismiss = {
                                        if (settings.enableSlideGesture) {
                                            fluidState.bumpCollapseTrigger()
                                        } else {
                                            isClassicPlayerExpanded = false
                                        }
                                    },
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
                                    visualizerType = ArtworkVisualizerType.entries.getOrElse(
                                        settings.artworkVisualizerType,
                                    ) { ArtworkVisualizerType.NONE },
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
                                        destInitial is AppScreenDest.RootTabs && destTarget is AppScreenDest.RootTabs -> {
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
                                    is AppScreenDest.RootTabs -> {
                                        RootTabFadeStack(
                                            activeTab = selectedTab,
                                            classicNavbar = settings.navbarStyle == NavbarStyle.Classic,
                                            reducedMotion = reducedMotion,
                                        ) { tab ->
                                            when (tab) {
                                                RootTab.Home -> HomeScreen(
                                                    viewModel = viewModel,
                                                    onOpenSearch = ::openSearch,
                                                    onOpenSettings = { push(PushRoute.SettingsRoot) },
                                                    onOpenAccount = { push(PushRoute.AccountView) },
                                                    onOpenSongsTab = { selectTab(RootTab.Songs) },
                                                    onOpenAnalyze = { push(PushRoute.Analyze) },
                                                    onOpenCollection = { type, id ->
                                                        push(PushRoute.CollectionDetail(type, id))
                                                    },
                                                    onOpenPlaylists = { push(PushRoute.Playlists) },
                                                    onOpenAlbums = { push(PushRoute.Albums) },
                                                    onOpenArtists = { push(PushRoute.Artists) },
                                                    onOpenGenres = { push(PushRoute.Genres) },
                                                    onOpenHistory = { push(PushRoute.RecentlyPlayed) },
                                                    onOpenOnlineSettings = {
                                                        push(
                                                            PushRoute.SettingsCategory(
                                                                categoryId = "online",
                                                                categoryTitle = context.getString(R.string.catNetwork),
                                                            ),
                                                        )
                                                    },
                                                    onOpenOnlineViewAll = { shelf ->
                                                        val items = shelf.songs.map { s ->
                                                            OnlineShelfItemUi(
                                                                id = s.videoId,
                                                                title = s.title,
                                                                subtitle = s.artist.orEmpty(),
                                                                artworkUrl = s.thumbnail,
                                                            )
                                                        } + shelf.collections.map { c ->
                                                            OnlineShelfItemUi(
                                                                id = c.browseId,
                                                                title = c.title,
                                                                subtitle = c.subtitle.orEmpty(),
                                                                artworkUrl = c.thumbnail,
                                                            )
                                                        }
                                                        push(PushRoute.OnlineViewAll(title = shelf.title, items = items))
                                                    },
                                                    onReorderActiveChanged = { cancel ->
                                                        activeSelectionOrReorderCancel = cancel
                                                    },
                                                    snackbarHostState = snackbarHostState,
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
                                                    onOpenSettings = { push(PushRoute.AccountView) },
                                                    onOpenArtist = { artist ->
                                                        push(PushRoute.CollectionDetail(CollectionType.ARTIST, artist))
                                                    },
                                                    onOpenSongInfo = { song ->
                                                        push(PushRoute.SongInfo(song))
                                                    },
                                                    onOpenEqualizer = {
                                                        push(PushRoute.Equalizer)
                                                    },
                                                )
                                                RootTab.Library -> LibraryScreen(
                                                    viewModel = viewModel,
                                                    onOpenSearch = ::openSearch,
                                                    onOpenSettings = { push(PushRoute.AccountView) },
                                                    onOpenCollection = { type, id ->
                                                        push(PushRoute.CollectionDetail(type, id))
                                                    },
                                                )
                                            }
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

                                        PushRoute.Favorites -> SmartSongsView(
                                            title = stringResource(R.string.favorites),
                                            songs = favoriteSongs,
                                            currentSongId = currentSong?.id,
                                            isPlaying = playbackState.isPlaying,
                                            onSongClick = { viewModel.playSong(it, favoriteSongs) },
                                            onFavoriteClick = { viewModel.toggleFavorite(it) },
                                            onBack = ::pop,
                                        )

                                        PushRoute.RecentlyPlayed -> SmartSongsView(
                                            title = stringResource(R.string.recentlyPlayed),
                                            songs = recentSongs,
                                            currentSongId = currentSong?.id,
                                            isPlaying = playbackState.isPlaying,
                                            onSongClick = { viewModel.playSong(it, recentSongs) },
                                            onFavoriteClick = { viewModel.toggleFavorite(it) },
                                            onBack = ::pop,
                                        )

                                        PushRoute.Downloads -> SmartSongsView(
                                            title = "Downloads",
                                            songs = emptyList(),
                                            currentSongId = currentSong?.id,
                                            isPlaying = playbackState.isPlaying,
                                            onSongClick = { viewModel.playSong(it) },
                                            onFavoriteClick = { viewModel.toggleFavorite(it) },
                                            onBack = ::pop,
                                        )

                                        PushRoute.Queue -> SmartSongsView(
                                            title = stringResource(R.string.queue),
                                            songs = playbackState.queue,
                                            currentSongId = currentSong?.id,
                                            isPlaying = playbackState.isPlaying,
                                            onSongClick = { song ->
                                                val idx = playbackState.queue.indexOfFirst { it.id == song.id }
                                                if (idx >= 0) viewModel.playback.playQueue(playbackState.queue, idx)
                                            },
                                            onFavoriteClick = { viewModel.toggleFavorite(it) },
                                            onBack = ::pop,
                                        )

                                        PushRoute.Playlists -> PlaylistsScreen(
                                            playlists = playlists,
                                            songsById = remember(songs) { songs.associateBy { it.id } },
                                            onPlaylistClick = { playlist ->
                                                push(PushRoute.CollectionDetail(CollectionType.PLAYLIST, playlist.id.toString()))
                                            },
                                            onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                                            onBack = ::pop,
                                        )

                                        PushRoute.Albums -> AlbumsGrid(
                                            albums = albums,
                                            onAlbumClick = { album ->
                                                push(PushRoute.CollectionDetail(CollectionType.ALBUM, album.name))
                                            },
                                            onBack = ::pop,
                                        )

                                        PushRoute.Artists -> ArtistsGrid(
                                            artists = artists,
                                            onArtistClick = { artist ->
                                                push(PushRoute.CollectionDetail(CollectionType.ARTIST, artist.name))
                                            },
                                            onBack = ::pop,
                                        )

                                        PushRoute.Genres -> {
                                            val genres = remember(songs) {
                                                songs.groupBy { it.genre?.takeIf { g -> g.isNotBlank() } ?: "Other" }
                                                    .entries
                                                    .sortedByDescending { it.value.size }
                                                    .map { it.key to it.value }
                                            }
                                            GenresGrid(
                                                genres = genres,
                                                onGenreClick = { genre ->
                                                    push(PushRoute.CollectionDetail(CollectionType.GENRE, genre))
                                                },
                                                onBack = ::pop,
                                            )
                                        }

                                        PushRoute.Folders -> FoldersList(
                                            songs = songs,
                                            onFolderClick = { folder ->
                                                push(PushRoute.CollectionDetail(CollectionType.FOLDER, folder))
                                            },
                                            onBack = ::pop,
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
                                            onOpenCategory = { id, title ->
                                                push(PushRoute.SettingsCategory(id, title))
                                            },
                                            viewModel = viewModel,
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
                                            onOpenPlayerStylePicker = { push(PushRoute.PlayerStylePicker) },
                                            onOpenLyricsStylePicker = { push(PushRoute.LyricsStylePicker) },
                                            viewModel = viewModel,
                                        )

                                        PushRoute.AccountView -> AccountView(
                                            displayName = settings.userName,
                                            photoPath = settings.userPhotoPath,
                                            todayListenedMs = 0L,
                                            onBack = ::pop,
                                            onDisplayNameChange = { name ->
                                                viewModel.updateSettings { updateUserName(name) }
                                            },
                                            onOpenAnalyze = { push(PushRoute.Analyze) },
                                            onOpenAbout = {
                                                push(
                                                    PushRoute.SettingsCategory(
                                                        categoryId = "about",
                                                        categoryTitle = context.getString(R.string.catAbout),
                                                    ),
                                                )
                                            },
                                            onOpenSettings = { push(PushRoute.SettingsRoot) },
                                            onOpenAccountSettings = { push(PushRoute.AccountSettings) },
                                        )

                                        PushRoute.AccountSettings -> AccountSettingsScreen(
                                            displayName = settings.userName,
                                            avatarId = settings.selectedAvatarAsset,
                                            avatarDynamicColor = settings.avatarDynamicColor,
                                            headerProfilePhoto = settings.showHeaderProfilePhoto,
                                            onBack = ::pop,
                                            onDisplayNameChange = { name ->
                                                viewModel.updateSettings { updateUserName(name) }
                                            },
                                            onAvatarChange = { avatar ->
                                                viewModel.updateSettings { updateSelectedAvatarAsset(avatar) }
                                            },
                                            onAvatarDynamicColorChange = { enabled ->
                                                viewModel.updateSettings { updateAvatarDynamicColor(enabled) }
                                            },
                                            onHeaderProfilePhotoChange = { show ->
                                                viewModel.updateSettings { updateShowHeaderProfilePhoto(show) }
                                            },
                                            onOpenAccountManagement = { push(PushRoute.AccountManagement) },
                                        )

                                        is PushRoute.OnlineCollection -> OnlineCollectionScreen(
                                            title = topRoute.title,
                                            subtitle = topRoute.subtitle,
                                            tracks = topRoute.tracks,
                                            onBack = ::pop,
                                            onPlayAll = {
                                                val list = topRoute.tracks.map {
                                                    com.looper.music.features.online.OnlineSong(
                                                        videoId = it.id,
                                                        title = it.title,
                                                        artist = it.subtitle,
                                                        thumbnail = it.artworkUrl,
                                                    )
                                                }
                                                list.firstOrNull()?.let { first -> viewModel.playOnlineSong(first, list) }
                                            },
                                            onDownloadAll = {},
                                            onTrackClick = { item ->
                                                val list = topRoute.tracks.map {
                                                    com.looper.music.features.online.OnlineSong(
                                                        videoId = it.id,
                                                        title = it.title,
                                                        artist = it.subtitle,
                                                        thumbnail = it.artworkUrl,
                                                    )
                                                }
                                                val target = list.firstOrNull { it.videoId == item.id }
                                                if (target != null) viewModel.playOnlineSong(target, list)
                                            },
                                            onPlayNext = { item ->
                                                val song = com.looper.music.features.online.OnlineSong(
                                                    videoId = item.id,
                                                    title = item.title,
                                                    artist = item.subtitle,
                                                    thumbnail = item.artworkUrl,
                                                ).toSongEntity()
                                                viewModel.playback.addNext(song)
                                            },
                                            onAddToQueue = { item ->
                                                val song = com.looper.music.features.online.OnlineSong(
                                                    videoId = item.id,
                                                    title = item.title,
                                                    artist = item.subtitle,
                                                    thumbnail = item.artworkUrl,
                                                ).toSongEntity()
                                                viewModel.playback.addToQueue(song)
                                            },
                                        )

                                        is PushRoute.OnlineViewAll -> OnlineViewAllScreen(
                                            title = topRoute.title,
                                            items = topRoute.items,
                                            onBack = ::pop,
                                            onItemClick = { item ->
                                                val list = topRoute.items.map {
                                                    com.looper.music.features.online.OnlineSong(
                                                        videoId = it.id,
                                                        title = it.title,
                                                        artist = it.subtitle,
                                                        thumbnail = it.artworkUrl,
                                                    )
                                                }
                                                val target = list.firstOrNull { it.videoId == item.id }
                                                if (target != null) viewModel.playOnlineSong(target, list)
                                            },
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
                                .padding(
                                    start = AppSpacing.s16,
                                    end = AppSpacing.s16,
                                    bottom = snackbarBottomPadding,
                                ),
                        )
                    }
                }
            }
        }
    }
}
