package com.looper.music.ui.screens.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.looper.music.R
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.AlbumEntity
import com.looper.music.data.db.ArtistEntity
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.features.online.OnlineCollection
import com.looper.music.features.online.OnlineShelf
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.MochyCardRow
import com.looper.music.ui.components.MochyColors
import com.looper.music.ui.components.OptimizedImage
import com.looper.music.ui.components.PremiumSection
import com.looper.music.ui.components.SongArtwork
import kotlin.math.roundToInt

private val ReorderCardMargin = PaddingValues(
    horizontal = AppSpacing.s16,
    vertical = AppSpacing.s5,
)
private val ReorderCardShape = RoundedCornerShape(AppRadius.xxl)

private data class ReorderThumb(
    val path: String? = null,
    val url: String? = null,
    val round: Boolean = false,
    val cornerRadiusDp: Int = 8,
    val isSong: Boolean = false,
)

private data class ReorderRowMeta(
    val title: String,
    val icon: ImageVector,
)

@Composable
private fun rememberHomeRowMeta(id: String): ReorderRowMeta = when (id) {
    "quick_picks" -> ReorderRowMeta(stringResource(R.string.quickPicks), Icons.Rounded.AutoAwesome)
    "online_feed" -> ReorderRowMeta(stringResource(R.string.onlineFeedRow), Icons.Rounded.Public)
    "online_artists" -> ReorderRowMeta(stringResource(R.string.artistsForYou), Icons.Rounded.People)
    "online_more" -> ReorderRowMeta(stringResource(R.string.onlineMoreRow), Icons.Rounded.Layers)
    "playlists" -> ReorderRowMeta(stringResource(R.string.playlists), Icons.AutoMirrored.Rounded.QueueMusic)
    "songs" -> ReorderRowMeta(stringResource(R.string.songs), Icons.Rounded.MusicNote)
    "albums" -> ReorderRowMeta(stringResource(R.string.albums), Icons.Rounded.Album)
    "artists" -> ReorderRowMeta(stringResource(R.string.artists), Icons.Rounded.Person)
    "genres" -> ReorderRowMeta(stringResource(R.string.genres), Icons.Rounded.LibraryMusic)
    "recent" -> ReorderRowMeta(stringResource(R.string.recentPlayed), Icons.Rounded.History)
    else -> ReorderRowMeta(id.replaceFirstChar { it.uppercase() }, Icons.Rounded.Layers)
}

@Composable
fun HomeReorderBar(
    accent: Color,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current

    @Composable
    fun actionButton(label: String, bg: Color, onTap: () -> Unit) {
        PremiumSection(
            borderRadius = RoundedCornerShape(AppRadius.x5l),
            forceNoBlur = true,
            backgroundColor = bg,
            onTap = onTap,
            modifier = Modifier.height(48.dp),
        ) {
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .padding(horizontal = AppSpacing.s18),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontFamily = AppFonts.family(AppFonts.JOST),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actionButton(
            label = stringResource(R.string.cancel),
            bg = Color.White.copy(alpha = 0.04f),
            onTap = {
                TouchHaptics.light(view)
                onCancel()
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = AppSpacing.s8),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.reorderHome),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = AppFonts.family(AppFonts.JOST),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.reorderHomeDragHint),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = AppFonts.family(AppFonts.JOST),
                color = Color.White.copy(alpha = 0.54f),
                fontSize = 12.sp,
            )
        }
        actionButton(
            label = stringResource(R.string.done),
            bg = accent,
            onTap = {
                TouchHaptics.success(view)
                onDone()
            },
        )
    }
}

@Composable
fun HomeReorderScreen(
    initialOrder: List<String>,
    songs: List<SongEntity>,
    onCancel: () -> Unit,
    onDone: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    allQuickPicks: List<SongEntity> = songs,
    dateAddedSongs: List<SongEntity> = songs,
    recentSongs: List<SongEntity> = emptyList(),
    albums: List<AlbumEntity> = emptyList(),
    artists: List<ArtistEntity> = emptyList(),
    playlists: List<PlaylistEntity> = emptyList(),
    genres: List<Pair<String, List<SongEntity>>> = emptyList(),
    onlineShelves: List<OnlineShelf> = emptyList(),
    onlineArtists: List<OnlineCollection> = emptyList(),
) {
    var order by remember(initialOrder) { mutableStateOf(initialOrder) }
    val accent = MaterialTheme.colorScheme.primary
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val listState = rememberLazyListState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(top = statusBarTop),
    ) {
        HomeReorderBar(
            accent = accent,
            onCancel = onCancel,
            onDone = { onDone(order) },
        )

        HomeReorderLazyList(
            rows = order,
            onMove = { from, to ->
                if (from != to && from in order.indices && to in order.indices) {
                    val mutable = order.toMutableList()
                    val moved = mutable.removeAt(from)
                    mutable.add(to, moved)
                    order = mutable
                }
            },
            accent = accent,
            listState = listState,
            allQuickPicks = allQuickPicks,
            dateAddedSongs = dateAddedSongs,
            recentSongs = recentSongs,
            albums = albums,
            artists = artists,
            playlists = playlists,
            genres = genres,
            songs = songs,
            onlineShelves = onlineShelves,
            onlineArtists = onlineArtists,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun HomeReorderLazyList(
    rows: List<String>,
    onMove: (from: Int, to: Int) -> Unit,
    accent: Color,
    listState: LazyListState,
    allQuickPicks: List<SongEntity>,
    dateAddedSongs: List<SongEntity>,
    recentSongs: List<SongEntity>,
    albums: List<AlbumEntity>,
    artists: List<ArtistEntity>,
    playlists: List<PlaylistEntity>,
    genres: List<Pair<String, List<SongEntity>>>,
    songs: List<SongEntity>,
    onlineShelves: List<OnlineShelf>,
    onlineArtists: List<OnlineCollection>,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val songsByPath = remember(songs) { songs.associateBy { it.path } }

    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }

    fun thumbsFor(id: String): List<ReorderThumb> = when (id) {
        "quick_picks" -> allQuickPicks.take(4).map {
            ReorderThumb(path = it.artPath, cornerRadiusDp = 4, isSong = true)
        }
        "songs" -> dateAddedSongs.take(4).map {
            ReorderThumb(path = it.artPath, cornerRadiusDp = 4, isSong = true)
        }
        "recent" -> recentSongs.take(4).map {
            ReorderThumb(path = it.artPath, cornerRadiusDp = 4, isSong = true)
        }
        "genres" -> genres.take(4).mapNotNull { (_, gSongs) ->
            gSongs.firstOrNull()?.let { ReorderThumb(path = it.artPath, cornerRadiusDp = 4, isSong = true) }
        }
        "albums" -> albums.take(4).map {
            ReorderThumb(path = it.artPath, cornerRadiusDp = 8)
        }
        "artists" -> artists.take(4).map { a ->
            val img = a.artistImageUrl
            val isUrl = img != null && img.startsWith("http")
            ReorderThumb(
                url = if (isUrl) img else null,
                path = if (isUrl) null else (img ?: a.artPath),
                round = true,
            )
        }
        "playlists" -> playlists.take(4).map { pl ->
            val cover = pl.coverPath ?: pl.songPaths.firstNotNullOfOrNull { songsByPath[it]?.artPath }
            ReorderThumb(path = cover, cornerRadiusDp = 8)
        }
        "online_artists" -> onlineArtists.mapNotNull { it.thumbnail }.take(4).map { u ->
            ReorderThumb(url = u, round = true, cornerRadiusDp = 5)
        }
        "online_feed", "online_more" -> {
            val slice = if (id == "online_feed") onlineShelves.take(2) else onlineShelves.drop(2)
            slice.flatMap { sh ->
                sh.songs.mapNotNull { it.thumbnail } + sh.collections.mapNotNull { it.thumbnail }
            }.take(4).map { u ->
                ReorderThumb(url = u, cornerRadiusDp = 5)
            }
        }
        else -> emptyList()
    }

    fun handleDragStep(fromIdx: Int, dy: Float): Int {
        dragDeltaY += dy
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val currentInfo = visibleItems.firstOrNull { it.index == fromIdx } ?: return fromIdx
        val currentCenter = currentInfo.offset + currentInfo.size / 2f + dragDeltaY
        val targetInfo = visibleItems.firstOrNull { item ->
            item.index in rows.indices &&
                item.index != fromIdx &&
                currentCenter >= item.offset &&
                currentCenter <= item.offset + item.size
        }
        if (targetInfo != null) {
            val newIdx = targetInfo.index
            val offsetDiff = targetInfo.offset - currentInfo.offset
            onMove(fromIdx, newIdx)
            dragDeltaY -= offsetDiff.toFloat()
            TouchHaptics.selection(view)
            return newIdx
        }
        return fromIdx
    }

    val a11yHint = stringResource(R.string.reorderRowA11yHint)
    val moveUpLabel = stringResource(R.string.reorderMoveUp)
    val moveDownLabel = stringResource(R.string.reorderMoveDown)

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 140.dp),
    ) {
        itemsIndexed(rows, key = { _, id -> id }) { index, id ->
            val meta = rememberHomeRowMeta(id)
            val thumbs = remember(id, allQuickPicks, dateAddedSongs, recentSongs, albums, artists, playlists, genres, onlineShelves, onlineArtists) {
                thumbsFor(id)
            }
            val isDragging = draggingIndex == index
            val liftT by animateFloatAsState(
                targetValue = if (isDragging) 1f else 0f,
                animationSpec = tween(
                    durationMillis = AppDurations.short4,
                    easing = AppCurves.easeOut,
                ),
                label = "reorderCardLift",
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging || liftT > 0.01f) 2f else 0f)
                    .offset {
                        if (isDragging) IntOffset(0, dragDeltaY.roundToInt()) else IntOffset.Zero
                    }
                    .graphicsLayer {
                        val s = 1f + 0.03f * liftT
                        scaleX = s
                        scaleY = s
                    }
                    .pointerInput(id, rows.size) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                TouchHaptics.medium(view)
                                draggingIndex = rows.indexOf(id)
                                dragDeltaY = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (draggingIndex in rows.indices) {
                                    draggingIndex = handleDragStep(draggingIndex, dragAmount.y)
                                }
                            },
                            onDragEnd = {
                                TouchHaptics.light(view)
                                draggingIndex = -1
                                dragDeltaY = 0f
                            },
                            onDragCancel = {
                                draggingIndex = -1
                                dragDeltaY = 0f
                            },
                        )
                    }
                    .semantics {
                        contentDescription = meta.title
                        stateDescription = a11yHint
                        customActions = buildList {
                            if (index > 0) {
                                add(
                                    CustomAccessibilityAction(moveUpLabel) {
                                        onMove(index, index - 1)
                                        true
                                    },
                                )
                            }
                            if (index < rows.lastIndex) {
                                add(
                                    CustomAccessibilityAction(moveDownLabel) {
                                        onMove(index, index + 1)
                                        true
                                    },
                                )
                            }
                        }
                    },
            ) {
                HomeReorderCard(
                    title = meta.title,
                    icon = meta.icon,
                    thumbs = thumbs,
                    liftT = liftT,
                    accent = accent,
                    onHandleDragStart = {
                        TouchHaptics.medium(view)
                        draggingIndex = rows.indexOf(id)
                        dragDeltaY = 0f
                    },
                    onHandleDrag = { dy ->
                        if (draggingIndex in rows.indices) {
                            draggingIndex = handleDragStep(draggingIndex, dy)
                        }
                    },
                    onHandleDragEnd = {
                        TouchHaptics.light(view)
                        draggingIndex = -1
                        dragDeltaY = 0f
                    },
                )
            }
        }
    }
}

@Composable
private fun HomeReorderCard(
    title: String,
    icon: ImageVector,
    thumbs: List<ReorderThumb>,
    liftT: Float,
    accent: Color,
    onHandleDragStart: () -> Unit,
    onHandleDrag: (Float) -> Unit,
    onHandleDragEnd: () -> Unit,
) {
    val liftModifier = if (liftT > 0.005f) {
        Modifier
            .padding(ReorderCardMargin)
            .shadow(
                elevation = (18f * liftT).dp,
                shape = ReorderCardShape,
                ambientColor = Color.Black.copy(alpha = 0.4f * liftT),
                spotColor = Color.Black.copy(alpha = 0.4f * liftT),
            )
            .border(1.5.dp, accent.copy(alpha = liftT), ReorderCardShape)
    } else {
        Modifier
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        MochyCardRow(
            margin = ReorderCardMargin,
            icon = icon,
            title = title,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (thumbs.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .width(40.dp + 26.dp * (thumbs.size - 1))
                                .height(40.dp),
                        ) {
                            thumbs.forEachIndexed { i, thumb ->
                                val shape = if (thumb.round) {
                                    CircleShape
                                } else {
                                    RoundedCornerShape(thumb.cornerRadiusDp.dp)
                                }
                                Box(
                                    modifier = Modifier
                                        .offset(x = (26 * i).dp)
                                        .size(40.dp)
                                        .clip(shape),
                                ) {
                                    if (thumb.isSong) {
                                        SongArtwork(
                                            artPath = thumb.path,
                                            isCurrent = false,
                                            isPlaying = false,
                                            size = 40.dp,
                                            borderRadius = RoundedCornerShape(AppRadius.xs),
                                            showIndicator = false,
                                        )
                                    } else {
                                        OptimizedImage(
                                            imagePath = thumb.path,
                                            imageUrl = thumb.url,
                                            width = 40.dp,
                                            height = 40.dp,
                                            borderRadius = shape,
                                            placeholder = {
                                                Box(
                                                    Modifier
                                                        .fillMaxSize()
                                                        .background(Color.White.copy(alpha = 0.10f)),
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(AppSpacing.s8))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { onHandleDragStart() },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        onHandleDrag(dragAmount.y)
                                    },
                                    onDragEnd = { onHandleDragEnd() },
                                    onDragCancel = { onHandleDragEnd() },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragHandle,
                            contentDescription = null,
                            tint = MochyColors.secondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            },
        )
        if (liftT > 0.005f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(liftModifier),
            )
        }
    }
}
