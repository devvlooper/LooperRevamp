package com.looper.music.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.looper.music.core.defaults.AppBackgroundMode
import com.looper.music.core.defaults.AppBlurStyle
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.motion.intervalEasing
import com.looper.music.core.navigation.RootTab
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.utils.Motion
import com.looper.music.ui.shaders.DitheredPlayerGradientBackground
import com.looper.music.ui.shell.musicbar.FluidMusicBar
import com.looper.music.ui.shell.musicbar.FluidPlayerState
import com.looper.music.ui.shell.musicbar.MiniPlayerData
import com.looper.music.ui.shell.musicbar.kFluidHandoff
import com.looper.music.ui.shell.musicbar.rememberFluidPlayerState
import com.looper.music.ui.welcome.HomeReveal
import kotlin.math.roundToInt

/**
 * Main Android shell (`android_main_screen.dart`):
 * - [HomeReveal] entrance after setup
 * - [RecedingPage] scaling when sheets open or Fluid Player expands
 * - Global [BlurredBackgroundArt] / gradient background with animated per-tab darkness
 * - Under-player freeze (hidden without unmounting so scroll positions survive)
 * - Shell bottom fade scrim
 * - Animated [LooperNavbar] (all 5 styles) & [FluidMusicBar] (all 4 styles + classic fallback)
 */
@Composable
fun AndroidMainScreen(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    isAtRoot: Boolean = true,
    navbarStyle: NavbarStyle = NavbarStyle.Premium,
    musicBarStyle: MusicBarStyle = MusicBarStyle.Pill,
    blurEnabled: Boolean = true,
    musicBarShouldBlur: Boolean = true,
    frostedMusicBar: Boolean = true,
    navbarBlurIntensity: Float = kNavbarBlurIntensity,
    musicBarBlurIntensity: Float = AppDefaults.MUSIC_BAR_BLUR_INTENSITY,
    enableSlideGesture: Boolean = true,
    backgroundMode: AppBackgroundMode = AppBackgroundMode.Blur,
    blurStyle: AppBlurStyle = AppBlurStyle.Classic,
    enableDynamicTheming: Boolean = true,
    keepBackgroundGradient: Boolean = true,
    animateBackgroundGradient: Boolean = false,
    homeDarkness: Float = AppDefaults.HOME_DARKNESS,
    songsDarkness: Float = AppDefaults.SONGS_DARKNESS,
    libraryDarkness: Float = AppDefaults.LIBRARY_DARKNESS,
    musicDarkness: Float = AppDefaults.MUSIC_DARKNESS,
    secondaryColor: Color = MaterialTheme.colorScheme.secondary,
    playHomeReveal: Boolean = false,
    sheetProgress: Float = 0f,
    hideMusicBar: Boolean = false,
    miniPlayerData: MiniPlayerData? = null,
    fluidState: FluidPlayerState = rememberFluidPlayerState(),
    hasNext: Boolean = true,
    hasPrev: Boolean = true,
    isClassicPlayerExpanded: Boolean = false,
    onOpenClassicExpanded: () -> Unit = {},
    onDismissClassicExpanded: () -> Unit = {},
    onDismissMiniBar: () -> Unit = {},
    onPlayPause: () -> Unit = {},
    onNext: () -> Unit = {},
    onPrevious: () -> Unit = {},
    expandedPlayerContent: @Composable (progress: Float) -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AndroidShell(
        selectedTab = selectedTab,
        onSelectTab = onSelectTab,
        isAtRoot = isAtRoot,
        navbarStyle = navbarStyle,
        musicBarStyle = musicBarStyle,
        blurEnabled = blurEnabled,
        musicBarShouldBlur = musicBarShouldBlur,
        frostedMusicBar = frostedMusicBar,
        navbarBlurIntensity = navbarBlurIntensity,
        musicBarBlurIntensity = musicBarBlurIntensity,
        enableSlideGesture = enableSlideGesture,
        backgroundMode = backgroundMode,
        blurStyle = blurStyle,
        enableDynamicTheming = enableDynamicTheming,
        keepBackgroundGradient = keepBackgroundGradient,
        animateBackgroundGradient = animateBackgroundGradient,
        homeDarkness = homeDarkness,
        songsDarkness = songsDarkness,
        libraryDarkness = libraryDarkness,
        musicDarkness = musicDarkness,
        secondaryColor = secondaryColor,
        playHomeReveal = playHomeReveal,
        sheetProgress = sheetProgress,
        hideMusicBar = hideMusicBar,
        miniPlayerData = miniPlayerData,
        fluidState = fluidState,
        hasNext = hasNext,
        hasPrev = hasPrev,
        isClassicPlayerExpanded = isClassicPlayerExpanded,
        onOpenClassicExpanded = onOpenClassicExpanded,
        onDismissClassicExpanded = onDismissClassicExpanded,
        onDismissMiniBar = onDismissMiniBar,
        onPlayPause = onPlayPause,
        onNext = onNext,
        onPrevious = onPrevious,
        expandedPlayerContent = expandedPlayerContent,
        modifier = modifier,
        content = content,
    )
}

@Composable
fun AndroidShell(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    isAtRoot: Boolean = true,
    navbarStyle: NavbarStyle = NavbarStyle.Premium,
    musicBarStyle: MusicBarStyle = MusicBarStyle.Pill,
    blurEnabled: Boolean = true,
    musicBarShouldBlur: Boolean = true,
    frostedMusicBar: Boolean = true,
    navbarBlurIntensity: Float = kNavbarBlurIntensity,
    musicBarBlurIntensity: Float = AppDefaults.MUSIC_BAR_BLUR_INTENSITY,
    enableSlideGesture: Boolean = true,
    backgroundMode: AppBackgroundMode = AppBackgroundMode.Blur,
    blurStyle: AppBlurStyle = AppBlurStyle.Classic,
    enableDynamicTheming: Boolean = true,
    keepBackgroundGradient: Boolean = true,
    animateBackgroundGradient: Boolean = false,
    homeDarkness: Float = AppDefaults.HOME_DARKNESS,
    songsDarkness: Float = AppDefaults.SONGS_DARKNESS,
    libraryDarkness: Float = AppDefaults.LIBRARY_DARKNESS,
    musicDarkness: Float = AppDefaults.MUSIC_DARKNESS,
    secondaryColor: Color = MaterialTheme.colorScheme.secondary,
    playHomeReveal: Boolean = false,
    sheetProgress: Float = 0f,
    hideMusicBar: Boolean = false,
    miniPlayerData: MiniPlayerData? = null,
    fluidState: FluidPlayerState = rememberFluidPlayerState(),
    hasNext: Boolean = true,
    hasPrev: Boolean = true,
    isClassicPlayerExpanded: Boolean = false,
    onOpenClassicExpanded: () -> Unit = {},
    onDismissClassicExpanded: () -> Unit = {},
    onDismissMiniBar: () -> Unit = {},
    onPlayPause: () -> Unit = {},
    onNext: () -> Unit = {},
    onPrevious: () -> Unit = {},
    expandedPlayerContent: @Composable (progress: Float) -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val compact = isCompactShellHeight()
    val density = LocalDensity.current
    val reducedMotion = Motion.reducedOf()
    val p = fluidState.clampedProgress
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val navbarContentH = navbarHeight(navbarStyle, compact)
    val totalNavbarH = navbarContentH + navBottomInset

    val restingBottom = if (isAtRoot) {
        totalNavbarH + 4.dp
    } else {
        16.dp + navBottomInset
    }
    val classicAnimatedBottom = animateDpAsState(
        targetValue = if (imeVisible) (-150).dp else restingBottom,
        animationSpec = tween(AppDurations.medium2, easing = AppCurves.inOut),
        label = "classicBarBottom",
    )

    HomeReveal(play = playHomeReveal, modifier = modifier) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Underlying page wrapped in RecedingPage (reacts to sheets and fluid player).
            RecedingPage(
                sheetProgress = sheetProgress,
                expandDepth = if (enableSlideGesture) p else 0f,
            ) {
                val coveredByFluid = enableSlideGesture && p >= kFluidHandoff
                Box(modifier = Modifier.fillMaxSize()) {
                    // Dynamic background + tab content hidden (not unmounted) when covered by Fluid Player.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                if (!coveredByFluid) drawContent()
                            }
                            .pointerInput(coveredByFluid) {
                                if (coveredByFluid) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent(PointerEventPass.Initial)
                                                .changes.forEach { it.consume() }
                                        }
                                    }
                                }
                            },
                    ) {
                        BlurredBackgroundArt(
                            artworkModel = miniPlayerData?.artworkModel,
                            activeTab = selectedTab,
                            backgroundMode = backgroundMode,
                            blurStyle = blurStyle,
                            enableDynamicTheming = enableDynamicTheming,
                            keepBackgroundGradient = keepBackgroundGradient,
                            animateBackgroundGradient = animateBackgroundGradient,
                            homeDarkness = homeDarkness,
                            songsDarkness = songsDarkness,
                            libraryDarkness = libraryDarkness,
                            secondaryColor = secondaryColor,
                        )

                        Box(modifier = Modifier.fillMaxSize()) {
                            content()
                        }
                    }

                    // Shell bottom fade scrim
                    val showScrim = isAtRoot || (miniPlayerData != null && musicBarStyle == MusicBarStyle.Bare)
                    val scrimAlpha = animateFloatAsState(
                        targetValue = if (showScrim && !coveredByFluid) 1f else 0f,
                        animationSpec = tween(AppDurations.medium1, easing = AppCurves.inOut),
                        label = "shellScrimAlpha",
                    )
                    val scrimH = shellBottomScrimHeight(navbarStyle, musicBarStyle, compact) + navBottomInset
                    if (scrimAlpha.value > 0.005f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(scrimH)
                                .graphicsLayer { alpha = scrimAlpha.value }
                                .background(
                                    if (navbarStyle == NavbarStyle.Classic) {
                                        Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            0.35f to Color.Black.copy(alpha = 0.45f),
                                            0.70f to Color.Black.copy(alpha = 0.80f),
                                            1f to Color.Black,
                                        )
                                    } else {
                                        val stop = if (musicBarStyle == MusicBarStyle.Bare) 0.50f else 0.61f
                                        Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            stop to Color.Black.copy(alpha = 0.95f),
                                            1f to Color.Black.copy(alpha = 0.95f),
                                        )
                                    },
                                ),
                        )
                    }
                }
            }

            // 2. Navbar slot: slides off-screen when pushed or IME is visible, fades with Fluid drag.
            val navVisible = isAtRoot && !imeVisible
            val navAlpha = animateFloatAsState(
                targetValue = if (navVisible) 1f else 0f,
                animationSpec = tween(AppDurations.medium2, easing = AppCurves.inOut),
                label = "navbarSlotAlpha",
            )
            val navSlideFraction = animateFloatAsState(
                targetValue = if (isAtRoot) 0f else 1.2f,
                animationSpec = tween(AppDurations.medium2, easing = AppCurves.inOut),
                label = "navbarSlotSlide",
            )
            val fluidNavFade = if (enableSlideGesture) (1f - p * 3f).coerceIn(0f, 1f) else 1f
            val fluidNavDropPx = if (enableSlideGesture) with(density) { (p * 110f).dp.toPx() } else 0f
            val totalNavHeightPx = with(density) { totalNavbarH.toPx() }
            val imeHiddenPx = if (imeVisible) with(density) { 150.dp.toPx() } else 0f

            if (navAlpha.value * fluidNavFade > 0.005f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = navAlpha.value * fluidNavFade
                            translationY = (navSlideFraction.value * totalNavHeightPx) + fluidNavDropPx + imeHiddenPx
                        }
                        .pointerInput(navVisible, enableSlideGesture, p) {
                            if (!navVisible || (enableSlideGesture && p > 0.01f)) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent(PointerEventPass.Initial)
                                    }
                                }
                            }
                        },
                ) {
                    LooperNavbar(
                        style = navbarStyle,
                        selectedTab = selectedTab,
                        onSelectTab = onSelectTab,
                        blurEnabled = blurEnabled,
                        blurSigma = navbarBlurIntensity,
                    )
                }
            }

            // 3. Music bar (Fluid Player overlay or Classic mini-bar).
            if (miniPlayerData != null && !hideMusicBar) {
                val barVisibleAlpha = if (imeVisible) 0f else 1f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = barVisibleAlpha }
                        .drawWithContent {
                            if (!imeVisible) drawContent()
                        },
                ) {
                    val primary = MaterialTheme.colorScheme.primary
                    FluidMusicBar(
                        style = musicBarStyle,
                        data = miniPlayerData,
                        fluidState = fluidState,
                        enableSlideGesture = enableSlideGesture,
                        frostedMusicBar = frostedMusicBar,
                        musicBarShouldBlur = musicBarShouldBlur,
                        enableDynamicTheming = enableDynamicTheming,
                        musicBarBlurIntensity = musicBarBlurIntensity,
                        restingBottom = if (enableSlideGesture) restingBottom else classicAnimatedBottom.value,
                        hasNext = hasNext,
                        hasPrev = hasPrev,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onDismissMiniBar = onDismissMiniBar,
                        onOpenClassicExpanded = onOpenClassicExpanded,
                        expandedBackground = {
                            val showArtBg = (enableDynamicTheming || backgroundMode == AppBackgroundMode.Blur) &&
                                miniPlayerData.artworkModel != null
                            if (showArtBg) {
                                BlurredBackgroundArt(
                                    artworkModel = miniPlayerData.artworkModel,
                                    activeTab = selectedTab,
                                    backgroundMode = AppBackgroundMode.Blur,
                                    blurStyle = blurStyle,
                                    enableDynamicTheming = true,
                                    keepBackgroundGradient = true,
                                    homeDarkness = musicDarkness,
                                    songsDarkness = musicDarkness,
                                    libraryDarkness = musicDarkness,
                                    crossfade = true,
                                    motion = false,
                                )
                            } else {
                                DitheredPlayerGradientBackground(
                                    primaryColor = primary,
                                    secondaryColor = secondaryColor,
                                    darkness = musicDarkness,
                                    animate = true,
                                )
                            }
                        },
                        expandedContent = expandedPlayerContent,
                    )
                }
            }

            // 4. Classic mode expanded player route (`enableSlideGesture == false`).
            if (!enableSlideGesture) {
                val enterFadeEasing = intervalEasing(0f, 0.5f, AppCurves.emphasized)
                val exitFadeEasing = intervalEasing(0f, 0.5f, AppCurves.emphasizedExit)
                AnimatedVisibility(
                    visible = isClassicPlayerExpanded && miniPlayerData != null,
                    enter = if (reducedMotion) {
                        fadeIn(tween(AppDurations.medium4, easing = enterFadeEasing))
                    } else {
                        fadeIn(tween(AppDurations.medium4, easing = enterFadeEasing)) +
                            slideInVertically(
                                animationSpec = tween(AppDurations.medium4, easing = AppCurves.drawer),
                                initialOffsetY = { (it * 0.12f).roundToInt() },
                            )
                    },
                    exit = if (reducedMotion) {
                        fadeOut(tween(AppDurations.medium2, easing = exitFadeEasing))
                    } else {
                        fadeOut(tween(AppDurations.medium2, easing = exitFadeEasing)) +
                            slideOutVertically(
                                animationSpec = tween(AppDurations.medium2, easing = AppCurves.drawerExit),
                                targetOffsetY = { (it * 0.12f).roundToInt() },
                            )
                    },
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        expandedPlayerContent(1f)
                    }
                }
            }
        }
    }
}
