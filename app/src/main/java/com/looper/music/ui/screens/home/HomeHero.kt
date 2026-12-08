package com.looper.music.ui.screens.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.LooperAssetIcon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.ArtworkBox
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun HomeHero(
    songs: List<SongEntity>,
    topArtists: List<ArtistEntity>,
    weeklyMixSongs: List<SongEntity>,
    onPlayTodayMix: () -> Unit,
    onPlayArtistPick: (ArtistEntity) -> Unit,
    onPlayWeeklyMix: () -> Unit,
    onSurpriseMe: (SongEntity) -> Unit,
    onTileSongClick: (SongEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val heroHeight = statusBarTop + 361.dp
    val pagerState = rememberPagerState(initialPage = 400, pageCount = { Int.MAX_VALUE })

    // Auto-advance every 12s
    LaunchedEffect(pagerState.currentPage) {
        delay(12_000L)
        pagerState.animateScrollToPage(pagerState.currentPage + 1)
    }

    var surpriseIndex by remember(songs.size) { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.White,
                            0.45f to Color.White,
                            0.70f to Color.White.copy(alpha = 0.72f),
                            0.86f to Color.White.copy(alpha = 0.25f),
                            0.95f to Color.Transparent,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) { page ->
            when (page % 4) {
                0 -> TodayMixCard(
                    songs = songs,
                    onPlay = onPlayTodayMix,
                    onTileClick = onTileSongClick,
                )
                1 -> ArtistPickCard(
                    artist = topArtists.firstOrNull(),
                    fallbackSong = songs.firstOrNull(),
                    onPlay = { artist -> onPlayArtistPick(artist) },
                    onFallbackPlay = onPlayTodayMix,
                )
                2 -> WeeklyMixCard(
                    weeklySongs = weeklyMixSongs.ifEmpty { songs.take(30) },
                    onPlay = onPlayWeeklyMix,
                )
                else -> SurpriseMeCard(
                    songs = songs,
                    featuredIndex = surpriseIndex,
                    onRollDice = {
                        if (songs.isNotEmpty()) {
                            surpriseIndex = (surpriseIndex + 1 + (songs.indices.random())) % songs.size
                            onSurpriseMe(songs[surpriseIndex])
                        }
                    },
                )
            }
        }

        // Pager indicator dots
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val active = pagerState.currentPage % 4
            repeat(4) { idx ->
                Box(
                    modifier = Modifier
                        .size(width = if (idx == active) 18.dp else 6.dp, height = 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (idx == active) Color.White else Color.White.copy(alpha = 0.35f),
                        ),
                )
            }
        }
    }
}

@Composable
private fun TodayMixCard(
    songs: List<SongEntity>,
    onPlay: () -> Unit,
    onTileClick: (SongEntity) -> Unit,
) {
    val uniqueArtSongs = remember(songs) {
        songs.filter { !it.artPath.isNullOrBlank() }.distinctBy { it.artPath }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0A))) {
        if (uniqueArtSongs.size >= 6) {
            // Tilted (-30°) 7x8 album-cover grid wall
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .rotate(-30f)
                    .offset(x = (-40).dp, y = (-60).dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    repeat(7) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            repeat(8) { col ->
                                val song = uniqueArtSongs[(row * 8 + col) % uniqueArtSongs.size]
                                ArtworkBox(
                                    artPath = song.artPath,
                                    contentDescription = song.title,
                                    size = 81.dp,
                                    cornerRadius = 4.dp,
                                    modifier = Modifier.clickable { onTileClick(song) },
                                )
                            }
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f)),
            )
        } else {
            val cover = songs.firstOrNull { !it.artPath.isNullOrBlank() }?.artPath
            if (!cover.isNullOrBlank()) {
                AsyncImage(
                    model = if (cover.startsWith("http")) cover else File(cover),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(40.dp)
                        .alpha(0.65f),
                )
            }
        }

        HeroCardContent(
            eyebrow = "MADE FOR YOU",
            title = "Today Mix",
            subtitle = "${songs.size} tracks in your library",
            onPlay = onPlay,
        )
    }
}

@Composable
private fun ArtistPickCard(
    artist: ArtistEntity?,
    fallbackSong: SongEntity?,
    onPlay: (ArtistEntity) -> Unit,
    onFallbackPlay: () -> Unit,
) {
    val art = artist?.artPath ?: fallbackSong?.artPath
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0E0E12))) {
        if (!art.isNullOrBlank()) {
            AsyncImage(
                model = if (art.startsWith("http")) art else File(art),
                contentDescription = artist?.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(18.dp)
                    .alpha(0.60f),
            )
        }
        HeroCardContent(
            eyebrow = "ARTIST PICK",
            title = artist?.name ?: "Top Artist",
            subtitle = artist?.let { "${it.songCount} songs" } ?: "Your most played",
            onPlay = {
                if (artist != null) onPlay(artist) else onFallbackPlay()
            },
        )
    }
}

@Composable
private fun WeeklyMixCard(
    weeklySongs: List<SongEntity>,
    onPlay: () -> Unit,
) {
    val cover = weeklySongs.firstOrNull { !it.artPath.isNullOrBlank() }?.artPath
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF101410))) {
        if (!cover.isNullOrBlank()) {
            AsyncImage(
                model = if (cover.startsWith("http")) cover else File(cover),
                contentDescription = "Weekly Mix",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(26.dp)
                    .alpha(0.62f),
            )
        }
        HeroCardContent(
            eyebrow = "LAST 7 DAYS",
            title = "Weekly Mix",
            subtitle = "${weeklySongs.size} top tracks",
            onPlay = onPlay,
        )
    }
}

@Composable
private fun SurpriseMeCard(
    songs: List<SongEntity>,
    featuredIndex: Int,
    onRollDice: () -> Unit,
) {
    val song = songs.getOrNull(featuredIndex) ?: songs.firstOrNull()
    val scope = rememberCoroutineScope()
    val spinAnim = remember { Animatable(0f) }
    val hopAnim = remember { Animatable(1f) }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF120E14))) {
        if (!song?.artPath.isNullOrBlank()) {
            AsyncImage(
                model = if (song!!.artPath!!.startsWith("http")) song.artPath else File(song.artPath!!),
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.72f),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 24.dp, vertical = 36.dp),
        ) {
            Text(
                text = "SURPRISE ME!",
                fontFamily = AppFonts.family(AppFonts.STACK_SANS_TEXT),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.72f),
                letterSpacing = 1.2.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = song?.title ?: "Shuffle Library",
                fontFamily = AppFonts.family(AppFonts.STACK_SANS_TEXT),
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))

            // _DiceButton (49x49 circle)
            Box(
                modifier = Modifier
                    .size(49.dp)
                    .graphicsLayer {
                        scaleX = hopAnim.value
                        scaleY = hopAnim.value
                        shadowElevation = 16.dp.toPx()
                        shape = CircleShape
                        clip = false
                    }
                    .clip(CircleShape)
                    .background(Color(0xFFE9E9E9))
                    .clickable {
                        scope.launch {
                            launch {
                                spinAnim.snapTo(0f)
                                spinAnim.animateTo(
                                    targetValue = 360f,
                                    animationSpec = tween(
                                        durationMillis = 750,
                                        easing = { t ->
                                            val t1 = t - 1f
                                            t1 * t1 * ((1.6f + 1f) * t1 + 1.6f) + 1f
                                        },
                                    ),
                                )
                            }
                            launch {
                                hopAnim.animateTo(1.18f, tween(180))
                                hopAnim.animateTo(1f, tween(220))
                            }
                        }
                        onRollDice()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Casino,
                    contentDescription = "Roll Dice",
                    tint = Color(0xFF1D1D1D),
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = spinAnim.value },
                )
            }
        }
    }
}

@Composable
private fun HeroCardContent(
    eyebrow: String,
    title: String,
    subtitle: String,
    onPlay: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 24.dp, vertical = 36.dp),
        ) {
            Text(
                text = eyebrow,
                fontFamily = AppFonts.family(AppFonts.STACK_SANS_TEXT),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.72f),
                letterSpacing = 1.2.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = title,
                fontFamily = AppFonts.family(AppFonts.STACK_SANS_TEXT),
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .height(49.dp)
                    .widthIn(min = 114.dp)
                    .clip(RoundedCornerShape(AppRadius.full))
                    .background(Color(0xFFE9E9E9))
                    .clickable(onClick = onPlay)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                LooperAssetIcon(
                    assetPath = AppIcons.play,
                    contentDescription = "Play",
                    tint = Color(0xFF1D1D1D),
                    size = 22.dp,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Play",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1D1D1D),
                )
            }
        }
    }
}
