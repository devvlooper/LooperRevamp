package com.looper.music.ui.shell.musicbar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.ui.shell.isCompactShellHeight

@Composable
fun FluidMusicBar(
    style: MusicBarStyle,
    data: MiniPlayerData,
    fluidState: FluidPlayerState,
    enableSlideGesture: Boolean = true,
    frostedMusicBar: Boolean = true,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    expandedContent: @Composable (progress: Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val compact = isCompactShellHeight()
    val collapsedRadius = when (style) {
        MusicBarStyle.Pill -> 33.dp
        MusicBarStyle.Sections -> 32.dp
        MusicBarStyle.ArtGlow -> 32.dp
        MusicBarStyle.Bare -> 8.dp
    }

    FluidPlayerMotion(
        state = fluidState,
        enabled = enableSlideGesture,
        collapsedRadius = collapsedRadius,
        modifier = modifier,
        miniContent = {
            MiniPlayerContent(
                style = style,
                data = data,
                compact = compact,
                frostedMusicBar = frostedMusicBar,
                isFluidMoving = fluidState.isFluidMoving,
                onTap = { fluidState.expandAsync(scope) },
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
            )
        },
        expandedContent = expandedContent,
    )
}
