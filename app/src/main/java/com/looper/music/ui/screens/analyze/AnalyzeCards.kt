package com.looper.music.ui.screens.analyze

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import com.looper.music.features.analyze.AnalyzeSnapshot
import com.looper.music.features.analyze.DailyPlayPoint
import com.looper.music.features.analyze.DayPart
import com.looper.music.features.analyze.DayPartCell
import com.looper.music.features.analyze.GenreStat
import com.looper.music.features.analyze.GroupListenStat
import com.looper.music.features.analyze.SongListenStat
import com.looper.music.ui.components.ArtworkBox
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val analyzeCardSurfaceColor = Color.White.copy(alpha = 0.055f)
private val topSongRankColors = listOf(
    Color(0xFFFFD54A), // gold
    Color(0xFFD8D8D8), // silver
    Color(0xFFE0A458), // bronze
)

@Composable
private fun jostStyle(
    fontSize: Float,
    color: Color = Color.White,
    fontWeight: FontWeight = FontWeight.Normal,
    letterSpacing: Float = 0f,
    lineHeight: Float? = null,
) = AppFonts.familyStyle(
    assets = LocalContext.current.assets,
    familyName = AppFonts.JOST,
    weightDelta = 0,
    color = color,
    fontSize = fontSize.sp,
    fontWeight = fontWeight,
    letterSpacing = letterSpacing.sp,
    lineHeight = if (lineHeight != null) lineHeight.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
)

private fun formatListeningTimeMs(ms: Long): String {
    val totalMinutes = (ms / 60_000.0).roundToInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

private fun formatCount(value: Int): String =
    NumberFormat.getIntegerInstance(Locale.getDefault()).format(value)

private fun dayPartIcon(part: DayPart): ImageVector = when (part) {
    DayPart.Morning -> Icons.Rounded.WbSunny
    DayPart.Afternoon -> Icons.Rounded.WbSunny
    DayPart.Evening -> Icons.Rounded.WbTwilight
    DayPart.Night -> Icons.Rounded.NightsStay
}

private fun dayPartShortLabel(part: DayPart): String = when (part) {
    DayPart.Morning -> "Morn"
    DayPart.Afternoon -> "Aft"
    DayPart.Evening -> "Eve"
    DayPart.Night -> "Night"
}

@Composable
fun StaggeredReveal(
    index: Int,
    staggerMs: Long = 60L,
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(index) {
        delay(index * staggerMs)
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) +
            slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 8 },
    ) {
        content()
    }
}

@Composable
private fun AnalyzeSectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = AppSpacing.s4, bottom = AppSpacing.s12),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = jostStyle(
                    fontSize = 19f,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = -0.3f,
                ),
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = jostStyle(
                        fontSize = 12.5f,
                        color = Color.White.copy(alpha = 0.45f),
                    ),
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(AppSpacing.s12))
            trailing()
        }
    }
}

@Composable
private fun AnalyzeCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(AppSpacing.s16),
    radius: Dp = 12.dp,
    gradient: Brush? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius))
            .then(
                if (gradient != null) Modifier.background(gradient)
                else Modifier.background(analyzeCardSurfaceColor),
            )
            .padding(padding),
    ) {
        content()
    }
}

@Composable
fun AnalyzeHeroCard(
    topSong: SongListenStat,
    onPlayTopSongs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = if (accent.luminance() > 0.45f) Color.Black else Color.White
    val playsLabel = "${topSong.playCount} plays"
    val pillText = if (topSong.listenedMs >= 60_000L) {
        "$playsLabel · ${formatListeningTimeMs(topSong.listenedMs)}"
    } else {
        playsLabel
    }

    AnalyzeCard(
        modifier = modifier,
        padding = PaddingValues(AppSpacing.s14),
        gradient = Brush.linearGradient(
            listOf(
                accent.copy(alpha = 0.26f),
                Color.White.copy(alpha = 0.04f),
            ),
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(118.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = RoundedCornerShape(AppRadius.md),
                        ambientColor = Color.Black.copy(alpha = 0.35f),
                        spotColor = Color.Black.copy(alpha = 0.35f),
                    )
                    .clip(RoundedCornerShape(AppRadius.md)),
            ) {
                ArtworkBox(
                    artPath = topSong.song.artPath,
                    contentDescription = topSong.song.title,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(AppSpacing.s16))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "YOUR TOP SONG",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = jostStyle(
                        fontSize = 11f,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2f,
                    ),
                )
                Spacer(Modifier.height(AppSpacing.s6))
                Text(
                    text = topSong.song.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = jostStyle(
                        fontSize = 20f,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = -0.4f,
                        lineHeight = 23f,
                    ),
                )
                Spacer(Modifier.height(AppSpacing.s2))
                Text(
                    text = listOfNotNull(
                        topSong.song.artist?.takeIf { it.isNotBlank() } ?: "Unknown Artist",
                        topSong.song.album?.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = jostStyle(
                        fontSize = 12f,
                        color = Color.White.copy(alpha = 0.6f),
                    ),
                )
                Spacer(Modifier.height(AppSpacing.s12))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(AppRadius.xxl))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = AppSpacing.s10, vertical = AppSpacing.s5),
                    ) {
                        Text(
                            text = pillText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = jostStyle(
                                fontSize = 12f,
                                color = Color.White.copy(alpha = 0.85f),
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                    Spacer(Modifier.width(AppSpacing.s8))
                    Surface(
                        onClick = onPlayTopSongs,
                        modifier = Modifier.size(AppSpacing.s40),
                        shape = CircleShape,
                        color = accent,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                tint = onAccent,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AnalyzeOverview(
    snapshot: AnalyzeSnapshot,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val totalMinsTarget = (snapshot.totalListenedMs / 60_000L).toInt()
    val animatedMins by animateIntAsState(
        targetValue = totalMinsTarget,
        animationSpec = tween(AppDurations.extraLong3),
        label = "mins",
    )
    val animatedPlays by animateIntAsState(
        targetValue = snapshot.totalPlays,
        animationSpec = tween(AppDurations.extraLong3),
        label = "plays",
    )
    val animatedCurrentStreak by animateIntAsState(
        targetValue = snapshot.streaks.currentDays,
        animationSpec = tween(AppDurations.extraLong3),
        label = "curStreak",
    )
    val animatedLongestStreak by animateIntAsState(
        targetValue = snapshot.streaks.longestDays,
        animationSpec = tween(AppDurations.extraLong3),
        label = "maxStreak",
    )

    val timeDisplay = if (animatedMins >= 60) {
        "${animatedMins / 60}h ${animatedMins % 60}m"
    } else {
        "${animatedMins}m"
    }

    val labelStyle = jostStyle(
        fontSize = 12f,
        color = Color.White.copy(alpha = 0.55f),
        fontWeight = FontWeight.Medium,
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
    ) {
        AnalyzeCard(
            modifier = Modifier
                .weight(11f)
                .fillMaxHeight(),
            padding = PaddingValues(
                start = AppSpacing.s16,
                top = AppSpacing.s16,
                end = AppSpacing.s16,
                bottom = AppSpacing.s14,
            ),
        ) {
            Column(modifier = Modifier.fillMaxHeight()) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(AppRadius.ml))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.height(AppSpacing.s16))
                Text(
                    text = timeDisplay,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = jostStyle(
                        fontSize = 30f,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = -1f,
                        lineHeight = 33f,
                    ),
                )
                Text(
                    text = "Listening Time",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = labelStyle,
                )
                Spacer(Modifier.height(AppSpacing.s12))
                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = Color.White.copy(alpha = 0.08f),
                )
                Spacer(Modifier.height(AppSpacing.s10))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(AppSpacing.s6))
                    Text(
                        text = formatCount(animatedPlays),
                        style = jostStyle(
                            fontSize = 14f,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(Modifier.width(AppSpacing.s6))
                    Text(
                        text = "Total Plays",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = labelStyle,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(9f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s12),
        ) {
            StreakTile(
                icon = Icons.Rounded.LocalFireDepartment,
                days = animatedCurrentStreak,
                label = "Current Streak",
                accent = accent,
                highlighted = snapshot.streaks.currentDays > 0,
                modifier = Modifier.weight(1f),
            )
            StreakTile(
                icon = Icons.Rounded.EmojiEvents,
                days = animatedLongestStreak,
                label = "Longest Streak",
                accent = accent,
                highlighted = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StreakTile(
    icon: ImageVector,
    days: Int,
    label: String,
    accent: Color,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    AnalyzeCard(
        modifier = modifier.fillMaxHeight(),
        padding = PaddingValues(horizontal = AppSpacing.s14, vertical = AppSpacing.s12),
        gradient = if (highlighted) {
            Brush.linearGradient(
                listOf(
                    accent.copy(alpha = 0.2f),
                    Color.White.copy(alpha = 0.04f),
                ),
            )
        } else {
            null
        },
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(AppSpacing.s6))
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = jostStyle(
                        fontSize = 12f,
                        color = Color.White.copy(alpha = 0.55f),
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
            Spacer(Modifier.height(AppSpacing.s4))
            Text(
                text = "${days}d",
                maxLines = 1,
                style = jostStyle(
                    fontSize = 19f,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = -0.4f,
                ),
            )
        }
    }
}

private data class HighlightItem(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val caption: String,
    val progress: Float? = null,
)

@Composable
fun AnalyzeHighlights(
    snapshot: AnalyzeSnapshot,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val locale = Locale.getDefault()
    val items = buildList {
        snapshot.peakSlot?.let { peak ->
            val weekdayName = DayOfWeek.of((peak.weekdayIndex % 7) + 1)
                .getDisplayName(TextStyle.FULL, locale)
            add(
                HighlightItem(
                    icon = dayPartIcon(peak.part),
                    label = "Peak Time",
                    value = weekdayName,
                    caption = peak.part.label,
                ),
            )
        }
        snapshot.busiestDay?.let { busiest ->
            add(
                HighlightItem(
                    icon = Icons.Rounded.CalendarToday,
                    label = "Busiest Day",
                    value = busiest.date.format(DateTimeFormatter.ofPattern("MMM d", locale)),
                    caption = "${busiest.plays} plays",
                ),
            )
        }
        snapshot.topGenreName?.let { topGenre ->
            val pct = ((snapshot.genreBreakdown.firstOrNull()?.fraction ?: 0f) * 100f).roundToInt()
            add(
                HighlightItem(
                    icon = Icons.Rounded.Sell,
                    label = "Top Genre",
                    value = topGenre,
                    caption = "$pct%",
                ),
            )
        }
        if (snapshot.totalSongsInLibrary > 0) {
            add(
                HighlightItem(
                    icon = Icons.Rounded.VideoLibrary,
                    label = "Library Explored",
                    value = "${snapshot.libraryExploredPercent}%",
                    caption = "${snapshot.uniqueLocalPlayed} of ${snapshot.totalSongsInLibrary} songs",
                    progress = snapshot.libraryExploredFraction.coerceIn(0f, 1f),
                ),
            )
        }
    }
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        AnalyzeSectionHeader(title = "Highlights")
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 640.dp) 4 else 2
            val rows = items.chunked(columns)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        for (i in 0 until columns) {
                            val item = rowItems.getOrNull(i)
                            if (item != null) {
                                HighlightCard(
                                    item = item,
                                    accent = accent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HighlightCard(
    item: HighlightItem,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    AnalyzeCard(
        modifier = modifier,
        padding = PaddingValues(horizontal = AppSpacing.s14, vertical = AppSpacing.s13),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(AppSpacing.s6))
                Text(
                    text = item.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = jostStyle(
                        fontSize = 11.5f,
                        color = Color.White.copy(alpha = 0.55f),
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
            Spacer(Modifier.height(AppSpacing.s8))
            Text(
                text = item.value,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = jostStyle(
                    fontSize = 17f,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = -0.3f,
                ),
            )
            Spacer(Modifier.height(AppSpacing.s2))
            Text(
                text = item.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = jostStyle(
                    fontSize = 11.5f,
                    color = Color.White.copy(alpha = 0.45f),
                ),
            )
            if (item.progress != null) {
                Spacer(Modifier.height(AppSpacing.s8))
                LinearProgressIndicator(
                    progress = { item.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(AppRadius.xxs)),
                    color = accent,
                    trackColor = Color.White.copy(alpha = 0.08f),
                )
            }
        }
    }
}

@Composable
fun AnalyzeTopSongsSection(
    topSongs: List<SongListenStat>,
    showTop20: Boolean,
    onToggleLimit: (Boolean) -> Unit,
    onPlaySong: (SongEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val visibleSongs = topSongs.take(if (showTop20) 20 else 10)
    val maxScore = (visibleSongs.maxOfOrNull { it.score } ?: 1.0).coerceAtLeast(0.01)

    Column(modifier = modifier.fillMaxWidth()) {
        AnalyzeSectionHeader(
            title = "Top Songs",
            trailing = if (topSongs.size > 10) {
                {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.lg))
                            .background(Color.White.copy(alpha = 0.04f))
                            .padding(AppSpacing.s3),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s4),
                    ) {
                        listOf(false to "10", true to "20").forEach { (is20, label) ->
                            val selected = showTop20 == is20
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(AppRadius.xxl))
                                    .background(
                                        if (selected) accent else Color.White.copy(alpha = 0.06f),
                                    )
                                    .clickable { onToggleLimit(is20) }
                                    .padding(horizontal = AppSpacing.s14, vertical = AppSpacing.s7),
                            ) {
                                Text(
                                    text = label,
                                    style = jostStyle(
                                        fontSize = 13f,
                                        color = if (selected) Color.Black else Color.White.copy(alpha = 0.6f),
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    }
                }
            } else {
                null
            },
        )

        AnalyzeCard(
            padding = PaddingValues(AppSpacing.s6),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(tween(AppDurations.medium2)),
            ) {
                visibleSongs.forEachIndexed { idx, stat ->
                    val rank = if (stat.rank > 0) stat.rank else idx + 1
                    val rankColor = if (rank <= 3) topSongRankColors[rank - 1] else null
                    val fraction by animateFloatAsState(
                        targetValue = (stat.score / maxScore).toFloat().coerceIn(0.04f, 1f),
                        animationSpec = tween(AppDurations.extraLong2),
                        label = "songShare",
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.lg))
                            .clickable { onPlaySong(stat.song) },
                    ) {
                        val barColor = rankColor ?: accent
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .matchParentSize()
                                .clip(RoundedCornerShape(AppRadius.lg))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            barColor.copy(alpha = 0.03f),
                                            barColor.copy(alpha = 0.10f),
                                        ),
                                    ),
                                ),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = AppSpacing.s6,
                                    top = AppSpacing.s8,
                                    end = AppSpacing.s12,
                                    bottom = AppSpacing.s8,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$rank",
                                textAlign = TextAlign.Center,
                                style = jostStyle(
                                    fontSize = if (rankColor != null) 17f else 14f,
                                    color = rankColor ?: Color.White.copy(alpha = 0.4f),
                                    fontWeight = FontWeight.Bold,
                                ),
                                modifier = Modifier.width(AppSpacing.s30),
                            )
                            Spacer(Modifier.width(AppSpacing.s8))
                            ArtworkBox(
                                artPath = stat.song.artPath,
                                contentDescription = stat.song.title,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(AppRadius.md)),
                            )
                            Spacer(Modifier.width(AppSpacing.s12))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stat.song.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = jostStyle(
                                        fontSize = 15f,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                                Text(
                                    text = listOfNotNull(
                                        stat.song.artist?.takeIf { it.isNotBlank() } ?: "Unknown Artist",
                                        stat.song.album?.takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = jostStyle(
                                        fontSize = 12f,
                                        color = Color.White.copy(alpha = 0.5f),
                                    ),
                                )
                            }
                            Spacer(Modifier.width(AppSpacing.s10))
                            Text(
                                text = formatCount(stat.playCount),
                                style = jostStyle(
                                    fontSize = 15f,
                                    color = rankColor ?: accent,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AnalyzeTopArtistsSection(
    topArtists: List<GroupListenStat>,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = if (accent.luminance() > 0.45f) Color.Black else Color.White

    Column(modifier = modifier.fillMaxWidth()) {
        AnalyzeSectionHeader(title = "Top Artists")
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s14),
        ) {
            items(topArtists.take(12), key = { it.name }) { artist ->
                val rank = if (artist.rank > 0) artist.rank else topArtists.indexOf(artist) + 1
                val isFirst = rank == 1
                val animatedShare by animateFloatAsState(
                    targetValue = artist.share.coerceIn(0.03f, 1f),
                    animationSpec = tween(AppDurations.extraLong2),
                    label = "artistShare",
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(96.dp)
                        .clip(RoundedCornerShape(AppRadius.xxl))
                        .clickable { onOpenArtist(artist.name) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(96.dp),
                    ) {
                        CircularProgressIndicator(
                            progress = { animatedShare },
                            modifier = Modifier.fillMaxSize(),
                            color = accent,
                            trackColor = Color.White.copy(alpha = 0.08f),
                            strokeWidth = 3.dp,
                            strokeCap = StrokeCap.Round,
                        )
                        ArtworkBox(
                            artPath = artist.artPath ?: artist.imageUrl,
                            contentDescription = artist.name,
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 2.dp)
                                .widthIn(min = 26.dp)
                                .height(26.dp)
                                .clip(RoundedCornerShape(AppRadius.lg))
                                .background(if (isFirst) accent else AppColors.IosGrey1C)
                                .border(2.dp, Color.Black, RoundedCornerShape(AppRadius.lg))
                                .padding(horizontal = AppSpacing.s6),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "$rank",
                                style = jostStyle(
                                    fontSize = 11.5f,
                                    color = if (isFirst) onAccent else Color.White,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                    Spacer(Modifier.height(AppSpacing.s10))
                    Text(
                        text = artist.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        style = jostStyle(
                            fontSize = 13.5f,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    Text(
                        text = "${artist.totalPlays} plays",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        style = jostStyle(
                            fontSize = 11.5f,
                            color = Color.White.copy(alpha = 0.5f),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
fun AnalyzeTrendChart(
    dailyCounts: List<DailyPlayPoint>,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val total = dailyCounts.sumOf { it.plays }
    val avgPlays = if (dailyCounts.isEmpty()) 0.0 else total.toDouble() / dailyCounts.size
    val maxPlays = (dailyCounts.maxOfOrNull { it.plays } ?: 0).coerceAtLeast(1)
    val averageFraction = if (dailyCounts.maxOfOrNull { it.plays } == 0) 0f else (avgPlays / maxPlays).toFloat()
    val locale = Locale.getDefault()
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern("MMM d", locale) }
    val dateStyle = jostStyle(fontSize = 11f, color = Color.White.copy(alpha = 0.4f))
    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(AppDurations.extraLong3),
        label = "trendProgress",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        AnalyzeSectionHeader(
            title = "Listening Trend",
            subtitle = "Last 30 days",
        )
        AnalyzeCard(
            padding = PaddingValues(
                start = AppSpacing.s18,
                top = AppSpacing.s16,
                end = AppSpacing.s18,
                bottom = AppSpacing.s12,
            ),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "$total plays",
                    style = jostStyle(
                        fontSize = 22f,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = -0.5f,
                    ),
                )
                Text(
                    text = String.format(locale, "Avg %.1f / day", avgPlays),
                    style = jostStyle(
                        fontSize = 12f,
                        color = Color.White.copy(alpha = 0.5f),
                    ),
                )
                Spacer(Modifier.height(AppSpacing.s16))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                ) {
                    if (dailyCounts.isEmpty()) return@Canvas
                    var peakIndex = -1
                    var peakMax = 0
                    dailyCounts.forEachIndexed { idx, p ->
                        if (p.plays >= peakMax && p.plays > 0) {
                            peakMax = p.plays
                            peakIndex = idx
                        }
                    }
                    val safeMax = peakMax.coerceAtLeast(1)
                    val barSlot = size.width / dailyCounts.size
                    val todayIndex = dailyCounts.lastIndex

                    dailyCounts.forEachIndexed { i, point ->
                        val left = i * barSlot + barSlot * 0.2f
                        val right = (i + 1) * barSlot - barSlot * 0.2f
                        val width = (right - left).coerceAtLeast(1f)

                        if (point.plays == 0) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.06f),
                                topLeft = Offset(left, size.height - 3.dp.toPx()),
                                size = Size(width, 3.dp.toPx()),
                                cornerRadius = CornerRadius(AppRadius.xxs.toPx(), AppRadius.xxs.toPx()),
                            )
                        } else {
                            val barHeight = (size.height - 4.dp.toPx()) * (point.plays.toFloat() / safeMax) * progress
                            val strong = i == peakIndex || i == todayIndex
                            drawRoundRect(
                                color = accent.copy(alpha = if (strong) 1f else 0.5f),
                                topLeft = Offset(left, size.height - barHeight),
                                size = Size(width, barHeight),
                                cornerRadius = CornerRadius(AppRadius.xxs.toPx(), AppRadius.xxs.toPx()),
                            )
                        }
                    }

                    if (averageFraction > 0f) {
                        val y = size.height - (size.height - 4.dp.toPx()) * averageFraction * progress
                        val dashStep = 7.dp.toPx()
                        val dashWidth = 3.5.dp.toPx()
                        var x = 0f
                        while (x < size.width) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.28f),
                                start = Offset(x, y),
                                end = Offset((x + dashWidth).coerceAtMost(size.width), y),
                                strokeWidth = 1.dp.toPx(),
                            )
                            x += dashStep
                        }
                    }
                }
                Spacer(Modifier.height(AppSpacing.s8))
                if (dailyCounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(dailyCounts.first().date.format(dateFormat), style = dateStyle)
                        Text(dailyCounts[dailyCounts.size / 2].date.format(dateFormat), style = dateStyle)
                        Text(dailyCounts.last().date.format(dateFormat), style = dateStyle)
                    }
                }
            }
        }
    }
}

@Composable
fun AnalyzeGenreDonut(
    genres: List<GenreStat>,
    modifier: Modifier = Modifier,
) {
    val topGenre = genres.firstOrNull()
    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(AppDurations.extraLong3),
        label = "donutProgress",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        AnalyzeSectionHeader(title = "Genre Breakdown")
        AnalyzeCard(padding = PaddingValues(AppSpacing.s18)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(116.dp),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (genres.isEmpty()) return@Canvas
                        val strokeWidth = size.minDimension * 0.16f
                        val inset = strokeWidth / 2f
                        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                        val gapDeg = 3f
                        var remainingSweep = 360f * progress
                        var startAngle = -90f

                        for (stat in genres) {
                            if (remainingSweep <= 0f) break
                            val fullSweep = (stat.fraction * 360f - gapDeg).coerceAtLeast(0f)
                            val sweep = minOf(fullSweep, remainingSweep)
                            if (sweep > 0f) {
                                drawArc(
                                    color = Color(stat.colorArgb),
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                                )
                            }
                            startAngle += fullSweep + gapDeg
                            remainingSweep -= fullSweep + gapDeg
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (topGenre == null) "—" else "${(topGenre.fraction * 100f).roundToInt()}%",
                            style = jostStyle(
                                fontSize = 20f,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        if (topGenre != null) {
                            Text(
                                text = topGenre.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = jostStyle(
                                    fontSize = 10.5f,
                                    color = Color.White.copy(alpha = 0.5f),
                                ),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(AppSpacing.s20))
                Column(modifier = Modifier.weight(1f)) {
                    genres.forEach { stat ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.s4),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(stat.colorArgb)),
                                )
                                Spacer(Modifier.width(AppSpacing.s8))
                                Text(
                                    text = stat.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = jostStyle(
                                        fontSize = 12.5f,
                                        color = Color.White.copy(alpha = 0.85f),
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${(stat.fraction * 100f).roundToInt()}%",
                                    style = jostStyle(
                                        fontSize = 12f,
                                        color = Color.White.copy(alpha = 0.5f),
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            }
                            Spacer(Modifier.height(AppSpacing.s4))
                            LinearProgressIndicator(
                                progress = { stat.fraction.coerceIn(0.02f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(AppRadius.xxs)),
                                color = Color(stat.colorArgb),
                                trackColor = Color.White.copy(alpha = 0.06f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AnalyzeTopAlbumsSection(
    topAlbums: List<GroupListenStat>,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        AnalyzeSectionHeader(title = "Top Albums")
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
        ) {
            items(topAlbums.take(12), key = { it.name }) { album ->
                val rank = if (album.rank > 0) album.rank else topAlbums.indexOf(album) + 1
                Surface(
                    onClick = { onOpenAlbum(album.name) },
                    modifier = Modifier.width(140.dp),
                    shape = RoundedCornerShape(AppRadius.lg),
                    color = analyzeCardSurfaceColor,
                ) {
                    Column(modifier = Modifier.padding(AppSpacing.s10)) {
                        Box {
                            ArtworkBox(
                                artPath = album.artPath ?: album.imageUrl,
                                contentDescription = album.name,
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(RoundedCornerShape(AppRadius.md)),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(AppRadius.md))
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .padding(horizontal = AppSpacing.s7, vertical = AppSpacing.s3),
                            ) {
                                Text(
                                    text = "#$rank",
                                    style = jostStyle(
                                        fontSize = 11f,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.height(AppSpacing.s8))
                        Text(
                            text = album.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = jostStyle(
                                fontSize = 13f,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        Text(
                            text = album.artist ?: "Unknown Artist",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = jostStyle(
                                fontSize = 11f,
                                color = Color.White.copy(alpha = 0.5f),
                            ),
                        )
                        Spacer(Modifier.height(AppSpacing.s4))
                        Text(
                            text = "${album.totalPlays} plays",
                            style = jostStyle(
                                fontSize = 11f,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AnalyzeActivityHeatmap(
    cells: List<DayPartCell>,
    peakSlot: DayPartCell?,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val maxCellPlays = (cells.maxOfOrNull { it.plays } ?: 0).coerceAtLeast(1)
    val weekdays = listOf("M", "T", "W", "T", "F", "S", "S")

    Column(modifier = modifier.fillMaxWidth()) {
        AnalyzeSectionHeader(
            title = "Activity Pattern",
            subtitle = "When you listen most",
        )
        AnalyzeCard(padding = PaddingValues(AppSpacing.s16)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                Column(
                    modifier = Modifier
                        .width(34.dp)
                        .fillMaxHeight(),
                ) {
                    Spacer(Modifier.height(AppSpacing.s22))
                    DayPart.entries.forEach { part ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = dayPartShortLabel(part),
                                style = jostStyle(
                                    fontSize = 10.5f,
                                    color = Color.White.copy(alpha = 0.45f),
                                ),
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekdays.forEach { day ->
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = day,
                                    style = jostStyle(
                                        fontSize = 10.5f,
                                        color = Color.White.copy(alpha = 0.35f),
                                    ),
                                )
                            }
                        }
                    }
                    DayPart.entries.forEach { part ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            (0..6).forEach { wd ->
                                val cell = cells.firstOrNull { it.weekdayIndex == wd && it.part == part }
                                val plays = cell?.plays ?: 0
                                val targetIntensity = if (plays == 0) 0f else plays.toFloat() / maxCellPlays
                                val animatedIntensity by animateFloatAsState(
                                    targetValue = targetIntensity,
                                    animationSpec = tween(AppDurations.extraLong1),
                                    label = "heatCell",
                                )
                                val isPeak = peakSlot != null &&
                                    peakSlot.weekdayIndex == wd &&
                                    peakSlot.part == part &&
                                    plays > 0
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .padding(2.5.dp)
                                        .clip(RoundedCornerShape(AppRadius.sm))
                                        .background(
                                            if (plays == 0) {
                                                Color.White.copy(alpha = 0.04f)
                                            } else {
                                                accent.copy(alpha = 0.12f + 0.75f * animatedIntensity)
                                            },
                                        )
                                        .then(
                                            if (isPeak) {
                                                Modifier.border(
                                                    1.5.dp,
                                                    Color.White.copy(alpha = 0.85f),
                                                    RoundedCornerShape(AppRadius.sm),
                                                )
                                            } else {
                                                Modifier
                                            },
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
