package com.looper.music.ui.player

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.looper.music.core.motion.SubtleElementChange
import com.looper.music.core.motion.SubtleZoomSwap
import com.looper.music.core.motion.subtlePressScale
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.data.db.SongEntity
import com.looper.music.playback.PlaybackUiState
import com.looper.music.playback.dsp.SpectrumFrame
import com.looper.music.ui.components.ArtworkBox
import com.looper.music.ui.components.formatDuration
import com.looper.music.ui.lyrics.WordHighlightedText
import com.looper.music.ui.lyrics.rememberInterpolatedPositionMs
import com.looper.music.ui.shaders.DitheredPlayerGradientBackground
import com.looper.music.ui.shaders.GradientAudioEnergy
import java.io.File
import kotlin.math.abs
import kotlin.math.min

/**
 * Exact visual implementation of `docs/Now_Playing_screen/iPhone 17 - 668.svg`
 * (`402 x 874` reference frame):
 * - Pure black base + vertically flipped `stdDeviation="50"` blurred artwork backdrop
 * - Edge-to-edge top artwork fading smoothly into the backdrop via `BlendMode.DstIn`
 * - Right-edge faded title/artist + `white @ 0.05` star pill
 * - `8dp` white/translucent capsule seek bar + timestamps
 * - Exact SVG transport glyphs (previous, pause/play, next)
 * - `8dp` capsule volume bar with exact SVG low/high speaker glyphs
 * - 3-part bottom capsule pill (`48 / 47 / 48 x 41`, `1dp` gaps, `white @ 0.05`)
 */
@Composable
fun ImmersivePlayerLayout(
    song: SongEntity,
    state: PlaybackUiState,
    accentColor: Color,
    tertiaryColor: Color,
    showLyrics: Boolean = false,
    lyricsFontScale: Float = 1f,
    lyricsSyncStyle: String = "word",
    visualizerType: ArtworkVisualizerType = ArtworkVisualizerType.NONE,
    spectrumFrame: SpectrumFrame = SpectrumFrame(),
    expandProgress: Float = 1f,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenLyricsMenu: () -> Unit = {},
    onOpenQueue: () -> Unit,
    onOpenStylePicker: () -> Unit,
    onOpenSongMenu: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volFraction by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat())
    }
    var lastNonZeroVol by remember { mutableFloatStateOf(volFraction.takeIf { it > 0.02f } ?: 0.5f) }

    val duration = state.durationMs.coerceAtLeast(1L)
    var draggingSeek by remember { mutableStateOf<Float?>(null) }
    val fraction = draggingSeek ?: (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = if (draggingSeek != null) (fraction * duration).toLong() else state.positionMs

    val artModel: Any? = remember(song.artworkPath) {
        song.artworkPath?.takeIf { it.isNotBlank() }?.let { path ->
            if (path.startsWith("http", ignoreCase = true)) path else File(path)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val sx = maxWidth.value / 402f
        val sy = maxHeight.value / 874f
        val s = min(sx, sy)

        // 1. Blurred artwork backdrop:
        //    - Artwork view (iPhone 17 - 668.svg): flipped stdDeviation="50" at y=320..1203
        //    - Lyrics view (lyrics_screen_01.svg): top stdDeviation="50" at y=-185..698 + bottom flipped at y=320..1203
        if (artModel != null) {
            if (showLyrics) {
                AsyncImage(
                    model = artModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width((438f * sx).dp)
                        .height((883f * sy).dp)
                        .offset(x = (-18f * sx).dp, y = (-185f * sy).dp)
                        .blur(
                            radius = (50f * s).dp,
                            edgeTreatment = BlurredEdgeTreatment.Unbounded,
                        ),
                )
            }
            AsyncImage(
                model = artModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width((438f * sx).dp)
                    .height((883f * sy).dp)
                    .offset(x = (-18f * sx).dp, y = (320f * sy).dp)
                    .graphicsLayer { scaleY = -1f }
                    .blur(
                        radius = (50f * s).dp,
                        edgeTreatment = BlurredEdgeTreatment.Unbounded,
                    ),
            )
            // Subtle contrast veil so white controls remain legible on bright album art
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (showLyrics) 0.24f else 0.16f)),
            )
        } else {
            DitheredPlayerGradientBackground(
                primaryColor = accentColor,
                secondaryColor = tertiaryColor,
                darkness = 0.35f,
                animate = state.isPlaying,
                audioEnergy = GradientAudioEnergy.fromSpectrum(spectrumFrame),
            )
        }

        // 2 & 3. Subtle zoom + fade between Top Artwork + Title/Star (iPhone 17 - 668.svg) and Compact Header + Lyrics (lyrics_screen_01.svg)
        SubtleZoomSwap(
            targetState = showLyrics,
            durationMs = AppDurations.Medium1,
            enterScale = 0.955f,
            exitScale = 1.025f,
            label = "now_playing_lyrics_mode",
        ) { lyricsVisible ->
            if (!lyricsVisible) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top edge-to-edge artwork fading seamlessly from y=310.276 to y=495.209 (SVG: mask1_2683_2194)
                    val artHandoffAlpha = if (expandProgress >= 0.999f) {
                        1f
                    } else {
                        ((expandProgress - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((507f * sy).dp)
                            .align(Alignment.TopCenter)
                            .graphicsLayer {
                                alpha = artHandoffAlpha
                                compositingStrategy = CompositingStrategy.Offscreen
                            }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.White,
                                        (310.276f / 510f) to Color.White,
                                        (495.209f / 510f) to Color.Transparent,
                                        1f to Color.Transparent,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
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
                    }

                    // Title & Artist (x=29, y=490, w=292, right-edge alpha fade) + Favorite Star Pill (x=334, y=494, 41x40)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (29f * sx).dp, end = (27f * sx).dp)
                            .offset(y = (490f * sy).dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SubtleElementChange(
                            targetState = Triple(song.id, song.title, song.artist),
                            contentKey = { it.first },
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = (13f * sx).dp)
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            0f to Color.White,
                                            0.836538f to Color.White,
                                            0.985577f to Color.Transparent,
                                            1f to Color.Transparent,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                },
                            label = "immersiveTitleSwap",
                        ) { (_, trackTitle, trackArtist) ->
                            Column {
                                Text(
                                    text = trackTitle,
                                    color = Color.White,
                                    fontSize = (20f * s).sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Spacer(Modifier.height((2f * s).dp))
                                Text(
                                    text = trackArtist ?: "Unknown Artist",
                                    color = Color.White.copy(alpha = 0.60f),
                                    fontSize = (15f * s).sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        val favScale by animateFloatAsState(
                            targetValue = if (song.isFavorite) 1.08f else 1f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
                            label = "favStarScale",
                        )
                        val favTint by animateColorAsState(
                            targetValue = if (song.isFavorite) Color.White else Color.White.copy(alpha = 0.85f),
                            animationSpec = tween(200),
                            label = "favStarTint",
                        )
                        Box(
                            modifier = Modifier
                                .width((41f * s).dp)
                                .height((40f * s).dp)
                                .subtlePressScale(pressedScale = 0.88f)
                                .clip(RoundedCornerShape((20f * s).dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .clickable { onToggleFavorite(song) },
                            contentAlignment = Alignment.Center,
                        ) {
                            SvgVectorIcon(
                                paths = listOf(SvgIconPath(SVG_STAR_PATH, evenOdd = true)),
                                viewportLeft = 347f,
                                viewportTop = 507f,
                                viewportWidth = 15f,
                                viewportHeight = 14f,
                                filled = song.isFavorite,
                                strokeWidthDp = (1.6f * s).dp,
                                tint = favTint,
                                modifier = Modifier
                                    .size((15f * s).dp)
                                    .graphicsLayer {
                                        scaleX = favScale
                                        scaleY = favScale
                                    },
                            )
                        }
                    }
                }
            } else {
                ImmersiveLyricsOverlayContent(
                    song = song,
                    state = state,
                    fontScale = lyricsFontScale,
                    syncStyle = lyricsSyncStyle,
                    sx = sx,
                    sy = sy,
                    s = s,
                    onSeek = onSeek,
                    onOpenLyricsMenu = onOpenLyricsMenu,
                )
            }
        }

        // 4. Seek Bar (y=570) + Elapsed / Duration Timestamps (y=592)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = (28f * sx).dp)
                .offset(y = (558f * sy).dp),
        ) {
            CapsuleProgressBar(
                progress = fraction,
                barHeight = (8f * s).dp,
                touchHeight = (26f * s).dp,
                onSeekFraction = { f -> draggingSeek = f },
                onSeekFinished = { f ->
                    draggingSeek = null
                    onSeek((f * duration).toLong())
                },
            )
            Spacer(Modifier.height((4f * sy).dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = (4f * sx).dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDuration(displayPosMs),
                    color = Color.White,
                    fontSize = (12f * s).sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = formatDuration(duration),
                    color = Color.White,
                    fontSize = (12f * s).sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // 5. Main Playback Controls (y=655..688): Previous, Play/Pause, Next
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = (648f * sy).dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size((56f * s).dp)
                    .subtlePressScale(pressedScale = 0.86f)
                    .clip(RoundedCornerShape((28f * s).dp))
                    .clickable(onClick = onPrevious),
                contentAlignment = Alignment.Center,
            ) {
                SvgVectorIcon(
                    paths = listOf(
                        SvgIconPath(SVG_PREV_LEFT_PATH),
                        SvgIconPath(SVG_PREV_RIGHT_PATH),
                    ),
                    viewportLeft = 82f,
                    viewportTop = 656f,
                    viewportWidth = 50.3f,
                    viewportHeight = 31f,
                    modifier = Modifier.width((50.3f * s).dp).height((31f * s).dp),
                )
            }

            Spacer(Modifier.width((36f * sx).dp))

            Box(
                modifier = Modifier
                    .size((60f * s).dp)
                    .subtlePressScale(pressedScale = 0.86f)
                    .clip(RoundedCornerShape((30f * s).dp))
                    .clickable(onClick = onPlayPause),
                contentAlignment = Alignment.Center,
            ) {
                SubtleZoomSwap(
                    targetState = state.isPlaying,
                    durationMs = 170,
                    enterScale = 0.80f,
                    exitScale = 0.80f,
                    label = "immersivePlayPauseSwap",
                ) { playing ->
                    if (playing) {
                        SvgVectorIcon(
                            paths = listOf(
                                SvgIconPath(SVG_PAUSE_LEFT_PATH),
                                SvgIconPath(SVG_PAUSE_RIGHT_PATH),
                            ),
                            viewportLeft = 185.16f,
                            viewportTop = 655.113f,
                            viewportWidth = 32.101f,
                            viewportHeight = 32.593f,
                            modifier = Modifier.width((32.1f * s).dp).height((32.6f * s).dp),
                        )
                    } else {
                        SvgVectorIcon(
                            paths = listOf(SvgIconPath(SVG_PLAY_PATH)),
                            viewportLeft = 294.484f,
                            viewportTop = 657f,
                            viewportWidth = 26f,
                            viewportHeight = 29f,
                            modifier = Modifier.width((30f * s).dp).height((33f * s).dp),
                        )
                    }
                }
            }

            Spacer(Modifier.width((36f * sx).dp))

            Box(
                modifier = Modifier
                    .size((56f * s).dp)
                    .subtlePressScale(pressedScale = 0.86f)
                    .clip(RoundedCornerShape((28f * s).dp))
                    .clickable(onClick = onNext),
                contentAlignment = Alignment.Center,
            ) {
                SvgVectorIcon(
                    paths = listOf(
                        SvgIconPath(SVG_NEXT_LEFT_PATH),
                        SvgIconPath(SVG_NEXT_RIGHT_PATH),
                    ),
                    viewportLeft = 270.16f,
                    viewportTop = 656f,
                    viewportWidth = 50.3f,
                    viewportHeight = 31f,
                    modifier = Modifier.width((50.3f * s).dp).height((31f * s).dp),
                )
            }
        }

        // 6. Volume Row (y=759): Low/Mute icon + 8dp Capsule Volume Bar + High Speaker icon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = (34f * sx).dp)
                .offset(y = (746f * sy).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size((26f * s).dp)
                    .clickable {
                        val next = if (volFraction > 0.01f) {
                            lastNonZeroVol = volFraction
                            0f
                        } else {
                            lastNonZeroVol
                        }
                        volFraction = next
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (next * maxVol).toInt(), 0)
                    },
                contentAlignment = Alignment.Center,
            ) {
                SvgVectorIcon(
                    paths = listOf(
                        SvgIconPath(SVG_VOL_MUTE_BODY_PATH),
                        SvgIconPath(SVG_VOL_MUTE_X_PATH),
                    ),
                    viewportLeft = 34f,
                    viewportTop = 752f,
                    viewportWidth = 20f,
                    viewportHeight = 14f,
                    modifier = Modifier.width((20f * s).dp).height((14f * s).dp),
                )
            }

            Spacer(Modifier.width((12f * sx).dp))

            Box(modifier = Modifier.weight(1f)) {
                CapsuleProgressBar(
                    progress = volFraction,
                    barHeight = (8f * s).dp,
                    touchHeight = (26f * s).dp,
                    onSeekFraction = { f ->
                        volFraction = f
                        if (f > 0.02f) lastNonZeroVol = f
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (f * maxVol).toInt(), 0)
                    },
                    onSeekFinished = { f ->
                        volFraction = f
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (f * maxVol).toInt(), 0)
                    },
                )
            }

            Spacer(Modifier.width((12f * sx).dp))

            Box(
                modifier = Modifier
                    .size((26f * s).dp)
                    .clickable {
                        val next = (volFraction + 0.1f).coerceIn(0f, 1f)
                        volFraction = next
                        lastNonZeroVol = next
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (next * maxVol).toInt(), 0)
                    },
                contentAlignment = Alignment.Center,
            ) {
                SvgVectorIcon(
                    paths = listOf(
                        SvgIconPath(SVG_VOL_HIGH_BODY_PATH),
                        SvgIconPath(SVG_VOL_WAVE_1_PATH, evenOdd = true),
                        SvgIconPath(SVG_VOL_WAVE_2_PATH, evenOdd = true),
                        SvgIconPath(SVG_VOL_WAVE_3_PATH, evenOdd = true),
                    ),
                    viewportLeft = 347f,
                    viewportTop = 752f,
                    viewportWidth = 21f,
                    viewportHeight = 14f,
                    modifier = Modifier.width((21f * s).dp).height((14f * s).dp),
                )
            }
        }

        // 7. Bottom 3-part Capsule Pill (x=129..274, y=797..838, widths 48/47/48, 1dp gaps, white @ 0.05)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (797f * sy).dp),
            horizontalArrangement = Arrangement.spacedBy((1f * s).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: Lyrics Quote Pill (solid white w/ dark icon when Lyrics active, matching lyrics_screen_01.svg)
            val lyricsPillBg by animateColorAsState(
                targetValue = if (showLyrics) Color.White else Color.White.copy(alpha = 0.05f),
                animationSpec = tween(220, easing = AppCurves.emphasized),
                label = "lyricsPillBg",
            )
            val lyricsPillTint by animateColorAsState(
                targetValue = if (showLyrics) Color.Black else Color.White,
                animationSpec = tween(220, easing = AppCurves.emphasized),
                label = "lyricsPillTint",
            )
            Box(
                modifier = Modifier
                    .width((48f * s).dp)
                    .height((41f * s).dp)
                    .subtlePressScale(pressedScale = 0.90f)
                    .clip(
                        RoundedCornerShape(
                            topStart = (20.5f * s).dp,
                            bottomStart = (20.5f * s).dp,
                            topEnd = (4f * s).dp,
                            bottomEnd = (4f * s).dp,
                        ),
                    )
                    .background(lyricsPillBg)
                    .clickable(onClick = onOpenLyrics),
                contentAlignment = Alignment.Center,
            ) {
                SvgVectorIcon(
                    paths = listOf(SvgIconPath(SVG_QUOTE_PATH)),
                    viewportLeft = 147f,
                    viewportTop = 812f,
                    viewportWidth = 15f,
                    viewportHeight = 12f,
                    tint = lyricsPillTint,
                    modifier = Modifier.width((15f * s).dp).height((12f * s).dp),
                )
            }

            // Middle: Queue Pill
            Box(
                modifier = Modifier
                    .width((47f * s).dp)
                    .height((41f * s).dp)
                    .subtlePressScale(pressedScale = 0.90f)
                    .clip(RoundedCornerShape((4f * s).dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .clickable(onClick = onOpenQueue),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.width((14.4f * s).dp).height((12f * s).dp)) {
                    val scaleX = size.width / 14.4f
                    val scaleY = size.height / 12f
                    val radius = CornerRadius(1f * scaleX, 1f * scaleY)
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(0f, 0f),
                        size = Size(14.4f * scaleX, 2.4f * scaleY),
                        cornerRadius = radius,
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(0f, 4.684f * scaleY),
                        size = Size(6f * scaleX, 2.4f * scaleY),
                        cornerRadius = radius,
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(0f, 9.602f * scaleY),
                        size = Size(6f * scaleX, 2.4f * scaleY),
                        cornerRadius = radius,
                    )
                    val triPath = PathParser().parsePathString(SVG_QUEUE_TRI_PATH).toPath()
                    withTransform({
                        scale(scaleX, scaleY, pivot = Offset.Zero)
                        translate(left = -194f, top = -811f)
                    }) {
                        drawPath(triPath, color = Color.White)
                    }
                }
            }

            // Right: More (...) Pill
            Box(
                modifier = Modifier
                    .width((48f * s).dp)
                    .height((41f * s).dp)
                    .subtlePressScale(pressedScale = 0.90f)
                    .clip(
                        RoundedCornerShape(
                            topStart = (4f * s).dp,
                            bottomStart = (4f * s).dp,
                            topEnd = (20.5f * s).dp,
                            bottomEnd = (20.5f * s).dp,
                        ),
                    )
                    .background(Color.White.copy(alpha = 0.05f))
                    .clickable(onClick = onOpenSongMenu),
                contentAlignment = Alignment.Center,
            ) {
                SvgVectorIcon(
                    paths = listOf(
                        SvgIconPath(SVG_DOT_1_PATH),
                        SvgIconPath(SVG_DOT_2_PATH),
                        SvgIconPath(SVG_DOT_3_PATH),
                    ),
                    viewportLeft = 241.501f,
                    viewportTop = 816.501f,
                    viewportWidth = 14.249f,
                    viewportHeight = 3.167f,
                    modifier = Modifier.width((14.25f * s).dp).height((3.17f * s).dp),
                )
            }
        }
    }
}

@Composable
private fun ImmersiveLyricsOverlayContent(
    song: SongEntity,
    state: PlaybackUiState,
    fontScale: Float,
    syncStyle: String,
    sx: Float,
    sy: Float,
    s: Float,
    onSeek: (Long) -> Unit,
    onOpenLyricsMenu: () -> Unit,
) {
    val listState = rememberLazyListState()
    val displayPosMs = rememberInterpolatedPositionMs(
        positionMs = state.positionMs,
        isPlaying = state.isPlaying,
    )

    LaunchedEffect(state.activeLyricIndex) {
        if (state.activeLyricIndex >= 0) {
            listState.animateScrollToItem((state.activeLyricIndex - 1).coerceAtLeast(0))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Compact Top Header (lyrics_screen_01.svg: thumb x=32,y=66,45x45 rx=6; title/artist x=90,y=73; 40x40 circle menu x=332,y=68)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = (32f * sx).dp, end = (30f * sx).dp)
                .offset(y = (66f * sy).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtworkBox(
                artPath = song.artworkPath,
                contentDescription = song.title,
                size = (45f * s).dp,
                cornerRadius = (6f * s).dp,
            )
            Spacer(Modifier.width((13f * sx).dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = (12f * sx).dp)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.White,
                                0.836538f to Color.White,
                                0.985577f to Color.Transparent,
                                1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                Text(
                    text = song.title,
                    color = Color.White,
                    fontSize = (16f * s).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.height((1f * s).dp))
                Text(
                    text = song.artist ?: "Unknown Artist",
                    color = Color.White.copy(alpha = 0.60f),
                    fontSize = (13f * s).sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Box(
                modifier = Modifier
                    .size((40f * s).dp)
                    .subtlePressScale(pressedScale = 0.88f)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.05f))
                    .clickable(onClick = onOpenLyricsMenu),
                contentAlignment = Alignment.Center,
            ) {
                SvgVectorIcon(
                    paths = listOf(
                        SvgIconPath(SVG_DOT_1_PATH),
                        SvgIconPath(SVG_DOT_2_PATH),
                        SvgIconPath(SVG_DOT_3_PATH),
                    ),
                    viewportLeft = 241.501f,
                    viewportTop = 816.501f,
                    viewportWidth = 14.249f,
                    viewportHeight = 3.167f,
                    modifier = Modifier.width((14.25f * s).dp).height((3.17f * s).dp),
                )
            }
        }

        // Lyrics Viewport (lyrics_screen_01.svg: x=32, y=131..526, vertical edge fade + stdDeviation=5 blur on distant lines)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((405f * sy).dp)
                .offset(y = (131f * sy).dp)
                .padding(horizontal = (32f * sx).dp)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.06f to Color.White,
                            0.88f to Color.White,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            if (state.lyrics.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "No synced lyrics available",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = (20f * s).sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Tap ••• above to switch providers or edit lyrics",
                            color = Color.White.copy(alpha = 0.30f),
                            fontSize = (13f * s).sp,
                            modifier = Modifier.clickable(onClick = onOpenLyricsMenu),
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = (20f * sy).dp, bottom = (48f * sy).dp),
                    verticalArrangement = Arrangement.spacedBy((18f * sy).dp),
                ) {
                    itemsIndexed(state.lyrics) { idx, line ->
                        val isActive = idx == state.activeLyricIndex
                        val distance = if (state.activeLyricIndex >= 0) abs(idx - state.activeLyricIndex) else idx
                        val activeSizeSp = 26f * fontScale * s
                        val targetAlpha = when {
                            isActive -> 1f
                            idx < state.activeLyricIndex -> 0.16f
                            distance == 1 -> 0.30f
                            else -> 0.18f
                        }
                        val lineAlpha by animateFloatAsState(
                            targetValue = targetAlpha,
                            animationSpec = tween(240, easing = AppCurves.emphasized),
                            label = "immersiveLyricAlpha",
                        )
                        val lineScale by animateFloatAsState(
                            targetValue = if (isActive) 1.0f else 0.90f,
                            animationSpec = tween(260, easing = AppCurves.emphasized),
                            label = "immersiveLyricScale",
                        )
                        val lineBlur = when {
                            isActive -> 0.dp
                            distance >= 2 -> (2.5f * s).dp
                            else -> 0.dp
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = lineScale
                                    scaleY = lineScale
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                                .clickable { onSeek(line.startMs) }
                                .then(if (lineBlur > 0.dp) Modifier.blur(lineBlur) else Modifier),
                        ) {
                            if (isActive && line.hasWordTiming && syncStyle != "line") {
                                WordHighlightedText(
                                    line = line,
                                    positionMs = displayPosMs,
                                    activeColor = Color.White,
                                    upcomingColor = Color.White.copy(alpha = 0.35f),
                                    fontSize = activeSizeSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.SansSerif,
                                    lineHeight = (activeSizeSp * 1.18f).sp,
                                )
                            } else {
                                Text(
                                    text = line.text,
                                    color = Color.White.copy(alpha = lineAlpha),
                                    fontSize = activeSizeSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = (activeSizeSp * 1.18f).sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsuleProgressBar(
    progress: Float,
    barHeight: Dp,
    touchHeight: Dp,
    onSeekFraction: (Float) -> Unit,
    onSeekFinished: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)
    var latestFraction by remember(clamped) { mutableFloatStateOf(clamped) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(touchHeight)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    latestFraction = f
                    onSeekFinished(f)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        latestFraction = f
                        onSeekFraction(f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        latestFraction = f
                        onSeekFraction(f)
                    },
                    onDragEnd = { onSeekFinished(latestFraction) },
                    onDragCancel = { onSeekFinished(latestFraction) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight),
        ) {
            val strokePx = size.height
            val halfStroke = strokePx / 2f
            val y = size.height / 2f
            val startX = halfStroke
            val endX = (size.width - halfStroke).coerceAtLeast(startX)

            drawLine(
                color = Color.White.copy(alpha = 0.05f),
                start = Offset(startX, y),
                end = Offset(endX, y),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            if (clamped > 0.002f) {
                val activeEndX = startX + (endX - startX) * clamped
                drawLine(
                    color = Color.White,
                    start = Offset(startX, y),
                    end = Offset(activeEndX, y),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

private data class SvgIconPath(
    val d: String,
    val evenOdd: Boolean = false,
)

@Composable
private fun SvgVectorIcon(
    paths: List<SvgIconPath>,
    viewportLeft: Float,
    viewportTop: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    filled: Boolean = true,
    strokeWidthDp: Dp = 1.5.dp,
) {
    val parsed = remember(paths) {
        paths.map { item ->
            Path().apply {
                addPath(PathParser().parsePathString(item.d).toPath())
                if (item.evenOdd) fillType = PathFillType.EvenOdd
            }
        }
    }
    Canvas(modifier = modifier) {
        val sx = size.width / viewportWidth
        val sy = size.height / viewportHeight
        withTransform({
            scale(sx, sy, pivot = Offset.Zero)
            translate(left = -viewportLeft, top = -viewportTop)
        }) {
            val style = if (filled) {
                Fill
            } else {
                Stroke(width = (strokeWidthDp.toPx() / min(sx, sy).coerceAtLeast(0.01f)))
            }
            parsed.forEach { p ->
                drawPath(path = p, color = tint, style = style)
            }
        }
    }
}

private const val SVG_STAR_PATH =
    "M355.094 507.371C355.042 507.261 354.958 507.167 354.853 507.101C354.747 507.035 354.625 507 354.5 507C354.375 507 354.253 507.035 354.147 507.101C354.042 507.167 353.958 507.261 353.906 507.371L352.028 511.348L347.578 511.864C347.453 511.878 347.336 511.927 347.239 512.004C347.143 512.082 347.071 512.184 347.032 512.301C346.993 512.417 346.99 512.541 347.021 512.66C347.053 512.778 347.118 512.885 347.21 512.968L350.501 515.94L349.628 520.236C349.603 520.356 349.615 520.48 349.66 520.594C349.706 520.707 349.784 520.806 349.885 520.877C349.986 520.949 350.106 520.991 350.231 520.998C350.356 521.006 350.48 520.978 350.589 520.918L354.5 518.779L358.411 520.918C358.52 520.978 358.645 521.006 358.77 520.999C358.894 520.992 359.015 520.95 359.116 520.878C359.217 520.806 359.295 520.707 359.341 520.593C359.386 520.48 359.397 520.355 359.373 520.235L358.499 515.941L361.79 512.968C361.882 512.885 361.947 512.778 361.979 512.66C362.01 512.541 362.007 512.417 361.968 512.301C361.929 512.184 361.857 512.082 361.761 512.004C361.664 511.927 361.547 511.878 361.422 511.864L356.971 511.347L355.094 507.371Z"

private const val SVG_PAUSE_LEFT_PATH =
    "M185.16 661.632C185.16 658.559 185.16 657.023 186.026 656.068C186.892 655.113 188.286 655.113 191.074 655.113C193.862 655.113 195.256 655.113 196.122 656.068C196.988 657.023 196.988 658.559 196.988 661.632V681.187C196.988 684.26 196.988 685.797 196.122 686.751C195.256 687.706 193.862 687.706 191.074 687.706C188.286 687.706 186.892 687.706 186.026 686.751C185.16 685.797 185.16 684.26 185.16 681.187V661.632Z"

private const val SVG_PAUSE_RIGHT_PATH =
    "M205.434 661.632C205.434 658.559 205.434 657.023 206.3 656.068C207.166 655.113 208.56 655.113 211.347 655.113C214.135 655.113 215.529 655.113 216.395 656.068C217.261 657.023 217.261 658.559 217.261 661.632V681.187C217.261 684.26 217.261 685.797 216.395 686.751C215.529 687.706 214.135 687.706 211.347 687.706C208.56 687.706 207.166 687.706 206.3 686.751C205.434 685.797 205.434 684.26 205.434 681.187V661.632Z"

private const val SVG_PLAY_PATH =
    "M297.639 657.733C300.216 656.513 303.54 658.46 310.189 662.356C316.838 666.253 320.162 668.202 320.409 671.077C320.437 671.399 320.437 671.722 320.409 672.043C320.162 674.918 316.838 676.868 310.189 680.764C303.54 684.66 300.216 686.607 297.639 685.388C297.351 685.252 297.074 685.089 296.814 684.904C294.485 683.249 294.484 679.352 294.484 671.559C294.484 663.767 294.485 659.872 296.814 658.216C297.074 658.031 297.351 657.869 297.639 657.733Z"

private const val SVG_NEXT_LEFT_PATH =
    "M273.512 656.94C276.25 655.651 279.782 657.71 286.846 661.829C288.904 663.03 290.663 664.056 292.128 664.982C292.052 666.807 292.053 668.981 292.053 671.558C292.053 674.135 292.052 676.309 292.128 678.134C290.663 679.06 288.905 680.088 286.846 681.288C279.782 685.407 276.25 687.466 273.512 686.177C273.206 686.033 272.912 685.861 272.635 685.665C270.16 683.915 270.16 679.795 270.16 671.558C270.16 663.321 270.161 659.202 272.635 657.452C272.912 657.256 273.206 657.085 273.512 656.94Z"

private const val SVG_NEXT_RIGHT_PATH = SVG_PLAY_PATH

private const val SVG_PREV_LEFT_PATH =
    "M104.787 657.733C102.21 656.513 98.8855 658.46 92.237 662.356C85.5881 666.253 82.2642 668.202 82.0163 671.077C81.9887 671.399 81.9887 671.722 82.0163 672.043C82.2642 674.918 85.5881 676.868 92.237 680.764C98.8855 684.66 102.21 686.607 104.787 685.388C105.075 685.252 105.352 685.089 105.612 684.904C107.941 683.249 107.941 679.352 107.941 671.559C107.941 663.767 107.941 659.872 105.612 658.216C105.352 658.031 105.075 657.869 104.787 657.733Z"

private const val SVG_PREV_RIGHT_PATH =
    "M128.91 656.94C126.172 655.651 122.639 657.71 115.575 661.829C113.516 663.03 111.758 664.057 110.293 664.983C110.369 666.808 110.369 668.981 110.369 671.558C110.369 674.134 110.369 676.308 110.293 678.133C111.758 679.059 113.516 680.087 115.575 681.288C122.639 685.407 126.172 687.466 128.91 686.177C129.216 686.033 129.509 685.861 129.786 685.665C132.261 683.915 132.262 679.795 132.262 671.558C132.262 663.32 132.261 659.202 129.786 657.452C129.509 657.257 129.216 657.085 128.91 656.94Z"

private const val SVG_VOL_MUTE_BODY_PATH =
    "M34.0028 758.751C34.0381 757.139 34.0557 756.333 34.6332 755.643C34.7386 755.517 34.8933 755.368 35.0229 755.266C35.7331 754.71 36.6708 754.71 38.5462 754.71C39.2162 754.71 39.5512 754.71 39.8705 754.629C39.9369 754.612 40.0025 754.593 40.0673 754.571C40.3792 754.465 40.6589 754.282 41.2184 753.918C43.4255 752.479 44.5291 751.76 45.4554 752.072C45.6329 752.132 45.8049 752.219 45.9584 752.325C46.7591 752.882 46.8199 754.176 46.9416 756.765C46.9866 757.723 47.0174 758.544 47.0174 759C47.0174 759.456 46.9866 760.277 46.9416 761.235C46.8199 763.824 46.7591 765.119 45.9584 765.675C45.8049 765.782 45.6329 765.868 45.4554 765.928C44.5291 766.24 43.4255 765.521 41.2184 764.082C40.6589 763.718 40.3792 763.535 40.0673 763.429C40.0025 763.407 39.9369 763.388 39.8705 763.371C39.5512 763.29 39.2162 763.29 38.5462 763.29C36.6708 763.29 35.7331 763.29 35.0229 762.734C34.8933 762.632 34.7386 762.483 34.6332 762.357C34.0557 761.667 34.0381 760.861 34.0028 759.249C34.001 759.164 34 759.081 34 759C34 758.919 34.001 758.836 34.0028 758.751Z"

private const val SVG_VOL_MUTE_X_PATH =
    "M48.5967 756.599C48.872 756.323 49.3184 756.323 49.5937 756.599L53.7939 760.799C54.0693 761.074 54.0692 761.521 53.7939 761.796C53.5186 762.071 53.0722 762.071 52.7969 761.796L48.5967 757.596C48.3214 757.32 48.3214 756.874 48.5967 756.599ZM53.7886 756.593C54.061 756.866 54.061 757.307 53.7886 757.58L49.5778 761.791C49.3054 762.063 48.8638 762.063 48.5914 761.791C48.319 761.518 48.319 761.077 48.5914 760.804L52.8022 756.593C53.0746 756.321 53.5162 756.321 53.7886 756.593Z"

private const val SVG_VOL_HIGH_BODY_PATH =
    "M347.018 758.751C347.052 757.139 347.069 756.333 347.622 755.643C347.723 755.517 347.871 755.368 347.995 755.266C348.676 754.71 349.574 754.71 351.37 754.71C352.012 754.71 352.333 754.71 352.639 754.629C352.702 754.612 352.765 754.593 352.827 754.571C353.126 754.465 353.394 754.282 353.93 753.918C356.044 752.479 357.101 751.76 357.988 752.072C358.158 752.132 358.323 752.219 358.47 752.325C359.237 752.882 359.295 754.176 359.412 756.765C359.455 757.723 359.484 758.544 359.484 759C359.484 759.456 359.455 760.277 359.412 761.235C359.295 763.824 359.237 765.119 358.47 765.675C358.323 765.782 358.158 765.868 357.988 765.928C357.101 766.24 356.044 765.521 353.93 764.082C353.394 763.718 353.126 763.535 352.827 763.429C352.765 763.407 352.702 763.388 352.639 763.371C352.333 763.29 352.012 763.29 351.37 763.29C349.574 763.29 348.676 763.29 347.995 762.734C347.871 762.632 347.723 762.483 347.622 762.357C347.069 761.667 347.052 760.861 347.018 759.249C347.017 759.164 347.016 759.081 347.016 759C347.016 758.919 347.017 758.836 347.018 758.751Z"

private const val SVG_VOL_WAVE_1_PATH =
    "M361.193 758.038C361.374 757.957 361.602 758.01 361.703 758.154L361.375 758.3C361.703 758.154 361.703 758.154 361.703 758.154L361.703 758.155L361.704 758.155L361.704 758.157L361.706 758.16L361.711 758.167C361.715 758.172 361.719 758.18 361.724 758.188C361.735 758.205 361.748 758.229 361.762 758.258C361.792 758.317 361.828 758.4 361.863 758.511C361.934 758.731 362 759.056 362 759.5C362 759.944 361.934 760.269 361.863 760.489C361.828 760.6 361.792 760.683 361.762 760.742C361.748 760.771 361.735 760.795 361.724 760.812C361.719 760.82 361.715 760.828 361.711 760.833L361.706 760.84L361.704 760.843L361.704 760.845L361.703 760.845C361.703 760.845 361.703 760.846 361.375 760.7L361.703 760.846C361.602 760.99 361.374 761.043 361.193 760.962C361.013 760.882 360.948 760.702 361.045 760.558L361.047 760.554C361.051 760.548 361.057 760.537 361.066 760.519C361.083 760.484 361.11 760.425 361.137 760.34C361.191 760.171 361.25 759.896 361.25 759.5C361.25 759.104 361.191 758.829 361.137 758.66C361.11 758.575 361.083 758.516 361.066 758.481C361.057 758.463 361.051 758.452 361.047 758.446L361.045 758.442C360.948 758.298 361.013 758.118 361.193 758.038Z"

private const val SVG_VOL_WAVE_2_PATH =
    "M363.18 756.09C363.392 755.953 363.707 755.975 363.884 756.14L363.5 756.389C363.884 756.14 363.884 756.14 363.884 756.14L363.885 756.141L363.886 756.141L363.888 756.143L363.893 756.148C363.896 756.152 363.901 756.156 363.907 756.162C363.918 756.173 363.932 756.188 363.95 756.207C363.985 756.245 364.031 756.299 364.085 756.369C364.193 756.509 364.331 756.713 364.467 756.988C364.739 757.539 365 758.364 365 759.5C365 760.636 364.739 761.461 364.467 762.012C364.331 762.286 364.193 762.491 364.085 762.631C364.031 762.701 363.985 762.755 363.95 762.793C363.932 762.812 363.918 762.827 363.907 762.838C363.901 762.844 363.896 762.848 363.893 762.852L363.888 762.857L363.886 762.859L363.885 762.859C363.885 762.86 363.884 762.86 363.5 762.611L363.884 762.86C363.707 763.025 363.392 763.047 363.18 762.91C362.969 762.773 362.939 762.529 363.113 762.364C363.114 762.364 363.115 762.363 363.116 762.362C363.119 762.359 363.126 762.352 363.136 762.341C363.156 762.319 363.188 762.283 363.228 762.231C363.307 762.128 363.419 761.963 363.533 761.733C363.761 761.272 364 760.541 364 759.5C364 758.459 363.761 757.728 363.533 757.267C363.419 757.037 363.307 756.872 363.228 756.769C363.188 756.717 363.156 756.681 363.136 756.659C363.126 756.648 363.119 756.641 363.116 756.638C363.115 756.637 363.114 756.636 363.113 756.635"

private const val SVG_VOL_WAVE_3_PATH =
    "M366.18 755.116C366.392 754.939 366.707 754.968 366.884 755.18L366.5 755.5C366.884 755.18 366.884 755.18 366.884 755.18L366.885 755.181L366.886 755.182L366.888 755.184L366.893 755.19C366.896 755.195 366.901 755.201 366.907 755.208C366.918 755.223 366.932 755.242 366.95 755.266C366.985 755.315 367.031 755.384 367.085 755.474C367.193 755.654 367.331 755.917 367.467 756.271C367.739 756.978 368 758.039 368 759.5C368 760.961 367.739 762.022 367.467 762.729C367.331 763.083 367.193 763.346 367.085 763.526C367.031 763.616 366.985 763.685 366.95 763.734C366.932 763.758 366.918 763.777 366.907 763.792C366.901 763.799 366.896 763.805 366.893 763.81L366.888 763.816L366.886 763.818L366.885 763.819C366.885 763.819 366.884 763.82 366.5 763.5L366.884 763.82C366.707 764.032 366.392 764.061 366.18 763.884C365.969 763.708 365.939 763.395 366.113 763.183C366.113 763.183 366.115 763.181 366.116 763.18C366.119 763.175 366.126 763.166 366.136 763.152C366.156 763.125 366.188 763.078 366.228 763.012C366.307 762.879 366.419 762.667 366.533 762.37C366.761 761.778 367 760.839 367 759.5C367 758.161 366.761 757.222 366.533 756.63C366.419 756.333 366.307 756.121 366.228 755.989C366.188 755.922 366.156 755.875 366.136 755.848C366.126 755.834 366.119 755.825 366.116 755.82C366.115 755.819 366.113 755.817 366.113 755.817"

private const val SVG_QUOTE_PATH =
    "M148.273 813.719C149.324 812.578 150.916 812 153.003 812H153.753V814.114L153.15 814.235C152.123 814.441 151.408 814.845 151.026 815.438C150.826 815.758 150.713 816.124 150.697 816.5H153.003C153.202 816.5 153.392 816.579 153.533 816.72C153.674 816.86 153.753 817.051 153.753 817.25V822.5C153.753 823.327 153.08 824 152.253 824H147.754C147.556 824 147.365 823.921 147.224 823.78C147.084 823.64 147.005 823.449 147.005 823.25V819.5L147.007 817.311C147 817.228 146.858 815.255 148.273 813.719ZM160.5 824H156.002C155.803 824 155.612 823.921 155.472 823.78C155.331 823.64 155.252 823.449 155.252 823.25V819.5L155.254 817.311C155.248 817.228 155.105 815.255 156.52 813.719C157.572 812.578 159.164 812 161.25 812H162V814.114L161.397 814.235C160.37 814.441 159.655 814.845 159.273 815.438C159.074 815.758 158.96 816.124 158.945 816.5H161.25C161.449 816.5 161.64 816.579 161.78 816.72C161.921 816.86 162 817.051 162 817.25V822.5C162 823.327 161.327 824 160.5 824Z"

private const val SVG_QUEUE_TRI_PATH =
    "M203.128 815.892C203.724 815.583 204.493 816.077 206.03 817.066C207.568 818.054 208.336 818.549 208.394 819.278C208.4 819.36 208.4 819.442 208.394 819.523C208.336 820.253 207.568 820.747 206.03 821.736C204.493 822.724 203.724 823.218 203.128 822.909C203.061 822.874 202.997 822.833 202.937 822.786C202.399 822.366 202.398 821.378 202.398 819.401C202.398 817.424 202.399 816.435 202.937 816.015C202.997 815.968 203.061 815.927 203.128 815.892Z"

private const val SVG_DOT_1_PATH =
    "M243.085 819.668C243.955 819.668 244.668 818.955 244.668 818.085C244.668 817.214 243.955 816.501 243.085 816.501C242.214 816.501 241.501 817.214 241.501 818.085C241.501 818.955 242.214 819.668 243.085 819.668Z"

private const val SVG_DOT_2_PATH =
    "M248.624 819.668C249.495 819.668 250.207 818.955 250.207 818.085C250.207 817.214 249.495 816.501 248.624 816.501C247.753 816.501 247.04 817.214 247.04 818.085C247.04 818.955 247.753 819.668 248.624 819.668Z"

private const val SVG_DOT_3_PATH =
    "M254.167 819.668C255.037 819.668 255.75 818.955 255.75 818.085C255.75 817.214 255.037 816.501 254.167 816.501C253.296 816.501 252.583 817.214 252.583 818.085C252.583 818.955 253.296 819.668 254.167 819.668Z"
