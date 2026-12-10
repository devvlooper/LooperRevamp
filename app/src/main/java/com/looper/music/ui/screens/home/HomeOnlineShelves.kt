package com.looper.music.ui.screens.home

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.features.online.CollectionKind
import com.looper.music.features.online.MixKind
import com.looper.music.features.online.OnlineCollection
import com.looper.music.features.online.OnlineMood
import com.looper.music.features.online.OnlineParsers
import com.looper.music.features.online.OnlineShelf
import com.looper.music.features.online.OnlineShelfType
import com.looper.music.features.online.OnlineSong
import com.looper.music.features.online.ShelfKind
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.AppSkeleton
import com.looper.music.ui.components.MochyCardRow
import com.looper.music.ui.components.MochyColors
import com.looper.music.ui.components.OptimizedImage
import com.looper.music.ui.components.SongPlaybackOverlay
import com.looper.music.ui.components.skeletonBone
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

private const val DISCOVER_SHELF_TITLE = "Discover new"
private val MIX_RADIO_WORD_REGEX = Regex("\\b(mix|radio)\\b", RegexOption.IGNORE_CASE)
private val SPACE_DOT_REGEX = Regex("[\\s•\\-]+")

@Composable
fun shelfTitleLocalized(shelf: OnlineShelf): String = when (shelf.kind) {
    ShelfKind.DISCOVER -> stringResource(R.string.onlineDiscover)
    ShelfKind.GUEST_QUICK_PICKS -> stringResource(R.string.onlineGuestQuickPicks)
    ShelfKind.GUEST_RADIO -> stringResource(
        R.string.onlineGuestRadio,
        shelf.args.firstOrNull() ?: shelf.title,
    )
    ShelfKind.GUEST_BECAUSE -> stringResource(
        R.string.onlineGuestBecause,
        shelf.args.firstOrNull() ?: shelf.title,
    )
    ShelfKind.GUEST_SIMILAR -> stringResource(
        R.string.onlineGuestSimilar,
        shelf.args.firstOrNull() ?: shelf.title,
    )
    ShelfKind.GUEST_MORE_FROM -> stringResource(
        R.string.onlineGuestMoreFrom,
        shelf.args.firstOrNull() ?: shelf.title,
    )
    ShelfKind.GUEST_TRENDING -> stringResource(
        R.string.onlineGuestTrending,
        shelf.args.firstOrNull() ?: shelf.title,
    )
    ShelfKind.REGULAR -> if (shelf.title == DISCOVER_SHELF_TITLE) {
        stringResource(R.string.onlineDiscover)
    } else {
        shelf.title
    }
}

@Composable
fun collectionSubtitleLocalized(c: OnlineCollection): String? {
    if (c.mixKind != null) {
        val cleanT = OnlineParsers.mixTitle(c).lowercase()
        val rawSub = c.subtitle?.trim()

        fun normalize(s: String): String = s
            .lowercase()
            .replace(MIX_RADIO_WORD_REGEX, "")
            .replace(SPACE_DOT_REGEX, " ")
            .trim()

        val normT = normalize(cleanT)
        val normS = rawSub?.let { normalize(it) } ?: ""
        if (normS.isNotEmpty() && normS != normT && rawSub != null) {
            var sub = rawSub
            if (sub.startsWith("Mix • ")) sub = sub.substring(6).trim()
            if (sub.startsWith("Mix - ")) sub = sub.substring(6).trim()
            if (sub.startsWith("Radio • ")) sub = sub.substring(8).trim()
            return sub
        }
        if (c.artists.isNotEmpty()) {
            return c.artists.take(3).joinToString(", ")
        }
        return when (c.mixKind) {
            MixKind.SONG_RADIO -> stringResource(R.string.onlineMixSongRadio)
            MixKind.ARTIST_RADIO, MixKind.ARTIST_SHUFFLE -> stringResource(R.string.onlineMixArtistRadio)
            MixKind.PERSONAL_MIX -> stringResource(R.string.onlineMixPersonal)
            MixKind.PLAYLIST_RADIO -> stringResource(R.string.onlineMixPlaylistRadio)
            else -> null
        }
    }
    return c.subtitle
}

@Composable
fun OnlineSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    name: String? = null,
    label: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    if (label != null) {
        HomeSectionHeader(
            title = title,
            label = label,
            trailing = trailing,
            modifier = modifier,
        )
    } else {
        val (split, main) = splitShelfTitle(title, name = name)
        HomeSectionHeader(
            title = main,
            label = split,
            trailing = trailing,
            modifier = modifier,
        )
    }
}

@Composable
fun OnlineArt(
    url: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    round: Boolean = false,
    cornerRadius: Dp = 5.dp,
    icon: ImageVector = Icons.Rounded.MusicNote,
) {
    val shape = if (round) CircleShape else RoundedCornerShape(cornerRadius)
    OptimizedImage(
        imageUrl = url,
        width = size,
        height = size,
        borderRadius = shape,
        fit = ContentScale.Crop,
        modifier = modifier,
        placeholder = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.06f), shape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.38f),
                    modifier = Modifier.size(size * 0.35f),
                )
            }
        },
    )
}

@Composable
fun OnlinePlayButton(
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    light: Boolean = false,
    size: Dp = 44.dp,
) {
    val playLabel = stringResource(R.string.play)
    Box(
        modifier = modifier
            .size(size)
            .semantics {
                role = Role.Button
                contentDescription = playLabel
            }
            .clip(CircleShape)
            .background(if (light) Color.White else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = if (light) Color.Black else Color.White,
            modifier = Modifier.size(size * 0.62f),
        )
    }
}

@Composable
private fun TrackShelfActions(
    shelf: OnlineShelf,
    hasViewAll: Boolean,
    onPlayAll: () -> Unit,
    onViewAll: () -> Unit,
) {
    val view = LocalView.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s6),
    ) {
        if (shelf.songs.isNotEmpty()) {
            HomeRoundButton(
                semanticLabel = stringResource(R.string.playAll),
                onTap = {
                    TouchHaptics.light(view)
                    onPlayAll()
                },
            ) {
                HomeSectionPlayIcon()
            }
        }
        if (hasViewAll) {
            HomeViewAllPill(
                label = stringResource(R.string.viewAll),
                onTap = {
                    TouchHaptics.light(view)
                    onViewAll()
                },
            )
        }
    }
}

@Composable
private fun ShelfHeader(
    shelf: OnlineShelf,
    tracks: Boolean = false,
    onPlayAll: () -> Unit,
    onViewAll: () -> Unit,
) {
    val view = LocalView.current
    val total = shelf.songs.size + shelf.collections.size
    val hasViewAll = shelf.moreBrowseId != null || total > 10
    OnlineSectionTitle(
        title = shelfTitleLocalized(shelf),
        name = shelf.args.firstOrNull(),
        trailing = when {
            tracks -> {
                {
                    TrackShelfActions(
                        shelf = shelf,
                        hasViewAll = hasViewAll,
                        onPlayAll = onPlayAll,
                        onViewAll = onViewAll,
                    )
                }
            }
            hasViewAll -> {
                {
                    HomeViewAllPill(
                        label = stringResource(R.string.viewAll),
                        onTap = {
                            TouchHaptics.light(view)
                            onViewAll()
                        },
                    )
                }
            }
            else -> null
        },
    )
}

@Composable
private fun shelfTitleStyle(sizeSp: Float): TextStyle =
    homeDisplay(
        color = Color.White,
        fontSize = sizeSp.sp,
        fontWeight = FontWeight.SemiBold,
    )

@Composable
private fun shelfSubStyle(sizeSp: Float): TextStyle = TextStyle(
    fontFamily = AppFonts.family(AppFonts.JOST),
    color = Color.White.copy(alpha = 0.6f),
    fontSize = sizeSp.sp,
)

@Composable
fun OnlineFeedTopStatus(
    isLoading: Boolean,
    hasShelves: Boolean,
    isOffline: Boolean,
    hasError: Boolean,
    showPersonalize: Boolean,
    onRetry: () -> Unit,
    onOpenPersonalize: () -> Unit,
) {
    val view = LocalView.current
    Column(modifier = Modifier.fillMaxWidth()) {
        if (isOffline) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.s16,
                        top = AppSpacing.s4,
                        end = AppSpacing.s16,
                        bottom = AppSpacing.s8,
                    )
                    .clip(RoundedCornerShape(AppRadius.lg))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(AppRadius.lg))
                    .padding(horizontal = AppSpacing.s14, vertical = AppSpacing.s10),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(AppSpacing.s10))
                Text(
                    text = stringResource(R.string.onlineStatusOffline),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.onlineRefresh),
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(18.dp)
                        .clickable {
                            TouchHaptics.light(view)
                            onRetry()
                        },
                )
            }
        }

        if (isLoading && hasShelves) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s4)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(AppRadius.xxs)),
                trackColor = Color.Transparent,
            )
        }

        if (showPersonalize) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s4)
                    .clip(RoundedCornerShape(AppRadius.xs))
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable(onClick = onOpenPersonalize)
                    .padding(AppSpacing.s16),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                )
                Spacer(Modifier.width(AppSpacing.s12))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.onlinePersonalizeTitle),
                        fontFamily = AppFonts.family(AppFonts.JOST),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.onlinePersonalizeBody),
                        fontFamily = AppFonts.family(AppFonts.JOST),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 13.sp,
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.54f),
                )
            }
        }

        if (hasError && !hasShelves) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.54f),
                )
                Spacer(Modifier.width(AppSpacing.s12))
                Text(
                    text = stringResource(R.string.onlineLoadFailed),
                    fontFamily = AppFonts.family(AppFonts.JOST),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.onlineRefresh))
                }
            }
        }
    }
}

@Composable
fun OnlineShelfSkeleton(
    modifier: Modifier = Modifier,
    round: Boolean = false,
) {
    AppSkeleton(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = AppSpacing.s16, top = AppSpacing.s20, end = AppSpacing.s8, bottom = AppSpacing.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 140.dp, height = 22.dp)
                        .clip(RoundedCornerShape(AppRadius.sm))
                        .skeletonBone(),
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(width = 76.dp, height = 32.dp)
                        .clip(CircleShape)
                        .skeletonBone(),
                )
            }
            LazyRow(
                userScrollEnabled = false,
                contentPadding = PaddingValues(horizontal = AppSpacing.s12),
                modifier = Modifier.height(196.dp),
            ) {
                items(5) {
                    Column(
                        modifier = Modifier
                            .width(140.dp)
                            .padding(AppSpacing.s4),
                        horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(132.dp)
                                .clip(if (round) CircleShape else RoundedCornerShape(12.dp))
                                .skeletonBone(),
                        )
                        Spacer(Modifier.height(AppSpacing.s8))
                        Box(
                            modifier = Modifier
                                .size(width = if (round) 80.dp else 100.dp, height = 13.dp)
                                .clip(RoundedCornerShape(AppRadius.xs))
                                .skeletonBone(),
                        )
                        Spacer(Modifier.height(AppSpacing.s4))
                        Box(
                            modifier = Modifier
                                .size(width = if (round) 60.dp else 70.dp, height = 11.dp)
                                .clip(RoundedCornerShape(AppRadius.xs))
                                .skeletonBone(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OnlineMoodChipsSection(
    moods: List<OnlineMood>,
    activeMood: OnlineMood?,
    isLoading: Boolean,
    isFirstLoad: Boolean,
    onSelectMood: (OnlineMood) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val accent = MaterialTheme.colorScheme.primary

    if (!isFirstLoad && moods.isEmpty()) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.s2, bottom = AppSpacing.s6),
    ) {
        AnimatedContent(
            targetState = isFirstLoad,
            transitionSpec = {
                fadeIn(tween(AppDurations.medium2, easing = AppCurves.standard)) togetherWith
                    fadeOut(tween(AppDurations.medium2, easing = AppCurves.exit))
            },
            label = "onlineMoodChipsSwitch",
        ) { loading ->
            if (loading) {
                AppSkeleton {
                    LazyRow(
                        userScrollEnabled = false,
                        contentPadding = PaddingValues(horizontal = AppSpacing.s12, vertical = AppSpacing.s4),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s8),
                        modifier = Modifier.height(46.dp),
                    ) {
                        items(listOf(76, 88, 80, 92, 74)) { w ->
                            Box(
                                modifier = Modifier
                                    .size(width = w.dp, height = 34.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .skeletonBone(),
                            )
                        }
                    }
                }
            } else if (moods.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = AppSpacing.s12, vertical = AppSpacing.s4),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s8),
                    modifier = Modifier.height(46.dp),
                ) {
                    items(moods, key = { it.title + it.params }) { mood ->
                        val isSelected = activeMood == mood
                        val isRefreshing = isSelected && isLoading
                        val bgColor by animateColorAsState(
                            targetValue = if (isSelected) accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.05f),
                            animationSpec = tween(AppDurations.short4),
                            label = "moodChipBg",
                        )
                        val borderColor by animateColorAsState(
                            targetValue = if (isSelected) accent else Color.White.copy(alpha = 0.12f),
                            animationSpec = tween(AppDurations.short4),
                            label = "moodChipBorder",
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(AppRadius.xxl))
                                .background(bgColor)
                                .border(1.dp, borderColor, RoundedCornerShape(AppRadius.xxl))
                                .clickable {
                                    TouchHaptics.selection(view)
                                    onSelectMood(mood)
                                }
                                .padding(horizontal = AppSpacing.s14, vertical = AppSpacing.s6),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    strokeWidth = 1.8.dp,
                                    color = Color.White,
                                    modifier = Modifier.size(12.dp),
                                )
                                Spacer(Modifier.width(AppSpacing.s6))
                            }
                            Text(
                                text = mood.title,
                                fontFamily = AppFonts.family(AppFonts.JOST),
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.70f),
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OnlineArtistsForYouSection(
    artists: List<OnlineCollection>,
    isLoading: Boolean,
    onArtistClick: (OnlineCollection) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!isLoading && artists.isEmpty()) return
    val density = LocalDensity.current
    val view = LocalView.current

    AnimatedContent(
        targetState = isLoading && artists.isEmpty(),
        transitionSpec = {
            fadeIn(tween(AppDurations.medium2, easing = AppCurves.standard)) togetherWith
                fadeOut(tween(AppDurations.medium2, easing = AppCurves.exit))
        },
        label = "onlineArtistsSwitch",
        modifier = modifier,
    ) { loading ->
        if (loading) {
            AppSkeleton {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = AppSpacing.s16, top = AppSpacing.s20, end = AppSpacing.s8, bottom = AppSpacing.s8),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 130.dp, height = 22.dp)
                                .clip(RoundedCornerShape(AppRadius.sm))
                                .skeletonBone(),
                        )
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .size(width = 76.dp, height = 32.dp)
                                .clip(CircleShape)
                                .skeletonBone(),
                        )
                    }
                    LazyRow(
                        userScrollEnabled = false,
                        contentPadding = PaddingValues(horizontal = AppSpacing.s12),
                        modifier = Modifier.height(120.dp),
                    ) {
                        items(5) {
                            Column(
                                modifier = Modifier.padding(horizontal = AppSpacing.s6),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(modifier = Modifier.size(76.dp).clip(CircleShape).skeletonBone())
                                Spacer(Modifier.height(AppSpacing.s6))
                                Box(modifier = Modifier.size(width = 62.dp, height = 12.dp).clip(RoundedCornerShape(AppRadius.xs)).skeletonBone())
                            }
                        }
                    }
                }
            }
        } else {
            val displayCount = min(20, artists.size)
            val showMore = artists.size >= 15
            val extentPx = with(density) { 98.dp.toPx() }
            ScrollControllerScope { rowState ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    OnlineSectionTitle(
                        title = stringResource(R.string.artistsForYou),
                        trailing = {
                            HomeRowArrows(listState = rowState, extentPx = extentPx)
                        },
                    )
                    LazyRow(
                        state = rowState,
                        flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
                        contentPadding = PaddingValues(horizontal = AppSpacing.s15),
                        modifier = Modifier.height(96.dp),
                    ) {
                        items(displayCount) { i ->
                            val artist = artists[i]
                            Column(
                                modifier = Modifier
                                    .padding(horizontal = AppSpacing.s4)
                                    .width(90.dp)
                                    .clip(RoundedCornerShape(AppRadius.x4l))
                                    .clickable {
                                        TouchHaptics.light(view)
                                        onArtistClick(artist)
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                OnlineArt(
                                    url = artist.thumbnail,
                                    size = 60.dp,
                                    round = true,
                                    icon = Icons.Rounded.Person,
                                )
                                Spacer(Modifier.height(AppSpacing.s10))
                                Text(
                                    text = artist.title,
                                    fontFamily = AppFonts.family(AppFonts.JOST),
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        if (showMore) {
                            item(key = "online_artists_view_all") {
                                ViewAllCircleItem(onTap = {
                                    TouchHaptics.light(view)
                                    onViewAll()
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewAllCircleItem(onTap: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(horizontal = AppSpacing.s4)
            .width(90.dp)
            .clip(RoundedCornerShape(AppRadius.x4l))
            .clickable(onClick = onTap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(AppSpacing.s10))
        Text(
            text = stringResource(R.string.viewAll),
            fontFamily = AppFonts.family(AppFonts.JOST),
            color = Color.White,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun OnlineDisabledHomeFooter(
    onOpenOnlineSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    MochyCardRow(
        margin = PaddingValues(
            start = AppSpacing.s16,
            top = AppSpacing.s24,
            end = AppSpacing.s16,
            bottom = AppSpacing.s8,
        ),
        icon = Icons.Rounded.Cloud,
        title = "${stringResource(R.string.onlineMusic)} is off",
        subtitle = "Enable online mode in Settings to stream and discover music.",
        trailing = {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MochyColors.secondary,
                modifier = Modifier.size(20.dp),
            )
        },
        onTap = {
            TouchHaptics.light(view)
            onOpenOnlineSettings()
        },
        modifier = modifier,
    )
}

@Composable
fun OnlineContinuationFooter(
    hasContinuation: Boolean,
    isLoadingMore: Boolean,
    moreFailed: Boolean,
    onLoadMore: () -> Unit,
) {
    if (!hasContinuation) return
    LaunchedEffect(hasContinuation, moreFailed, isLoadingMore) {
        if (!moreFailed && !isLoadingMore) {
            onLoadMore()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(AppSpacing.s16),
        contentAlignment = Alignment.Center,
    ) {
        if (moreFailed) {
            TextButton(onClick = onLoadMore) {
                Text(stringResource(R.string.onlineLoadMore))
            }
        } else {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
        }
    }
}

/**
 * A titled online shelf rendered using the visual archetype dictated by [shelf.type].
 */
@Composable
fun OnlineShelfView(
    shelf: OnlineShelf,
    currentSongPath: String? = null,
    isPlaying: Boolean = false,
    onPlaySongs: (List<OnlineSong>, Int) -> Unit,
    onSongMore: (OnlineSong) -> Unit = {},
    onOpenCollection: (OnlineCollection) -> Unit,
    onPlayCollection: (OnlineCollection) -> Unit,
    onViewAll: (OnlineShelf) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (shelf.type) {
        OnlineShelfType.HERO_SPOTLIGHT -> HeroSpotlightShelf(
            shelf = shelf,
            onPlaySongs = onPlaySongs,
            onOpenCollection = onOpenCollection,
            onPlayCollection = onPlayCollection,
            onViewAll = { onViewAll(shelf) },
            modifier = modifier,
        )
        OnlineShelfType.MULTI_ROW_TRACKS -> if (shelf.songs.isEmpty()) {
            StandardCardShelf(shelf, onPlaySongs, onSongMore, onOpenCollection, onViewAll, modifier)
        } else {
            MultiRowTrackShelf(
                shelf = shelf,
                currentSongPath = currentSongPath,
                isPlaying = isPlaying,
                onPlaySongs = onPlaySongs,
                onSongMore = onSongMore,
                onViewAll = { onViewAll(shelf) },
                modifier = modifier,
            )
        }
        OnlineShelfType.GENRE_GRID -> GenreGridShelf(
            shelf = shelf,
            onPlaySongs = onPlaySongs,
            onOpenCollection = onOpenCollection,
            onViewAll = { onViewAll(shelf) },
            modifier = modifier,
        )
        OnlineShelfType.ARTIST_CIRCLES -> ArtistCircleShelf(
            shelf = shelf,
            onOpenCollection = onOpenCollection,
            onViewAll = { onViewAll(shelf) },
            modifier = modifier,
        )
        OnlineShelfType.SPEED_DIAL -> if (shelf.songs.size < 9) {
            StandardCardShelf(shelf, onPlaySongs, onSongMore, onOpenCollection, onViewAll, modifier)
        } else {
            SpeedDialShelf(
                shelf = shelf,
                onPlaySongs = onPlaySongs,
                onSongMore = onSongMore,
                onViewAll = { onViewAll(shelf) },
                modifier = modifier,
            )
        }
        OnlineShelfType.VIDEO_CARDS -> if (shelf.songs.isEmpty()) {
            StandardCardShelf(shelf, onPlaySongs, onSongMore, onOpenCollection, onViewAll, modifier)
        } else {
            VideoCardShelf(
                shelf = shelf,
                onPlaySongs = onPlaySongs,
                onSongMore = onSongMore,
                onViewAll = { onViewAll(shelf) },
                modifier = modifier,
            )
        }
        OnlineShelfType.DISCOVER_CARDS -> if (shelf.songs.isEmpty()) {
            StandardCardShelf(shelf, onPlaySongs, onSongMore, onOpenCollection, onViewAll, modifier)
        } else {
            DiscoverCardShelf(
                shelf = shelf,
                onPlaySongs = onPlaySongs,
                onSongMore = onSongMore,
                onViewAll = { onViewAll(shelf) },
                modifier = modifier,
            )
        }
        OnlineShelfType.FEATURED_RELEASE -> if (shelf.collections.isEmpty()) {
            StandardCardShelf(shelf, onPlaySongs, onSongMore, onOpenCollection, onViewAll, modifier)
        } else {
            FeaturedReleaseShelf(
                shelf = shelf,
                onOpenCollection = onOpenCollection,
                onPlayCollection = onPlayCollection,
                onViewAll = { onViewAll(shelf) },
                modifier = modifier,
            )
        }
        OnlineShelfType.PLAYLIST_PREVIEW -> if (shelf.collections.isEmpty()) {
            StandardCardShelf(shelf, onPlaySongs, onSongMore, onOpenCollection, onViewAll, modifier)
        } else {
            PlaylistPreviewShelf(
                shelf = shelf,
                onOpenCollection = onOpenCollection,
                onPlayCollection = onPlayCollection,
                onViewAll = { onViewAll(shelf) },
                modifier = modifier,
            )
        }
        OnlineShelfType.MIX_CARDS -> if (shelf.collections.isEmpty()) {
            StandardCardShelf(shelf, onPlaySongs, onSongMore, onOpenCollection, onViewAll, modifier)
        } else {
            MixCardShelf(
                shelf = shelf,
                onOpenCollection = onOpenCollection,
                onPlayCollection = onPlayCollection,
                onViewAll = { onViewAll(shelf) },
                modifier = modifier,
            )
        }
        OnlineShelfType.STANDARD_CARDS -> StandardCardShelf(
            shelf = shelf,
            onPlaySongs = onPlaySongs,
            onSongMore = onSongMore,
            onOpenCollection = onOpenCollection,
            onViewAll = onViewAll,
            modifier = modifier,
        )
    }
}

@Composable
private fun HeroSpotlightShelf(
    shelf: OnlineShelf,
    onPlaySongs: (List<OnlineSong>, Int) -> Unit,
    onOpenCollection: (OnlineCollection) -> Unit,
    onPlayCollection: (OnlineCollection) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = shelf.songs.size + shelf.collections.size
    val hasViewAll = total > 5 || shelf.moreBrowseId != null
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.toFloat()
    val cardWidth = min(360f, max(260f, screenWidthDp - 64f)).dp
    val shelfHeight = 184.dp
    val rowState = rememberLazyListState()

    Column(modifier = modifier) {
        OnlineSectionTitle(
            title = shelfTitleLocalized(shelf),
            name = shelf.args.firstOrNull(),
            trailing = if (hasViewAll) {
                { HomeViewAllPill(label = stringResource(R.string.viewAll), onTap = onViewAll) }
            } else {
                null
            },
        )
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = AppSpacing.s19),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s14),
            modifier = Modifier.height(shelfHeight),
        ) {
            items(min(10, total)) { i ->
                val isSong = i < shelf.songs.size
                val song = if (isSong) shelf.songs[i] else null
                val col = if (!isSong) shelf.collections[i - shelf.songs.size] else null
                val title = song?.title ?: col?.let { OnlineParsers.mixTitle(it) } ?: ""
                val subtitle = song?.artist ?: col?.let { collectionSubtitleLocalized(it) }.orEmpty()
                val thumb = song?.thumbnail ?: col?.thumbnail
                val isRadio = col?.isRadio ?: (song != null)
                val shape = RoundedCornerShape(AppRadius.xs)

                Box(
                    modifier = Modifier
                        .size(width = cardWidth, height = shelfHeight - 10.dp)
                        .shadow(12.dp, shape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
                        .clip(shape)
                        .clickable {
                            if (song != null) onPlaySongs(shelf.songs, i)
                            else if (col != null) onOpenCollection(col)
                        },
                ) {
                    if (!thumb.isNullOrEmpty()) {
                        val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(30.dp) else Modifier
                        OptimizedImage(
                            imageUrl = thumb,
                            width = cardWidth,
                            height = shelfHeight - 10.dp,
                            fit = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().then(blurMod),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.linearGradient(listOf(Color(0xFF2C1947), Color(0xFF13101E)))),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.72f)),
                                ),
                            ),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(AppSpacing.s12),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.clip(shape)) {
                            OnlineArt(url = thumb, size = 100.dp, cornerRadius = AppRadius.xs)
                            if (isRadio) {
                                RadioBadge(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(AppSpacing.s12))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = title,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = AppFonts.family(AppFonts.JOST),
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            if (subtitle.isNotEmpty()) {
                                Spacer(Modifier.height(AppSpacing.s4))
                                Text(
                                    text = subtitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontFamily = AppFonts.family(AppFonts.JOST),
                                    color = Color.White.copy(alpha = 0.70f),
                                    fontSize = 12.sp,
                                )
                            }
                        }
                        Spacer(Modifier.width(AppSpacing.s8))
                        OnlinePlayButton(
                            light = true,
                            onTap = {
                                if (song != null) onPlaySongs(shelf.songs, i)
                                else if (col != null) onPlayCollection(col)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiRowTrackShelf(
    shelf: OnlineShelf,
    currentSongPath: String?,
    isPlaying: Boolean,
    onPlaySongs: (List<OnlineSong>, Int) -> Unit,
    onSongMore: (OnlineSong) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = shelf.songs.size
    val hasViewAll = total > 12 || shelf.moreBrowseId != null
    val songsPerCol = shelf.itemsPerColumn ?: 4
    val colCount = min(6, ceil(total / songsPerCol.toFloat()).toInt())
    val screenW = LocalConfiguration.current.screenWidthDp.toFloat()
    val columnWidth = min(360f, screenW * 0.88f).dp
    val accent = MaterialTheme.colorScheme.primary
    val rowState = rememberLazyListState()

    Column(modifier = modifier) {
        OnlineSectionTitle(
            title = shelfTitleLocalized(shelf),
            name = shelf.args.firstOrNull(),
            trailing = {
                TrackShelfActions(
                    shelf = shelf,
                    hasViewAll = hasViewAll,
                    onPlayAll = { onPlaySongs(shelf.songs, 0) },
                    onViewAll = onViewAll,
                )
            },
        )
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = AppSpacing.s19),
            modifier = Modifier.height(236.dp),
        ) {
            items(colCount) { colIdx ->
                val startIdx = colIdx * songsPerCol
                val endIdx = min(startIdx + songsPerCol, total)
                Column(
                    modifier = Modifier
                        .width(columnWidth)
                        .padding(end = AppSpacing.s12),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    for (idx in startIdx until endIdx) {
                        val s = shelf.songs[idx]
                        val isCurrent = currentSongPath != null && s.path == currentSongPath
                        val sub = buildString {
                            val a = s.artist.orEmpty()
                            append(a)
                            if (!s.album.isNullOrEmpty() && s.album != s.title) {
                                if (a.isNotEmpty()) append(" • ")
                                append(s.album)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadius.xs))
                                .background(if (isCurrent) accent.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { onPlaySongs(shelf.songs, idx) }
                                .padding(horizontal = AppSpacing.s6, vertical = AppSpacing.s4),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(AppRadius.xs)),
                            ) {
                                OnlineArt(url = s.thumbnail, size = 42.dp, cornerRadius = AppRadius.xs)
                                if (isCurrent) {
                                    SongPlaybackOverlay(isPlaying = isPlaying, indicatorSize = 20.dp)
                                }
                            }
                            Spacer(Modifier.width(AppSpacing.s12))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontFamily = AppFonts.family(AppFonts.JOST),
                                    color = if (isCurrent) accent else Color.White,
                                    fontSize = 16.sp,
                                )
                                if (sub.isNotEmpty()) {
                                    Spacer(Modifier.height(AppSpacing.s2))
                                    Text(
                                        text = sub,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontFamily = AppFonts.family(AppFonts.JOST),
                                        color = if (isCurrent) accent.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.5f),
                                        fontSize = 14.sp,
                                    )
                                }
                            }
                            IconButton(onClick = { onSongMore(s) }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.otherMenu),
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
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
private fun GenreGridShelf(
    shelf: OnlineShelf,
    onPlaySongs: (List<OnlineSong>, Int) -> Unit,
    onOpenCollection: (OnlineCollection) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = shelf.collections.size + shelf.songs.size
    val hasViewAll = total > 10 || shelf.moreBrowseId != null
    val colCount = min(10, ceil(total / 2f).toInt())
    val rowState = rememberLazyListState()

    Column(modifier = modifier) {
        OnlineSectionTitle(
            title = shelfTitleLocalized(shelf),
            name = shelf.args.firstOrNull(),
            trailing = if (hasViewAll) {
                { HomeViewAllPill(label = stringResource(R.string.viewAll), onTap = onViewAll) }
            } else {
                null
            },
        )
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = AppSpacing.s19),
            modifier = Modifier.height(152.dp),
        ) {
            items(colCount) { colIdx ->
                val start = colIdx * 2
                val end = min(start + 2, total)
                Column(
                    modifier = Modifier.padding(end = AppSpacing.s12),
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    for (i in start until end) {
                        val col = if (i < shelf.collections.size) shelf.collections[i] else null
                        val song = if (i >= shelf.collections.size) shelf.songs[i - shelf.collections.size] else null
                        val title = col?.title ?: song?.title.orEmpty()
                        val thumb = col?.thumbnail ?: song?.thumbnail
                        val hue = (abs(title.hashCode()) % 360).toFloat()
                        val solid = Color.hsl(hue, 0.45f, 0.30f, alpha = 0.85f)
                        val shape = RoundedCornerShape(AppRadius.xs)

                        Box(
                            modifier = Modifier
                                .size(width = 170.dp, height = 64.dp)
                                .clip(shape)
                                .background(solid)
                                .border(0.8.dp, Color.White.copy(alpha = 0.1f), shape)
                                .clickable {
                                    if (col != null) onOpenCollection(col)
                                    else if (song != null) onPlaySongs(listOf(song), 0)
                                },
                        ) {
                            if (!thumb.isNullOrEmpty()) {
                                OptimizedImage(
                                    imageUrl = thumb,
                                    width = 170.dp,
                                    height = 64.dp,
                                    fit = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color.Black.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.5f)),
                                        ),
                                    )
                                    .padding(horizontal = AppSpacing.s12, vertical = AppSpacing.s8),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = title,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    fontFamily = AppFonts.family(AppFonts.JOST),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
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
private fun ArtistCircleShelf(
    shelf: OnlineShelf,
    onOpenCollection: (OnlineCollection) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val total = shelf.collections.size
    val displayCount = min(15, total)
    val hasViewAll = total > 15 || shelf.moreBrowseId != null
    val extentPx = with(density) { 98.dp.toPx() }

    ScrollControllerScope { rowState ->
        Column(modifier = modifier) {
            OnlineSectionTitle(
                title = shelfTitleLocalized(shelf),
                name = shelf.args.firstOrNull(),
                trailing = { HomeRowArrows(listState = rowState, extentPx = extentPx) },
            )
            LazyRow(
                state = rowState,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
                contentPadding = PaddingValues(horizontal = AppSpacing.s15),
                modifier = Modifier.height(112.dp),
            ) {
                items(displayCount) { i ->
                    val artist = shelf.collections[i]
                    Column(
                        modifier = Modifier
                            .padding(horizontal = AppSpacing.s4)
                            .width(90.dp)
                            .clip(RoundedCornerShape(AppRadius.x4l))
                            .clickable { onOpenCollection(artist) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        OnlineArt(
                            url = artist.thumbnail,
                            size = 60.dp,
                            round = true,
                            icon = Icons.Rounded.Person,
                        )
                        Spacer(Modifier.height(AppSpacing.s10))
                        Text(
                            text = artist.title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            fontFamily = AppFonts.family(AppFonts.JOST),
                            color = Color.White,
                            fontSize = 14.sp,
                        )
                    }
                }
                if (hasViewAll) {
                    item(key = "artist_circle_view_all") {
                        ViewAllCircleItem(onTap = onViewAll)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpeedDialShelf(
    shelf: OnlineShelf,
    onPlaySongs: (List<OnlineSong>, Int) -> Unit,
    onSongMore: (OnlineSong) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val songs = shelf.songs
    val config = LocalConfiguration.current
    val gap = 8.dp
    val avail = config.screenWidthDp.toFloat() - 32f
    val maxTile = min(150f, (config.screenHeightDp.toFloat() * 0.75f - 16f) / 3f)
    val cols = max(3, ceil((avail + 8f) / (maxTile + 8f)).toInt())
    val tileSize = ((avail - 8f * (cols - 1)) / cols).dp
    val perPage = cols * 3
    val count = if (songs.size < perPage) {
        songs.size
    } else {
        (min(perPage * 3, songs.size) / perPage) * perPage
    }
    val pages = ceil(count / perPage.toFloat()).toInt().coerceAtLeast(1)
    val pagerState = rememberPagerState(pageCount = { pages })

    Column(modifier = modifier) {
        ShelfHeader(
            shelf = shelf,
            tracks = true,
            onPlayAll = { onPlaySongs(songs, 0) },
            onViewAll = onViewAll,
        )
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .height(tileSize * 3 + gap * 2),
        ) { page ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppSpacing.s16),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                for (r in 0 until 3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (c in 0 until cols) {
                            val idx = page * perPage + r * cols + c
                            if (idx < count) {
                                val s = songs[idx]
                                Box(
                                    modifier = Modifier
                                        .size(tileSize)
                                        .clip(RoundedCornerShape(AppRadius.xs))
                                        .combinedClickable(
                                            onClick = { onPlaySongs(songs, idx) },
                                            onLongClick = { onSongMore(s) },
                                        ),
                                ) {
                                    OnlineArt(url = s.thumbnail, size = tileSize, cornerRadius = 0.dp)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    0.5f to Color.Transparent,
                                                    1f to Color.Black.copy(alpha = 0.87f),
                                                ),
                                            ),
                                    )
                                    Text(
                                        text = s.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = shelfTitleStyle(14f).copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                    )
                                }
                            } else {
                                Spacer(Modifier.size(tileSize))
                            }
                        }
                    }
                }
            }
        }
        if (pages > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = AppSpacing.s10),
                horizontalArrangement = Arrangement.Center,
            ) {
                repeat(pages) { p ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = AppSpacing.s3)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (p == pagerState.currentPage) Color.White else Color.White.copy(alpha = 0.3f)),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoCardShelf(
    shelf: OnlineShelf,
    onPlaySongs: (List<OnlineSong>, Int) -> Unit,
    onSongMore: (OnlineSong) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val songs = shelf.songs
    val screenW = LocalConfiguration.current.screenWidthDp.toFloat()
    val cardW = min(400f, screenW * 0.82f).dp
    val artH = cardW * 9f / 16f
    val rowState = rememberLazyListState()

    Column(modifier = modifier) {
        ShelfHeader(
            shelf = shelf,
            tracks = true,
            onPlayAll = { onPlaySongs(songs, 0) },
            onViewAll = onViewAll,
        )
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = AppSpacing.s16),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
            modifier = Modifier.height(artH + 52.dp),
        ) {
            items(min(15, songs.size)) { i ->
                val s = songs[i]
                Column(
                    modifier = Modifier
                        .width(cardW)
                        .clip(RoundedCornerShape(AppRadius.xs))
                        .combinedClickable(
                            onClick = { onPlaySongs(songs, i) },
                            onLongClick = { onSongMore(s) },
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = cardW, height = artH)
                            .clip(RoundedCornerShape(AppRadius.xs)),
                    ) {
                        OptimizedImage(
                            imageUrl = s.thumbnail,
                            width = cardW,
                            height = artH,
                            borderRadius = RoundedCornerShape(AppRadius.xs),
                            fit = ContentScale.Crop,
                        )
                        val dur = s.durationMs
                        if (dur != null && dur > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(AppRadius.sm))
                                    .background(Color.Black.copy(alpha = 0.75f))
                                    .padding(horizontal = AppSpacing.s6, vertical = AppSpacing.s2),
                            ) {
                                Text(text = formatOnlineDuration(dur), style = shelfTitleStyle(12f))
                            }
                        }
                    }
                    Spacer(Modifier.height(AppSpacing.s8))
                    Text(text = s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = shelfTitleStyle(15f))
                    if (!s.artist.isNullOrEmpty()) {
                        Text(text = s.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = shelfSubStyle(13f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DiscoverCardShelf(
    shelf: OnlineShelf,
    onPlaySongs: (List<OnlineSong>, Int) -> Unit,
    onSongMore: (OnlineSong) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val songs = shelf.songs
    val config = LocalConfiguration.current
    val cardW = min(360f, min(config.screenWidthDp * 0.84f, config.screenHeightDp * 0.7f)).dp
    val rowState = rememberLazyListState()

    Column(modifier = modifier) {
        ShelfHeader(
            shelf = shelf,
            tracks = true,
            onPlayAll = { onPlaySongs(songs, 0) },
            onViewAll = onViewAll,
        )
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = AppSpacing.s16),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
            modifier = Modifier.height(cardW),
        ) {
            items(min(10, songs.size)) { i ->
                val s = songs[i]
                Box(
                    modifier = Modifier
                        .size(cardW)
                        .clip(RoundedCornerShape(AppRadius.xs))
                        .combinedClickable(
                            onClick = { onPlaySongs(songs, i) },
                            onLongClick = { onSongMore(s) },
                        ),
                ) {
                    OnlineArt(url = s.thumbnail, size = cardW, cornerRadius = 0.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.7f),
                                    0.5f to Color.Black.copy(alpha = 0.15f),
                                    1f to Color.Black.copy(alpha = 0.7f),
                                ),
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(AppSpacing.s16),
                    ) {
                        Text(text = s.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = shelfTitleStyle(17f))
                        if (!s.artist.isNullOrEmpty()) {
                            Text(text = s.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = shelfSubStyle(14f))
                        }
                        Spacer(Modifier.weight(1f))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = if (s.album == s.title) "" else s.album.orEmpty(),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = shelfSubStyle(13f),
                                modifier = Modifier.weight(1f),
                            )
                            OnlinePlayButton(
                                light = true,
                                onTap = { onPlaySongs(songs, i) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedReleaseShelf(
    shelf: OnlineShelf,
    onOpenCollection: (OnlineCollection) -> Unit,
    onPlayCollection: (OnlineCollection) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val itemsList = shelf.collections
    val screenW = LocalConfiguration.current.screenWidthDp.toFloat()
    val cardW = min(480f, screenW * 0.9f)
    val artSize = min(180f, cardW * 0.44f).dp
    val rowState = rememberLazyListState()

    Column(modifier = modifier) {
        ShelfHeader(shelf = shelf, tracks = false, onPlayAll = {}, onViewAll = onViewAll)
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = AppSpacing.s16),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s16),
            modifier = Modifier.height(max(artSize.value, 150f).dp),
        ) {
            items(min(10, itemsList.size)) { i ->
                val c = itemsList[i]
                val sub = collectionSubtitleLocalized(c)
                Row(
                    modifier = Modifier
                        .width((cardW - 16f).dp)
                        .clip(RoundedCornerShape(AppRadius.xs))
                        .clickable { onOpenCollection(c) },
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(
                                start = AppSpacing.s4,
                                top = AppSpacing.s4,
                                end = AppSpacing.s12,
                                bottom = AppSpacing.s4,
                            ),
                    ) {
                        Text(
                            text = OnlineParsers.mixTitle(c),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = shelfTitleStyle(18f),
                        )
                        if (sub != null) {
                            Spacer(Modifier.height(AppSpacing.s6))
                            Text(
                                text = sub,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = shelfSubStyle(14f),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        OnlinePlayButton(onTap = { onPlayCollection(c) })
                    }
                    OnlineArt(
                        url = c.thumbnail,
                        size = artSize,
                        cornerRadius = 5.dp,
                        icon = Icons.Rounded.Album,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistPreviewShelf(
    shelf: OnlineShelf,
    onOpenCollection: (OnlineCollection) -> Unit,
    onPlayCollection: (OnlineCollection) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val itemsList = shelf.collections
    val screenW = LocalConfiguration.current.screenWidthDp.toFloat()
    val cardW = min(400f, screenW * 0.74f).dp
    val rowState = rememberLazyListState()

    Column(modifier = modifier) {
        ShelfHeader(shelf = shelf, tracks = false, onPlayAll = {}, onViewAll = onViewAll)
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = AppSpacing.s22),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s20),
        ) {
            items(min(10, itemsList.size)) { i ->
                val c = itemsList[i]
                val sub = collectionSubtitleLocalized(c)
                val hue = (abs(c.title.hashCode()) % 360).toFloat()
                val bg = Color.hsl(hue, 0.15f, 0.075f)
                Column(
                    modifier = Modifier
                        .width(cardW)
                        .clip(RoundedCornerShape(AppRadius.ml))
                        .background(bg)
                        .clickable { onOpenCollection(c) }
                        .padding(
                            start = AppSpacing.s18,
                            top = AppSpacing.s18,
                            end = AppSpacing.s8,
                            bottom = AppSpacing.s14,
                        ),
                ) {
                    Row(
                        modifier = Modifier.height(56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OnlineArt(
                            url = c.thumbnail,
                            size = 54.dp,
                            cornerRadius = 5.dp,
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        )
                        Spacer(Modifier.width(AppSpacing.s14))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = OnlineParsers.mixTitle(c),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = shelfTitleStyle(18f).copy(fontWeight = FontWeight.Bold),
                            )
                            if (sub != null) {
                                Text(
                                    text = sub,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = homeDisplay(color = kHomeGrey, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                                )
                            }
                        }
                        Box(modifier = Modifier.padding(horizontal = AppSpacing.s8)) {
                            OnlinePlayButton(
                                light = true,
                                size = 49.dp,
                                onTap = { onPlayCollection(c) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MixCardShelf(
    shelf: OnlineShelf,
    onOpenCollection: (OnlineCollection) -> Unit,
    onPlayCollection: (OnlineCollection) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val itemsList = shelf.collections
    val screenW = LocalConfiguration.current.screenWidthDp.toFloat()
    val cardW = min(400f, screenW * 0.74f).dp
    val rowState = rememberLazyListState()

    Column(modifier = modifier) {
        ShelfHeader(shelf = shelf, tracks = false, onPlayAll = {}, onViewAll = onViewAll)
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = AppSpacing.s22),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s20),
            modifier = Modifier.height(96.dp),
        ) {
            items(min(10, itemsList.size)) { i ->
                val c = itemsList[i]
                val sub = collectionSubtitleLocalized(c)
                val hue = (abs(c.title.hashCode()) % 360).toFloat()
                val c1 = Color.hsl(hue, 0.25f, 0.07f)
                val c2 = Color.hsl((hue + 25f) % 360f, 0.55f, 0.10f)
                Row(
                    modifier = Modifier
                        .width(cardW)
                        .height(96.dp)
                        .clip(RoundedCornerShape(AppRadius.ml))
                        .background(Brush.horizontalGradient(listOf(c1, c2)))
                        .clickable { onOpenCollection(c) }
                        .padding(horizontal = AppSpacing.s18),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OnlineArt(
                        url = c.thumbnail,
                        size = 54.dp,
                        cornerRadius = 5.dp,
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    )
                    Spacer(Modifier.width(AppSpacing.s14))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = OnlineParsers.mixTitle(c),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = shelfTitleStyle(18f).copy(fontWeight = FontWeight.Bold),
                        )
                        if (sub != null) {
                            Text(
                                text = sub,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = homeDisplay(color = kHomeGrey, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                            )
                        }
                    }
                    Spacer(Modifier.width(AppSpacing.s8))
                    OnlinePlayButton(
                        light = true,
                        size = 49.dp,
                        onTap = { onPlayCollection(c) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StandardCardShelf(
    shelf: OnlineShelf,
    onPlaySongs: (List<OnlineSong>, Int) -> Unit,
    onSongMore: (OnlineSong) -> Unit,
    onOpenCollection: (OnlineCollection) -> Unit,
    onViewAll: (OnlineShelf) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = shelf.songs.size + shelf.collections.size
    val displayCount = min(15, total)
    val hasViewAll = total > 15 || shelf.moreBrowseId != null
    val isArtistShelf = shelf.collections.isNotEmpty() &&
        shelf.collections.all { it.kind == CollectionKind.ARTIST }
    val rowState = rememberLazyListState()

    Column(modifier = modifier) {
        OnlineSectionTitle(
            title = shelfTitleLocalized(shelf),
            name = shelf.args.firstOrNull(),
            trailing = if (hasViewAll) {
                { HomeViewAllPill(label = stringResource(R.string.viewAll), onTap = { onViewAll(shelf) }) }
            } else {
                null
            },
        )
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            contentPadding = PaddingValues(horizontal = AppSpacing.s19),
            modifier = Modifier.height(196.dp),
        ) {
            items(displayCount) { i ->
                if (i < shelf.songs.size) {
                    val s = shelf.songs[i]
                    StandardShelfCard(
                        art = { OnlineArt(url = s.thumbnail, size = 128.dp) },
                        title = s.title,
                        subtitle = s.artist,
                        round = false,
                        isRadio = false,
                        onTap = { onPlaySongs(shelf.songs, i) },
                        onLongClick = { onSongMore(s) },
                    )
                } else {
                    val c = shelf.collections[i - shelf.songs.size]
                    val artist = c.kind == CollectionKind.ARTIST
                    StandardShelfCard(
                        art = {
                            OnlineArt(
                                url = c.thumbnail,
                                size = 128.dp,
                                round = artist,
                                icon = if (artist) Icons.Rounded.Person else Icons.Rounded.Album,
                            )
                        },
                        title = OnlineParsers.mixTitle(c),
                        subtitle = collectionSubtitleLocalized(c),
                        round = artist,
                        isRadio = c.isRadio,
                        onTap = { onOpenCollection(c) },
                    )
                }
            }
            if (hasViewAll) {
                item(key = "standard_view_all") {
                    val unitWord = when {
                        isArtistShelf -> stringResource(R.string.artists).lowercase()
                        shelf.songs.isNotEmpty() -> stringResource(R.string.songs).lowercase()
                        else -> stringResource(R.string.albums).lowercase()
                    }
                    StandardShelfCard(
                        art = {
                            Box(
                                modifier = Modifier
                                    .size(128.dp)
                                    .clip(if (isArtistShelf) CircleShape else RoundedCornerShape(AppRadius.xs))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.12f),
                                        if (isArtistShelf) CircleShape else RoundedCornerShape(AppRadius.xs),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        },
                        title = stringResource(R.string.viewAll),
                        subtitle = "$total $unitWord",
                        round = isArtistShelf,
                        isRadio = false,
                        onTap = { onViewAll(shelf) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StandardShelfCard(
    art: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    round: Boolean,
    isRadio: Boolean,
    onTap: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .width(148.dp)
            .clip(RoundedCornerShape(AppRadius.xs))
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongClick,
            )
            .padding(
                start = AppSpacing.s4,
                top = AppSpacing.s4,
                end = AppSpacing.s16,
                bottom = AppSpacing.s4,
            ),
        horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Box {
            art()
            if (isRadio && !round) {
                RadioBadge(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                )
            }
        }
        Spacer(Modifier.height(AppSpacing.s8))
        Text(
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontFamily = AppFonts.family(AppFonts.JOST),
            color = Color.White,
            fontSize = 16.sp,
            modifier = Modifier.padding(start = AppSpacing.s3),
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = AppFonts.family(AppFonts.JOST),
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 14.sp,
                modifier = Modifier.padding(start = AppSpacing.s3),
            )
        }
    }
}

@Composable
private fun RadioBadge(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.onlineRadioStation)
    Box(
        modifier = modifier
            .semantics { contentDescription = label }
            .clip(RoundedCornerShape(AppRadius.md))
            .background(Color.Black.copy(alpha = 0.72f))
            .border(0.8.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(AppRadius.md))
            .padding(horizontal = AppSpacing.s5, vertical = AppSpacing.s3),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Radio,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(11.dp),
        )
    }
}

fun formatOnlineDuration(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = (totalSec % 60).toString().padStart(2, '0')
    return if (h == 0) "$m:$s" else "$h:${m.toString().padStart(2, '0')}:$s"
}
