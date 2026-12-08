package com.looper.music.ui.player

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.core.theme.AppFonts
import com.looper.music.data.db.SongEntity
import com.looper.music.playback.PlaybackUiState
import com.looper.music.playback.dsp.SpectrumFrame
import kotlinx.coroutines.delay

/**
 * Group B — Studio Family (`Linear` / Studio, `Vista`, `Immersive`) on `402 x 874` canvas:
 * 3-second idle auto-hide, native `AudioManager.STREAM_MUSIC` volume slider, and 3-part bottom pill.
 */
@Composable
fun StudioPlayerLayout(
    style: PlayerStyle,
    song: SongEntity,
    state: PlaybackUiState,
    accentColor: Color,
    visualizerType: ArtworkVisualizerType = ArtworkVisualizerType.NONE,
    spectrumFrame: SpectrumFrame = SpectrumFrame(),
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onOpenSongMenu: () -> Unit,
    onOpenQualityDetails: () -> Unit,
) {
    val context = LocalContext.current
    val stackSansHeadline = remember { AppFonts.loadFontFamily(context.assets, AppFonts.STACK_SANS_HEADLINE) }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volFraction by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat())
    }

    var cleanMode by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(interactionTick) {
        cleanMode = false
        delay(3000L)
        cleanMode = true
    }

    val duration = state.durationMs.coerceAtLeast(1L)
    val fraction = (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { interactionTick++ },
    ) {
        val m = FigmaFrameMetrics(maxWidth.value, maxHeight.value)
        val s = m.s

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (style == PlayerStyle.Immersive) Modifier else Modifier.statusBarsPadding().padding(horizontal = (24f * s).dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (style == PlayerStyle.Immersive) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((436.5f * s).dp),
                ) {
                    ArtworkVisualizer(
                        type = visualizerType,
                        frame = spectrumFrame,
                        artworkColor = accentColor,
                        themeColor = accentColor,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        GestureArtwork(
                            artworkPath = song.artworkPath,
                            title = song.title,
                            isPlaying = state.isPlaying,
                            hasPrevious = state.queue.size > 1,
                            hasNext = state.queue.size > 1,
                            shape = RectangleShape,
                            modifier = Modifier.fillMaxSize(),
                            onTap = onOpenLyrics,
                            onDoubleTapSeek = { delta -> onSeek((state.positionMs + delta).coerceIn(0L, duration)) },
                            onSwipeNext = onNext,
                            onSwipePrevious = onPrevious,
                            onLongPress = onOpenSongMenu,
                            onExtendedHold = onOpenStylePicker,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((194.5f * s).dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.88f),
                                ),
                            ),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QualityBadge(song = song, onClick = onOpenQualityDetails)
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Dismiss", tint = Color.White)
                        }
                    }
                }
            } else {
                AnimatedVisibility(visible = !cleanMode, enter = fadeIn(), exit = fadeOut()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Dismiss", tint = Color.White)
                        }
                        QualityBadge(song = song, onClick = onOpenQualityDetails)
                        IconButton(onClick = onOpenSongMenu) {
                            Icon(Icons.Rounded.MoreHoriz, contentDescription = "More", tint = Color.White)
                        }
                    }
                }
                Spacer(Modifier.height((16f * s).dp))
                val artWidth = if (style == PlayerStyle.Vista && !state.isPlaying) (346.735f * 0.92f * s).dp else (346.735f * s).dp
                val artHeight = if (style == PlayerStyle.Vista && !state.isPlaying) (351f * 0.92f * s).dp else (351f * s).dp
                ArtworkVisualizer(
                    type = visualizerType,
                    frame = spectrumFrame,
                    artworkColor = accentColor,
                    themeColor = accentColor,
                    modifier = Modifier.width(artWidth).height(artHeight),
                ) {
                    GestureArtwork(
                        artworkPath = song.artworkPath,
                        title = song.title,
                        isPlaying = state.isPlaying,
                        hasPrevious = state.queue.size > 1,
                        hasNext = state.queue.size > 1,
                        shape = RoundedCornerShape((5f * s).dp),
                        modifier = Modifier.fillMaxSize(),
                        onTap = onOpenLyrics,
                        onDoubleTapSeek = { delta -> onSeek((state.positionMs + delta).coerceIn(0L, duration)) },
                        onSwipeNext = onNext,
                        onSwipePrevious = onPrevious,
                        onLongPress = onOpenSongMenu,
                        onExtendedHold = onOpenStylePicker,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (style == PlayerStyle.Immersive) (24f * s).dp else 0.dp),
                horizontalAlignment = if (style == PlayerStyle.Linear) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            color = Color.White,
                            fontFamily = if (style == PlayerStyle.Linear) stackSansHeadline else null,
                            fontSize = (if (style == PlayerStyle.Vista) 23f * s else 18f * s).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = if (style == PlayerStyle.Linear) TextAlign.Center else TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = song.artist ?: "Unknown Artist",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = (if (style == PlayerStyle.Vista) 18f * s else 14f * s).sp,
                            textAlign = if (style == PlayerStyle.Linear) TextAlign.Center else TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (style != PlayerStyle.Linear) {
                        FavoriteButtonWithGlow(isFavorite = song.isFavorite, onToggle = { onToggleFavorite(song) })
                    }
                }

                Spacer(Modifier.height((14f * s).dp))

                SquigglySlider(
                    value = fraction,
                    onValueChange = { f ->
                        interactionTick++
                        onSeek((f * duration).toLong())
                    },
                    isPlaying = state.isPlaying,
                    accentColor = accentColor,
                )

                Spacer(Modifier.height((14f * s).dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        interactionTick++
                        onPrevious()
                    }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size((31.41f * s).dp))
                    }
                    IconButton(onClick = {
                        interactionTick++
                        onPlayPause()
                    }) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size((35f * s).dp),
                        )
                    }
                    IconButton(onClick = {
                        interactionTick++
                        onNext()
                    }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size((31.41f * s).dp))
                    }
                }

                AnimatedVisibility(visible = !cleanMode, enter = fadeIn(), exit = fadeOut()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = "Volume", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Slider(
                                value = volFraction,
                                onValueChange = { f ->
                                    interactionTick++
                                    volFraction = f
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (f * maxVol).toInt(), 0)
                                },
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        if (style == PlayerStyle.Vista) {
                            // Unified 141*s x 41*s bottom pill
                            Row(
                                modifier = Modifier
                                    .width((141f * s).dp)
                                    .height((41f * s).dp)
                                    .clip(RoundedCornerShape((20.5f * s).dp))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape((20.5f * s).dp)),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = onOpenLyrics, modifier = Modifier.size((36f * s).dp)) {
                                    Icon(Icons.Rounded.Lyrics, contentDescription = "Lyrics", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = onOpenQueue, modifier = Modifier.size((36f * s).dp)) {
                                    Icon(Icons.Rounded.QueueMusic, contentDescription = "Queue", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = onOpenSongMenu, modifier = Modifier.size((36f * s).dp)) {
                                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "More", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        } else {
                            // 3-part Studio bottom pill (48, 43, 48 * s, 3*s gaps)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy((3f * s).dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                StudioPillButton(Icons.Rounded.Lyrics, (48f * s).dp, (41f * s).dp) { onOpenLyrics() }
                                StudioPillButton(Icons.Rounded.QueueMusic, (43f * s).dp, (41f * s).dp) { onOpenQueue() }
                                StudioPillButton(Icons.Rounded.MoreHoriz, (48f * s).dp, (41f * s).dp) { onOpenSongMenu() }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun StudioPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}
