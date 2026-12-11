package com.looper.music.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.RoundIconButton

val LocalCategorySearch = compositionLocalOf { "" }

/**
 * 1:1 port of `CategorySearch` (`category_detail_wrapper.dart:L277`).
 */
object CategorySearch {
    @Composable
    fun query(): String = LocalCategorySearch.current.trim().lowercase()

    fun matches(query: String, vararg fields: String?): Boolean =
        query.isEmpty() || fields.any { it != null && it.lowercase().contains(query) }
}

private val HeroIcons: Map<String, ImageVector> = mapOf(
    "Favorites" to Icons.Rounded.Star,
    "Playlists" to Icons.AutoMirrored.Rounded.QueueMusic,
    "Albums" to Icons.Rounded.Album,
    "Artists" to Icons.Rounded.Mic,
    "Folders" to Icons.Rounded.Folder,
    "Genres" to Icons.Rounded.Apps,
    "Queue" to Icons.AutoMirrored.Rounded.FormatListBulleted,
    "Recently Played" to Icons.Rounded.History,
    "History" to Icons.Rounded.History,
    "Downloads" to Icons.Rounded.Download,
)

/**
 * 1:1 port of `CategoryDetailWrapper` (`category_detail_wrapper.dart:L23`).
 */
@Composable
fun CategoryDetailWrapper(
    title: String,
    stats: String = "",
    onBack: () -> Unit,
    onOpenAccount: () -> Unit = {},
    onSortClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    val label = when (title) {
        "Albums" -> stringResource(R.string.albums)
        "Artists" -> stringResource(R.string.artists)
        "Genres" -> stringResource(R.string.genres)
        "Folders" -> stringResource(R.string.folders)
        "Queue" -> stringResource(R.string.queue)
        "History" -> stringResource(R.string.history)
        "Favorites" -> stringResource(R.string.favorites)
        "Playlists" -> stringResource(R.string.playlists)
        "Recently Played" -> stringResource(R.string.recentlyPlayed)
        "Downloads" -> stringResource(R.string.downloads)
        else -> title
    }

    var searching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // category_detail_wrapper.dart:L343-L345
    val fullHeight = 250.dp
    val barHeight = 66.dp
    val rangeDp = fullHeight - barHeight
    val rangePx = with(density) { rangeDp.toPx() }
    var collapsePx by remember { mutableFloatStateOf(0f) }

    val nestedScrollConnection = remember(rangePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy < 0f && collapsePx < rangePx) {
                    val consumed = (-dy).coerceAtMost(rangePx - collapsePx)
                    collapsePx += consumed
                    return Offset(0f, -consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val dy = available.y
                if (dy > 0f && collapsePx > 0f) {
                    val restored = dy.coerceAtMost(collapsePx)
                    collapsePx -= restored
                    return Offset(0f, restored)
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(searching) {
        if (searching) {
            focusRequester.requestFocus()
        }
    }

    val t = (collapsePx / rangePx).coerceIn(0f, 1f)
    val fade = (1f - t / 0.6f).coerceIn(0f, 1f)
    val collapsedAlpha = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)
    val surface = MaterialTheme.colorScheme.surface
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val heroHeight = statusBarTop + fullHeight - rangeDp * t

    CompositionLocalProvider(LocalCategorySearch provides searchQuery) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(surface)
                .nestedScroll(nestedScrollConnection),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroHeight)
                    .clipToBounds(),
            ) {
                // Tinted wash (category_detail_wrapper.dart:L542-L548)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFFA48CE8).copy(alpha = 0.9f - 0.5f * t),
                                    Color(0xFF7A7A7A).copy(alpha = 0.8f - 0.5f * t),
                                    Color(0xFFE08E8E).copy(alpha = 0.9f - 0.5f * t),
                                ),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to surface.copy(alpha = 0f),
                                    0.25f to surface.copy(alpha = 0.2f),
                                    1f to surface,
                                ),
                            ),
                        ),
                )

                // Hero watermark icon (category_detail_wrapper.dart:L568-L582)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = statusBarTop + 20.dp - 60.dp * t)
                        .alpha(fade),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Icon(
                        imageVector = HeroIcons[title] ?: Icons.Rounded.LibraryMusic,
                        contentDescription = null,
                        tint = AppColors.Grey15,
                        modifier = Modifier.size(200.dp),
                    )
                }

                // Bottom title block (category_detail_wrapper.dart:L584-L642)
                if (fade > 0f) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(start = 22.dp, end = 20.dp, bottom = 8.dp)
                            .alpha(fade),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.yourLibraryEyebrow),
                                style = AppFonts.familyStyle(
                                    assets = assets,
                                    familyName = AppFonts.JOST,
                                    color = Color.White.copy(alpha = 0.5f),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 23.sp,
                                ),
                            )
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = AppFonts.familyStyle(
                                    assets = assets,
                                    familyName = AppFonts.JOST,
                                    color = Color.White,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 35.sp,
                                ),
                            )
                            if (stats.isNotEmpty()) {
                                Spacer(Modifier.height(AppSpacing.s6))
                                Text(
                                    text = stats,
                                    style = AppFonts.familyStyle(
                                        assets = assets,
                                        familyName = AppFonts.JOST,
                                        color = Color.White.copy(alpha = 0.6f),
                                        fontSize = 15.sp,
                                    ),
                                )
                            }
                        }
                        if (onSortClick != null) {
                            RoundIconButton(
                                icon = Icons.Rounded.FilterList,
                                tooltip = stringResource(R.string.sortBy),
                                onTap = {
                                    TouchHaptics.light(view)
                                    onSortClick()
                                },
                            )
                        }
                    }
                }

                // Top row (category_detail_wrapper.dart:L435-L528, L644)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, top = statusBarTop + 12.dp, end = 20.dp)
                        .height(42.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        tooltip = "Back",
                        onTap = {
                            TouchHaptics.light(view)
                            onBack()
                        },
                    )
                    Spacer(Modifier.width(AppSpacing.s8))
                    if (searching) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(AppRadius.xxl))
                                .background(Color.Black.copy(alpha = 0.35f))
                                .padding(horizontal = AppSpacing.s16),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "${stringResource(R.string.search)} $label",
                                    style = AppFonts.familyStyle(
                                        assets = assets,
                                        familyName = AppFonts.JOST,
                                        color = Color.White.copy(alpha = 0.5f),
                                        fontSize = 15.sp,
                                    ),
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                cursorBrush = SolidColor(Color.White),
                                textStyle = AppFonts.familyStyle(
                                    assets = assets,
                                    familyName = AppFonts.JOST,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                            )
                        }
                        Spacer(Modifier.width(AppSpacing.s6))
                        RoundIconButton(
                            icon = Icons.Rounded.Close,
                            tooltip = stringResource(R.string.cancel),
                            onTap = {
                                TouchHaptics.light(view)
                                searching = false
                                searchQuery = ""
                                focusManager.clearFocus()
                            },
                        )
                    } else {
                        Text(
                            text = label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = AppFonts.familyStyle(
                                assets = assets,
                                familyName = AppFonts.JOST,
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .alpha(collapsedAlpha),
                        )
                        if (onSortClick != null && t > 0.6f) {
                            Box(modifier = Modifier.alpha(collapsedAlpha)) {
                                RoundIconButton(
                                    icon = Icons.Rounded.FilterList,
                                    tooltip = stringResource(R.string.sortBy),
                                    onTap = {
                                        TouchHaptics.light(view)
                                        onSortClick()
                                    },
                                )
                            }
                            Spacer(Modifier.width(AppSpacing.s6))
                        }
                        RoundIconButton(
                            icon = Icons.Rounded.Search,
                            tooltip = stringResource(R.string.search),
                            onTap = {
                                TouchHaptics.light(view)
                                searching = true
                            },
                        )
                        Spacer(Modifier.width(AppSpacing.s6))
                        RoundIconButton(
                            icon = Icons.Rounded.Person,
                            tooltip = stringResource(R.string.settings),
                            onTap = {
                                TouchHaptics.light(view)
                                onOpenAccount()
                            },
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                content()
            }
        }
    }
}
