package com.looper.music.ui.screens.home

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.looper.music.R
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.motion.LocalAnimationActive
import com.looper.music.core.motion.PauseWhenOffscreen
import com.looper.music.core.theme.AppAssets
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperAvatarIcon
import com.looper.music.core.utils.Motion
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.OptimizedImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.random.Random

// Design frame: 402 wide, status bar 44, artwork fades out by y = 405.
private val HERO_BELOW_STATUS_BAR = (405 - 44).dp
private const val AUTO_ADVANCE_INTERVAL_MS = 12_000L
private const val MIX_TILE_DP = 81f
private const val MIX_PITCH_DP = 92f
private const val MIX_COLS = 7
private const val MIX_ROWS = 8
private const val MIX_TILES = MIX_COLS * MIX_ROWS

private val ARTIST_SPLIT_REGEX = Regex("[,&]| feat\\.")

private fun placeholderArtist(name: String): Boolean {
    val n = name.lowercase()
    return n.contains("unknown") || n.startsWith("various artist")
}

private fun loopDistance(page: Float, index: Int, n: Int): Float {
    if (n < 2) return 0f
    var d = (page - index) % n
    if (d < 0f) d += n
    if (d > n / 2f) d -= n
    return d
}

private data class HeroPicksData(
    val weekly: List<SongEntity>,
    val artistName: String?,
    val artistSongs: List<SongEntity>,
    val artistImagePath: String?,
    val artistImageUrl: String?,
)

private enum class HeroCardKind {
    TodayMix,
    ArtistPick,
    WeeklyMix,
    SurpriseMe,
    Empty,
}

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
    mix: List<SongEntity> = songs,
    stretchPx: Float = 0f,
    onPlayCover: ((queue: List<SongEntity>, index: Int) -> Unit)? = null,
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val heroHeight = statusBarTop + HERO_BELOW_STATUS_BAR
    val density = LocalDensity.current
    val stretchDp = with(density) { stretchPx.coerceAtLeast(0f).toDp() }
    val reducedMotion = Motion.reducedOf()

    val picks = remember(songs, topArtists, weeklyMixSongs) {
        val weekAgoMs = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
        val computedWeekly = songs
            .filter { (it.lastPlayed ?: 0L) >= weekAgoMs }
            .sortedByDescending { it.playCount }
            .take(30)
        val weekly = when {
            computedWeekly.size >= 4 -> computedWeekly
            weeklyMixSongs.size >= 4 -> weeklyMixSongs.take(30)
            else -> emptyList()
        }

        val plays = mutableMapOf<String, Int>()
        val counts = mutableMapOf<String, Int>()
        for (s in songs) {
            val a = s.artist?.split(ARTIST_SPLIT_REGEX)?.firstOrNull()?.trim()
            if (a.isNullOrEmpty() || placeholderArtist(a)) continue
            counts[a] = (counts[a] ?: 0) + 1
            if (s.playCount > 0) plays[a] = (plays[a] ?: 0) + s.playCount
        }
        val topNames = plays.keys
            .filter { (counts[it] ?: 0) >= 3 }
            .sortedByDescending { plays[it] ?: 0 }
        val chosenName = if (topNames.isNotEmpty()) {
            topNames[Random.nextInt(min(5, topNames.size))]
        } else {
            null
        }
        val artistSongs = if (chosenName == null) {
            emptyList()
        } else {
            songs.filter { it.artist?.startsWith(chosenName) == true }
                .sortedByDescending { it.playCount }
                .let { if (it.size >= 3) it else emptyList() }
        }
        val matchedArtist = chosenName?.let { name ->
            topArtists.firstOrNull { it.name == name }
        }
        var artistPath: String? = null
        var artistUrl: String? = null
        if (matchedArtist != null) {
            val img = matchedArtist.artistImageUrl
            if (!img.isNullOrEmpty()) {
                if (img.startsWith("http")) artistUrl = img else artistPath = img
            } else if (!matchedArtist.artPath.isNullOrEmpty()) {
                artistPath = matchedArtist.artPath
            }
        }
        if (artistPath == null && artistUrl == null && artistSongs.isNotEmpty()) {
            artistPath = artistSongs.firstOrNull { !it.artPath.isNullOrBlank() }?.artPath
        }

        HeroPicksData(
            weekly = weekly,
            artistName = chosenName,
            artistSongs = artistSongs,
            artistImagePath = artistPath,
            artistImageUrl = artistUrl,
        )
    }

    fun pickSurprise(pool: List<SongEntity>): SongEntity? {
        val withArt = pool.filter { !it.artPath.isNullOrBlank() }
        if (withArt.isEmpty()) return null
        return withArt[Random.nextInt(withArt.size)]
    }

    var surprise by remember(songs) { mutableStateOf(pickSurprise(songs)) }
    if (surprise != null && songs.none { it.path == surprise?.path }) {
        surprise = pickSurprise(songs)
    }

    val wallSongs = remember(mix, songs) {
        val seen = HashSet<String>()
        val out = ArrayList<SongEntity>(MIX_TILES)
        for (s in mix + songs) {
            val art = s.artPath
            if (art.isNullOrBlank() || !seen.add(art)) continue
            out.add(s)
            if (out.size == MIX_TILES) break
        }
        out
    }

    val hasMix = mix.isNotEmpty()
    val hasArtist = picks.artistSongs.isNotEmpty() && picks.artistName != null
    val hasWeekly = picks.weekly.isNotEmpty()
    val hasSurprise = surprise != null

    val cards = remember(hasMix, hasArtist, hasWeekly, hasSurprise) {
        buildList {
            if (hasMix) add(HeroCardKind.TodayMix)
            if (hasArtist) add(HeroCardKind.ArtistPick)
            if (hasWeekly) add(HeroCardKind.WeeklyMix)
            if (hasSurprise) add(HeroCardKind.SurpriseMe)
            if (isEmpty()) add(HeroCardKind.Empty)
        }
    }

    val pageCount = if (cards.size < 2) 1 else Int.MAX_VALUE
    val initialPage = if (cards.size < 2) 0 else 12000 - (12000 % cards.size)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pageCount })
    var weeklyTurn by remember { mutableIntStateOf(0) }
    var lastCardIndex by remember { mutableIntStateOf(0) }
    var interactionRevision by remember { mutableIntStateOf(0) }

    LaunchedEffect(pagerState.settledPage, cards.size) {
        if (cards.size > 1) {
            val idx = pagerState.settledPage % cards.size
            if (idx != lastCardIndex) {
                lastCardIndex = idx
                if (cards[idx] == HeroCardKind.WeeklyMix) {
                    weeklyTurn++
                }
            }
        }
    }

    LaunchedEffect(pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress) {
            interactionRevision++
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var lifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            lifecycleResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    PauseWhenOffscreen(modifier = modifier.fillMaxWidth().height(heroHeight)) { isVisible ->
        val animActive = LocalAnimationActive.current
        LaunchedEffect(isVisible, animActive, lifecycleResumed, cards.size, reducedMotion, interactionRevision) {
            if (!isVisible || !animActive || !lifecycleResumed || cards.size < 2 || reducedMotion) {
                return@LaunchedEffect
            }
            while (true) {
                delay(AUTO_ADVANCE_INTERVAL_MS)
                val next = pagerState.currentPage + 1
                pagerState.animateScrollToPage(
                    page = next,
                    animationSpec = tween(
                        durationMillis = AppDurations.extraLong1,
                        easing = AppCurves.inOutCubic,
                    ),
                )
            }
        }

        val fractionalPage = pagerState.currentPage + pagerState.currentPageOffsetFraction

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthPx = with(density) { maxWidth.toPx() }
            val heroSizePx = with(density) { Size(maxWidth.toPx(), maxHeight.toPx()) }

            // Artwork stack stretched up into pull-down overscroll and faded seamlessly at bottom
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroHeight + stretchDp)
                    .offset(y = -stretchDp)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        val insetPx = 2.dp.toPx()
                        clipRect(bottom = (size.height - insetPx).coerceAtLeast(0f)) {
                            this@drawWithContent.drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.White,
                                    0.45f to Color(0xE6FFFFFF),
                                    0.70f to AppColors.White50,
                                    0.86f to AppColors.White12,
                                    0.95f to AppColors.WhiteClear,
                                    1f to AppColors.WhiteClear,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    },
            ) {
                cards.forEachIndexed { i, kind ->
                    val d = if (cards.size < 2) 0f else loopDistance(fractionalPage, i, cards.size).coerceIn(-1f, 1f)
                    BlurSlide(d = d, widthPx = widthPx, maxBlur = 26f, drift = 0.18f) {
                        when (kind) {
                            HeroCardKind.TodayMix -> MixBackground(songs = wallSongs)
                            HeroCardKind.ArtistPick -> CoverBackground(
                                imagePath = picks.artistImagePath,
                                imageUrl = picks.artistImageUrl,
                            )
                            HeroCardKind.WeeklyMix -> {
                                val withArt = picks.weekly.filter { !it.artPath.isNullOrBlank() }
                                val weeklyCover = if (withArt.isNotEmpty()) {
                                    withArt[weeklyTurn % withArt.size]
                                } else {
                                    picks.weekly.first()
                                }
                                AnimatedContent(
                                    targetState = weeklyCover.path,
                                    transitionSpec = {
                                        fadeIn(tween(AppDurations.long4, easing = AppCurves.easeOut)) togetherWith
                                            fadeOut(tween(AppDurations.long4, easing = AppCurves.easeIn))
                                    },
                                    label = "weeklyCoverSwap",
                                ) { _ ->
                                    CoverBackground(imagePath = weeklyCover.artPath)
                                }
                            }
                            HeroCardKind.SurpriseMe -> {
                                val currentSurprise = surprise
                                AnimatedContent(
                                    targetState = currentSurprise?.path,
                                    transitionSpec = {
                                        fadeIn(tween(AppDurations.long4, easing = AppCurves.easeOut)) togetherWith
                                            fadeOut(tween(AppDurations.long4, easing = AppCurves.easeIn))
                                    },
                                    label = "surpriseCoverSwap",
                                ) { _ ->
                                    CoverBackground(imagePath = currentSurprise?.artPath)
                                }
                            }
                            HeroCardKind.Empty -> MixBackground(songs = emptyList())
                        }
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                userScrollEnabled = cards.size > 1,
                modifier = Modifier.fillMaxSize(),
            ) { pageIndex ->
                val i = if (cards.size < 2) 0 else pageIndex % cards.size
                val d = if (cards.size < 2) 0f else (fractionalPage - pageIndex).coerceIn(-1f, 1f)
                val absD = abs(d)
                val frontAlpha = (1f - absD * 1.3f).coerceIn(0f, 1f)
                val frontBlurModifier = if (absD > 0.002f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.blur((absD * 12f).dp)
                } else {
                    Modifier
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(frontBlurModifier)
                        .alpha(frontAlpha),
                ) {
                    when (cards[i]) {
                        HeroCardKind.TodayMix -> HeroPage(
                            title = stringResource(R.string.homeTodayMix),
                            subtitle = stringResource(R.string.homeTodayMixDesc),
                            actionAtBottom = true,
                            onTapBackground = if (wallSongs.size < 6) {
                                null
                            } else {
                                { at ->
                                    val tile = tileAt(at, heroSizePx)
                                    if (tile != null) {
                                        val idx = tile % wallSongs.size
                                        if (onPlayCover != null) {
                                            onPlayCover(wallSongs, idx)
                                        } else {
                                            onTileSongClick(wallSongs[idx])
                                        }
                                    }
                                }
                            },
                            action = {
                                PlayPill(
                                    label = stringResource(R.string.play),
                                    onTap = onPlayTodayMix,
                                )
                            },
                        )
                        HeroCardKind.ArtistPick -> HeroPage(
                            title = picks.artistName.orEmpty(),
                            subtitle = stringResource(R.string.homeArtistPick),
                            actionAtBottom = true,
                            action = {
                                PlayPill(
                                    label = stringResource(R.string.play),
                                    onTap = {
                                        val shuffled = picks.artistSongs.shuffled()
                                        if (onPlayCover != null) {
                                            onPlayCover(shuffled, 0)
                                        } else {
                                            val matched = topArtists.firstOrNull { it.name == picks.artistName }
                                            if (matched != null) {
                                                onPlayArtistPick(matched)
                                            } else if (shuffled.isNotEmpty()) {
                                                onTileSongClick(shuffled.first())
                                            }
                                        }
                                    },
                                )
                            },
                        )
                        HeroCardKind.WeeklyMix -> HeroPage(
                            title = stringResource(R.string.homeWeeklyMix),
                            subtitle = stringResource(R.string.homeWeeklyMixDesc),
                            actionAtBottom = true,
                            action = {
                                PlayPill(
                                    label = stringResource(R.string.play),
                                    onTap = {
                                        val shuffled = picks.weekly.shuffled()
                                        if (onPlayCover != null) {
                                            onPlayCover(shuffled, 0)
                                        } else {
                                            onPlayWeeklyMix()
                                        }
                                    },
                                )
                            },
                        )
                        HeroCardKind.SurpriseMe -> HeroPage(
                            title = stringResource(R.string.homeSurpriseMe),
                            subtitle = stringResource(R.string.homeSurpriseMeDesc),
                            actionAtBottom = false,
                            action = {
                                DiceButton(
                                    label = stringResource(R.string.homeSurpriseMe),
                                    onTap = {
                                        val currentPick = surprise
                                        if (currentPick != null) {
                                            onSurpriseMe(currentPick)
                                        }
                                        surprise = pickSurprise(songs)
                                    },
                                )
                            },
                        )
                        HeroCardKind.Empty -> HeroPage(
                            title = stringResource(R.string.homeTodayMix),
                            subtitle = stringResource(R.string.homeHeroEmptyDesc),
                            action = {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BlurSlide(
    d: Float,
    widthPx: Float,
    maxBlur: Float,
    drift: Float,
    content: @Composable () -> Unit,
) {
    val a = abs(d)
    val blurModifier = if (a > 0.002f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur((a * maxBlur).dp)
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = (1f - a).coerceIn(0f, 1f)
                translationX = -d * widthPx * drift
                val scale = 1f + 0.06f * a
                scaleX = scale
                scaleY = scale
            }
            .then(blurModifier),
    ) {
        content()
    }
}

@Composable
private fun DiceButton(
    label: String,
    onTap: () -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val reducedMotion = Motion.reducedOf()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val squeeze by animateFloatAsState(
        targetValue = if (isPressed) 0.9f else 1f,
        animationSpec = tween(
            durationMillis = if (isPressed) AppDurations.short2 else AppDurations.medium1,
            easing = AppCurves.easeOut,
        ),
        label = "dicePressSqueeze",
    )
    val rollAnim = remember { Animatable(0f) }
    val hopAnim = remember { Animatable(1f) }
    val overshootBezier = AppCurves.overshoot

    Box(
        modifier = Modifier
            .size(49.dp)
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .graphicsLayer {
                scaleX = squeeze
                scaleY = squeeze
            }
            .shadow(
                elevation = 16.dp,
                shape = CircleShape,
                ambientColor = Color(0x40000000),
                spotColor = Color(0x40000000),
            )
            .clip(CircleShape)
            .background(kHomeHeroButton)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                TouchHaptics.medium(view)
                if (!reducedMotion) {
                    scope.launch {
                        launch {
                            rollAnim.snapTo(0f)
                            rollAnim.animateTo(
                                targetValue = 360f,
                                animationSpec = tween(
                                    durationMillis = 750,
                                    easing = overshootBezier,
                                ),
                            )
                        }
                        launch {
                            hopAnim.snapTo(1f)
                            hopAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = keyframes {
                                    durationMillis = 750
                                    1f at 0
                                    1.18f at 262
                                    1f at 750 using overshootBezier
                                },
                            )
                        }
                    }
                }
                onTap()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                val h = hopAnim.value
                scaleX = h
                scaleY = h
                rotationZ = rollAnim.value
            },
        ) {
            HomeIcons.Dice(width = 20.dp)
        }
    }
}

/**
 * Home's logo and profile buttons, pinned at the top over a blur
 * that fades out downwards (and the soft shade that keeps them readable).
 */
@Composable
fun HomeTopBar(
    scrollOffsetPx: Float,
    isOnlineMode: Boolean,
    navbarStyle: NavbarStyle,
    profilePhotoPath: String?,
    onToggleOnlineMode: () -> Unit,
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    blur: Boolean = true,
    statusBarBlurSigma: Float = 3f,
    selectedAvatarAsset: String = AppAssets.defaultAvatar,
    avatarDynamicColor: Boolean = false,
    showHeaderProfilePhoto: Boolean = false,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val accent = MaterialTheme.colorScheme.primary
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val tuckDistancePx = with(density) { 120.dp.toPx() }
    val rawFraction = (scrollOffsetPx / tuckDistancePx).coerceIn(0f, 1f)
    val t = AppCurves.easeOut.transform(rawFraction)
    val tuckShift = 20.dp
    val rowTop = top + 16.dp - tuckShift * t
    val barHeight = lerp(top + 110.dp, rowTop + 42.dp + 22.dp, t)

    val frostTint = AppColors.White5
    val quantizedSigma = statusBarBlurSigma * (ceil(t * 4f) / 4f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight),
    ) {
        if (blur && t > 0f && quantizedSigma > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .blur(quantizedSigma.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = if (blur) {
                        Brush.verticalGradient(
                            0f to lerp(AppColors.Black35, frostTint, t),
                            0.7f to lerp(Color(0x1A000000), frostTint, t),
                            1f to AppColors.WhiteClear,
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to lerp(AppColors.Black35, Color(0xF2000000), t),
                            0.6f to lerp(Color(0x26000000), Color(0xB3000000), t),
                            1f to Color(0x00000000),
                        )
                    },
                ),
        )

        val fill = AppColors.Black20
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = rowTop, start = 21.dp, end = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectedAvatarAsset == AppAssets.defaultAvatar) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Looper"
                        }
                        .clip(CircleShape)
                        .background(fill)
                        .clickable {
                            TouchHaptics.light(view)
                            onToggleOnlineMode()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    HomeIcons.Logo()
                }
            } else {
                Box(
                    modifier = Modifier
                        .height(42.dp)
                        .clickable {
                            TouchHaptics.light(view)
                            onToggleOnlineMode()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    LooperAvatarIcon(
                        assetFileName = selectedAvatarAsset,
                        accent = if (avatarDynamicColor) accent else null,
                        size = 38.dp,
                        maxWidth = 130.dp,
                        onlineActive = isOnlineMode,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            if (navbarStyle == NavbarStyle.Classic) {
                HomeRoundButton(
                    size = 42.dp,
                    color = fill,
                    semanticLabel = stringResource(R.string.search),
                    onTap = {
                        TouchHaptics.light(view)
                        onSearchClick()
                    },
                ) {
                    HomeIcons.Search()
                }
                Spacer(Modifier.width(AppSpacing.s6))
            }

            HomeRoundButton(
                size = 42.dp,
                color = fill,
                semanticLabel = stringResource(R.string.account),
                onTap = {
                    TouchHaptics.light(view)
                    onProfileClick()
                },
            ) {
                if (showHeaderProfilePhoto && !profilePhotoPath.isNullOrBlank()) {
                    val model: Any = if (profilePhotoPath.startsWith("http")) {
                        profilePhotoPath
                    } else {
                        File(profilePhotoPath)
                    }
                    AsyncImage(
                        model = model,
                        contentDescription = stringResource(R.string.account),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape),
                    )
                } else {
                    HomeIcons.Profile()
                }
            }
        }
    }
}

@Composable
private fun HeroPage(
    title: String,
    subtitle: String,
    action: @Composable () -> Unit,
    actionAtBottom: Boolean = false,
    onTapBackground: ((Offset) -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (onTapBackground != null) {
                    Modifier.pointerInput(onTapBackground) {
                        detectTapGestures(onTap = { onTapBackground(it) })
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 25.dp, end = 17.dp, bottom = (405 - 359).dp),
            verticalAlignment = if (actionAtBottom) Alignment.Bottom else Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = homeDisplay(
                        color = Color.White,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        height = (34f * 1.15f).sp,
                    ),
                )
                Spacer(Modifier.height(AppSpacing.s6))
                Text(
                    text = subtitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = homeDisplay(
                        color = kHomeGrey,
                        fontSize = 15.sp,
                        height = (15f * 1.35f).sp,
                    ),
                    modifier = Modifier.widthIn(max = 230.dp),
                )
            }
            Spacer(Modifier.width(AppSpacing.s12))
            action()
        }
    }
}

@Composable
private fun PlayPill(
    label: String,
    onTap: () -> Unit,
) {
    val view = LocalView.current
    Row(
        modifier = Modifier
            .height(49.dp)
            .widthIn(min = 114.dp)
            .clip(CircleShape)
            .background(kHomeHeroButton)
            .clickable {
                TouchHaptics.medium(view)
                onTap()
            }
            .padding(horizontal = AppSpacing.s28),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        HomeIcons.Play()
        Spacer(Modifier.width(AppSpacing.s10))
        Text(
            text = label,
            style = homeDisplay(
                color = kHomeHeroButtonInk,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun CoverBackground(
    imagePath: String? = null,
    imageUrl: String? = null,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val side = maxWidth * (442f / 402f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.49f to Color.White,
                            1f to AppColors.WhiteClear,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            OptimizedImage(
                imagePath = imagePath,
                imageUrl = imageUrl,
                width = side,
                height = side,
                fit = ContentScale.Crop,
                modifier = Modifier
                    .requiredSize(side)
                    .offset(y = (-6).dp),
            )
        }
    }
}

/**
 * Which tile (index into the wall) is under [at] in a hero of [sizePx], or
 * null in a gap. Undoes the wall's 30° tilt around the hero's centre.
 */
private fun tileAt(at: Offset, sizePx: Size): Int? {
    val cx = sizePx.width / 2f
    val cy = sizePx.height / 2f
    val vx = at.x - cx
    val vy = at.y - cy
    val c = 0.8660254037844386f
    val s = 0.5f
    val densityScale = sizePx.width / 402f
    val tile = MIX_TILE_DP * densityScale
    val pitch = MIX_PITCH_DP * densityScale
    val w = MIX_COLS * tile + (MIX_COLS - 1) * (pitch - tile)
    val h = MIX_ROWS * tile + (MIX_ROWS - 1) * (pitch - tile)
    val x = vx * c - vy * s + w / 2f
    val y = vx * s + vy * c + h / 2f
    if (x < 0f || y < 0f || x >= w || y >= h) return null
    if (x % pitch >= tile || y % pitch >= tile) return null
    return (y / pitch).toInt() * MIX_COLS + (x / pitch).toInt()
}

@Composable
private fun MixBackground(songs: List<SongEntity>) {
    val covers = remember(songs) { songs.filter { !it.artPath.isNullOrBlank() } }
    if (covers.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF272727)))
        return
    }
    if (covers.size < 6) {
        BlurredCover(imagePath = covers.first().artPath)
        return
    }

    val tileDp = MIX_TILE_DP.dp
    val gapDp = (MIX_PITCH_DP - MIX_TILE_DP).dp
    val totalW = (MIX_COLS * MIX_PITCH_DP).dp
    val totalH = (MIX_ROWS * MIX_PITCH_DP).dp

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { clip = true },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .requiredSize(width = totalW, height = totalH)
                    .graphicsLayer { rotationZ = -30f },
                verticalArrangement = Arrangement.spacedBy(gapDp),
            ) {
                repeat(MIX_ROWS) { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gapDp)) {
                        repeat(MIX_COLS) { c ->
                            val idx = r * MIX_COLS + c
                            val song = covers[idx % covers.size]
                            val shape = RoundedCornerShape(AppRadius.xs)
                            Box(
                                modifier = Modifier
                                    .size(tileDp)
                                    .border(1.dp, AppColors.White5, shape),
                            ) {
                                OptimizedImage(
                                    imagePath = song.artPath,
                                    width = tileDp,
                                    height = tileDp,
                                    borderRadius = shape,
                                    cacheWidth = 180,
                                    cacheHeight = 180,
                                )
                            }
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x66000000)),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x99272727), Color(0x00272727)),
                    ),
                ),
        )
    }
}

@Composable
private fun BlurredCover(imagePath: String?) {
    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(40.dp)
    } else {
        Modifier
    }
    OptimizedImage(
        imagePath = imagePath,
        fit = ContentScale.Crop,
        cacheWidth = 300,
        modifier = Modifier
            .fillMaxSize()
            .then(blurMod),
    )
}
