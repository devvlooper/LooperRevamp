package com.looper.music.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.looper.music.core.defaults.AppBackgroundMode
import com.looper.music.core.defaults.AppBlurStyle
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.navigation.RootTab
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.ui.shell.musicbar.FluidMusicBar
import com.looper.music.ui.shell.musicbar.FluidPlayerOverlay
import com.looper.music.ui.shell.musicbar.FluidPlayerState
import com.looper.music.ui.shell.musicbar.MiniPlayerContent
import com.looper.music.ui.shell.musicbar.MiniPlayerData
import com.looper.music.ui.shell.musicbar.rememberFluidPlayerState
import com.looper.music.ui.welcome.HomeReveal
import kotlinx.coroutines.launch

@Composable
fun AndroidShell(
    selectedTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    navbarStyle: NavbarStyle = NavbarStyle.Premium,
    musicBarStyle: MusicBarStyle = MusicBarStyle.Pill,
    blurEnabled: Boolean = true,
    frostedMusicBar: Boolean = true,
    enableSlideGesture: Boolean = true,
    backgroundMode: AppBackgroundMode = AppBackgroundMode.Blur,
    blurStyle: AppBlurStyle = AppBlurStyle.Classic,
    enableDynamicTheming: Boolean = true,
    keepBackgroundGradient: Boolean = true,
    playHomeReveal: Boolean = false,
    sheetProgress: Float = 0f,
    miniPlayerData: MiniPlayerData? = null,
    fluidState: FluidPlayerState = rememberFluidPlayerState(),
    onPlayPause: () -> Unit = {},
    onNext: () -> Unit = {},
    onPrevious: () -> Unit = {},
    expandedPlayerContent: @Composable (progress: Float) -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val compact = isCompactShellHeight()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val p = fluidState.expandProgress.value.coerceIn(0f, 1f)
    var rootW by remember { mutableFloatStateOf(0f) }
    var rootH by remember { mutableFloatStateOf(0f) }
    var rootTopLeft by remember { mutableStateOf(Offset.Zero) }

    val collapsedRadius = when (musicBarStyle) {
        MusicBarStyle.Pill -> 15.dp
        MusicBarStyle.Sections -> 32.dp
        MusicBarStyle.ArtGlow -> 32.dp
        MusicBarStyle.Bare -> 8.dp
    }
    val barHorizontalInsetPx = with(density) {
        when (musicBarStyle) {
            MusicBarStyle.Pill -> 15.dp.toPx()
            MusicBarStyle.Sections, MusicBarStyle.ArtGlow -> 12.dp.toPx()
            MusicBarStyle.Bare -> 0f
        }
    }

    HomeReveal(play = playHomeReveal, modifier = modifier) {
        RecedingPage(sheetProgress = sheetProgress) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        rootW = coords.size.width.toFloat()
                        rootH = coords.size.height.toFloat()
                        rootTopLeft = coords.positionInRoot()
                    },
            ) {
                if (p < 0.999f) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        BlurredBackgroundArt(
                            artworkModel = miniPlayerData?.artworkModel,
                            activeTab = selectedTab,
                            backgroundMode = backgroundMode,
                            blurStyle = blurStyle,
                            enableDynamicTheming = enableDynamicTheming,
                            keepBackgroundGradient = keepBackgroundGradient,
                        )

                        Box(modifier = Modifier.fillMaxSize()) {
                            content()
                        }

                        // Shell bottom scrim
                        val scrimH = shellBottomScrimHeight(navbarStyle, musicBarStyle, compact)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(scrimH)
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

                        var lastMiniData by remember { mutableStateOf(miniPlayerData) }
                        if (miniPlayerData != null) {
                            lastMiniData = miniPlayerData
                        }
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(),
                        ) {
                            AnimatedVisibility(
                                visible = miniPlayerData != null,
                                enter = fadeIn(tween(AppDurations.Medium1, easing = AppCurves.emphasized)) +
                                    scaleIn(tween(AppDurations.Medium1, easing = AppCurves.emphasized), initialScale = 0.94f) +
                                    expandVertically(tween(AppDurations.Medium1, easing = AppCurves.emphasized)),
                                exit = fadeOut(tween(AppDurations.Short4, easing = AppCurves.exit)) +
                                    scaleOut(tween(AppDurations.Short4, easing = AppCurves.exit), targetScale = 0.94f) +
                                    shrinkVertically(tween(AppDurations.Short4, easing = AppCurves.exit)),
                            ) {
                                val data = miniPlayerData ?: lastMiniData
                                if (data != null) {
                                    val miniDragModifier = if (enableSlideGesture) {
                                        Modifier.pointerInput(fluidState, rootH) {
                                            detectVerticalDragGestures(
                                                onDragStart = { fluidState.isDragging = true },
                                                onVerticalDrag = { _, dragAmount ->
                                                    val h = (rootH * 0.45f).coerceAtLeast(1f)
                                                    val delta = -dragAmount / h
                                                    scope.launch {
                                                        fluidState.expandProgress.snapTo(
                                                            (fluidState.expandProgress.value + delta).coerceIn(0f, 1f),
                                                        )
                                                    }
                                                },
                                                onDragEnd = {
                                                    fluidState.isDragging = false
                                                    scope.launch {
                                                        if (fluidState.expandProgress.value > 0.22f) fluidState.expand() else fluidState.collapse()
                                                    }
                                                },
                                                onDragCancel = {
                                                    fluidState.isDragging = false
                                                    scope.launch {
                                                        if (fluidState.expandProgress.value > 0.22f) fluidState.expand() else fluidState.collapse()
                                                    }
                                                },
                                            )
                                        }
                                    } else {
                                        Modifier
                                    }

                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .graphicsLayer { alpha = (1f - p * 3f).coerceIn(0f, 1f) }
                                                .then(miniDragModifier),
                                        ) {
                                            MiniPlayerContent(
                                                style = musicBarStyle,
                                                data = data,
                                                compact = compact,
                                                frostedMusicBar = frostedMusicBar,
                                                isFluidMoving = fluidState.isFluidMoving,
                                                onTap = { fluidState.expandAsync(scope) },
                                                onPlayPause = onPlayPause,
                                                onNext = onNext,
                                                onPrevious = onPrevious,
                                                onArtworkPositioned = { rect -> fluidState.artworkAnchorRect = rect },
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                    }
                                }
                            }

                            LooperNavbar(
                                style = navbarStyle,
                                selectedTab = selectedTab,
                                onSelectTab = onSelectTab,
                                blurEnabled = blurEnabled,
                            )
                        }
                    }
                }

                if (p > 0.001f) {
                    if (p < 0.999f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.50f * p)),
                        )
                    }
                    val miniArtRadius = when (musicBarStyle) {
                        MusicBarStyle.Pill -> if (compact) 6.dp else 7.dp
                        MusicBarStyle.Bare -> 8.dp
                        else -> if (compact) 20.dp else 23.5.dp
                    }
                    FluidPlayerOverlay(
                        state = fluidState,
                        enabled = enableSlideGesture,
                        rootWidthPx = rootW,
                        rootHeightPx = rootH,
                        rootTopLeftInRoot = rootTopLeft,
                        artworkModel = miniPlayerData?.artworkModel,
                        miniArtCornerRadius = miniArtRadius,
                        expandedContent = expandedPlayerContent,
                    )
                }
            }
        }
    }
}
