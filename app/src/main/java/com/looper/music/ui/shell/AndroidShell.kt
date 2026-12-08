package com.looper.music.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.looper.music.core.defaults.AppBackgroundMode
import com.looper.music.core.defaults.AppBlurStyle
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.navigation.RootTab
import com.looper.music.ui.shell.musicbar.FluidMusicBar
import com.looper.music.ui.shell.musicbar.FluidPlayerState
import com.looper.music.ui.shell.musicbar.MiniPlayerData
import com.looper.music.ui.shell.musicbar.kFluidHandoff
import com.looper.music.ui.shell.musicbar.rememberFluidPlayerState
import com.looper.music.ui.welcome.HomeReveal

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
    val underPlayerFrozen = fluidState.expandProgress.value >= kFluidHandoff

    HomeReveal(play = playHomeReveal, modifier = modifier) {
        RecedingPage(sheetProgress = sheetProgress) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!underPlayerFrozen) {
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

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                    ) {
                        if (miniPlayerData != null) {
                            FluidMusicBar(
                                style = musicBarStyle,
                                data = miniPlayerData,
                                fluidState = fluidState,
                                enableSlideGesture = enableSlideGesture,
                                frostedMusicBar = frostedMusicBar,
                                onPlayPause = onPlayPause,
                                onNext = onNext,
                                onPrevious = onPrevious,
                                expandedContent = expandedPlayerContent,
                            )
                            Spacer(Modifier.height(4.dp))
                        }

                        LooperNavbar(
                            style = navbarStyle,
                            selectedTab = selectedTab,
                            onSelectTab = onSelectTab,
                            blurEnabled = blurEnabled,
                        )
                    }
                } else {
                    expandedPlayerContent(1f)
                }
            }
        }
    }
}
