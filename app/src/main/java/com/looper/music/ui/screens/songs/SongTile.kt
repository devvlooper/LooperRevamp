package com.looper.music.ui.screens.songs

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.R
import com.looper.music.core.theme.AppAssets
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperPlayingGif
import com.looper.music.core.utils.Motion
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongEntity
import com.looper.music.data.scanner.ArtistNames
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.HighlightedText
import com.looper.music.ui.components.OptimizedImage
import com.looper.music.ui.components.PlaylistReorderableListener
import com.looper.music.ui.components.QueueToggle
import com.looper.music.ui.components.SongArtistPickerSheet
import com.looper.music.ui.components.SongFavoriteButton

/**
 * Song list row matching `lib/features/library/presentation/widgets/songs/song_tile.dart`.
 */
@Composable
fun SongTile(
    song: SongEntity,
    songs: List<SongEntity>,
    modifier: Modifier = Modifier,
    searchQuery: String? = null,
    playlist: PlaylistEntity? = null,
    showAlbum: Boolean = false,
    showAlbumNextToArtist: Boolean = false,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    isUncachedOnline: Boolean = false,
    isQueued: Boolean? = null,
    onToggleQueue: (() -> Unit)? = null,
    onTap: (() -> Unit)? = null,
    onToggleSelect: (() -> Unit)? = null,
    onEnterSelection: (() -> Unit)? = null,
    collectionIndex: Int? = null,
    reorderIndex: Int? = null,
    highlightTitle: Boolean = false,
    onPlay: (() -> Unit)? = null,
    onArtistClick: ((String) -> Unit)? = null,
    onFavoriteClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    onShowMessage: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val assets = context.assets
    val accent = MaterialTheme.colorScheme.primary
    val reduced = Motion.reducedOf()
    val isCollection = collectionIndex != null || playlist != null

    val unknownArtist = stringResource(R.string.unknownArtist)
    val unknownAlbum = stringResource(R.string.unknownAlbum)
    val onlineTurnedOffMsg = stringResource(R.string.onlineMusicTurnedOff)

    val songSubtitle = remember(song.artist, song.album, showAlbum, isCollection, showAlbumNextToArtist, unknownArtist, unknownAlbum) {
        val artist = song.artist?.trim().orEmpty().ifEmpty { unknownArtist }
        if (!((showAlbum || isCollection) && showAlbumNextToArtist)) {
            artist
        } else {
            val album = song.album?.trim().orEmpty().ifEmpty { unknownAlbum }
            "$artist • $album"
        }
    }

    val snippet = remember(searchQuery, song.lyrics) {
        if (!searchQuery.isNullOrEmpty() && !song.lyrics.isNullOrEmpty()) {
            extractLyricSnippet(song.lyrics, searchQuery)
        } else {
            null
        }
    }

    var artistPickerCandidates by remember { mutableStateOf<List<String>?>(null) }

    val rowBackground by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.08f) else Color.Transparent,
        animationSpec = tween(durationMillis = AppDurations.short3, easing = AppCurves.standard),
        label = "songTileBg",
    )

    val rowContent: @Composable () -> Unit = {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(rowBackground)
                .alpha(if (isUncachedOnline) 0.45f else 1f),
        ) {
            SongTileBouncyTap(
                reducedMotion = reduced,
                onTap = {
                    if (selectionMode) {
                        onToggleSelect?.invoke()
                        return@SongTileBouncyTap
                    }
                    if (isUncachedOnline) {
                        onShowMessage?.invoke(onlineTurnedOffMsg)
                        return@SongTileBouncyTap
                    }
                    onPlay?.invoke()
                    onTap?.invoke()
                },
                onLongPress = if (selectionMode) null else onEnterSelection,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (collectionIndex != null) AppSpacing.s8 else AppSpacing.s24,
                            end = AppSpacing.s4,
                            top = AppSpacing.s8,
                            bottom = AppSpacing.s8,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (collectionIndex != null) {
                        QueueToggle(
                            queued = isQueued,
                            isCurrent = isCurrent,
                            width = 32.dp,
                            height = 52.dp,
                            alignment = Alignment.CenterStart,
                            enabled = !selectionMode && !isUncachedOnline,
                            onToggle = { onToggleQueue?.invoke() },
                        ) {
                            Box(
                                modifier = Modifier.width(AppSpacing.s20),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${collectionIndex + 1}",
                                    maxLines = 1,
                                    style = AppFonts.familyStyle(
                                        assets = assets,
                                        familyName = AppFonts.JOST,
                                        color = Color.White.copy(alpha = 0.5f),
                                        fontSize = 11.sp,
                                    ),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(AppRadius.xs)),
                    ) {
                        OptimizedImage(
                            imagePath = song.artPath,
                            width = 52.dp,
                            height = 52.dp,
                            borderRadius = RoundedCornerShape(AppRadius.xs),
                        )

                        if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                LooperPlayingGif(
                                    size = 24.dp,
                                    tint = Color.White,
                                    isPlaying = isPlaying,
                                )
                            }
                        }

                        if (selectionMode) {
                            val overlayColor by animateColorAsState(
                                targetValue = if (selected) Color.Black.copy(alpha = 0.35f) else Color.Transparent,
                                animationSpec = tween(durationMillis = AppDurations.short3, easing = AppCurves.standard),
                                label = "songTileSelOverlay",
                            )
                            val checkAlpha by animateFloatAsState(
                                targetValue = if (selected) 1f else 0f,
                                animationSpec = tween(durationMillis = AppDurations.short3, easing = AppCurves.emphasized),
                                label = "songTileSelAlpha",
                            )
                            val checkScale by animateFloatAsState(
                                targetValue = if (selected || reduced) 1f else 0.9f,
                                animationSpec = tween(durationMillis = AppDurations.short3, easing = AppCurves.emphasized),
                                label = "songTileSelScale",
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(overlayColor),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .graphicsLayer {
                                            alpha = checkAlpha
                                            scaleX = checkScale
                                            scaleY = checkScale
                                        },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(AppSpacing.s16))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (highlightTitle && !isCurrent && !searchQuery.isNullOrEmpty()) {
                            HighlightedText(
                                text = song.title,
                                query = searchQuery,
                                baseStyle = AppFonts.familyStyle(
                                    assets = assets,
                                    familyName = AppFonts.JOST,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                highlightStyle = SpanStyle(
                                    color = accent,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        } else {
                            Text(
                                text = song.title,
                                style = AppFonts.familyStyle(
                                    assets = assets,
                                    familyName = AppFonts.JOST,
                                    color = if (isCurrent) accent else Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(Modifier.height(2.dp))

                        val canTapArtist = !selectionMode && !song.artist.isNullOrBlank() && onArtistClick != null
                        Row(
                            modifier = Modifier
                                .then(
                                    if (canTapArtist) {
                                        Modifier.clickable {
                                            val candidates = ArtistNames.strongOnly.namesFor(song.artist, song.title)
                                            if (candidates.size > 1) {
                                                artistPickerCandidates = candidates
                                            } else if (candidates.isNotEmpty()) {
                                                onArtistClick?.invoke(candidates.first())
                                            }
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isUncachedOnline) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.54f),
                                    modifier = Modifier.size(12.dp),
                                )
                                Spacer(Modifier.width(AppSpacing.s4))
                            }
                            Text(
                                text = songSubtitle,
                                style = AppFonts.familyStyle(
                                    assets = assets,
                                    familyName = AppFonts.JOST,
                                    color = Color.White.copy(alpha = 0.50f),
                                    fontSize = 14.sp,
                                    lineHeight = (14f * 1.2f).sp,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (!snippet.isNullOrEmpty()) {
                            Spacer(Modifier.height(AppSpacing.s6))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(AppRadius.md))
                                    .background(accent.copy(alpha = 0.06f))
                                    .border(0.8.dp, accent.copy(alpha = 0.12f), RoundedCornerShape(AppRadius.md))
                                    .padding(horizontal = AppSpacing.s8, vertical = AppSpacing.s6),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FormatQuote,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(9.dp),
                                )
                                Spacer(Modifier.width(AppSpacing.s6))
                                Box(modifier = Modifier.weight(1f)) {
                                    HighlightedText(
                                        text = snippet,
                                        query = searchQuery.orEmpty(),
                                        baseStyle = AppFonts.familyStyle(
                                            assets = assets,
                                            familyName = AppFonts.JOST,
                                            color = Color.White.copy(alpha = 0.75f),
                                            fontSize = 11.sp,
                                            fontStyle = FontStyle.Italic,
                                        ),
                                        highlightStyle = SpanStyle(
                                            color = accent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            fontStyle = FontStyle.Italic,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isCollection && onFavoriteClick != null) {
                            SongFavoriteButton(
                                isFavorite = song.isFavorite,
                                onToggle = onFavoriteClick,
                            )
                        }
                        if (onMoreClick != null) {
                            IconButton(
                                onClick = onMoreClick,
                                modifier = if (isCollection) Modifier.size(width = 32.dp, height = 36.dp) else Modifier,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.otherMenu),
                                    tint = Color(0xFF9E9E9E),
                                    modifier = Modifier.size(if (isCollection) 20.dp else 24.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (reorderIndex != null) {
        PlaylistReorderableListener {
            rowContent()
        }
    } else {
        rowContent()
    }

    val pickerArtists = artistPickerCandidates
    if (!pickerArtists.isNullOrEmpty()) {
        SongArtistPickerSheet(
            artists = pickerArtists,
            onSelect = { chosen ->
                artistPickerCandidates = null
                onArtistClick?.invoke(chosen)
            },
            onDismiss = { artistPickerCandidates = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongTileBouncyTap(
    reducedMotion: Boolean,
    onTap: () -> Unit,
    onLongPress: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) 0.97f else 1.0f,
        animationSpec = tween(durationMillis = AppDurations.short2, easing = AppCurves.easeOut),
        label = "songTilePressScale",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (scale != 1.0f) {
                    Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onTap,
                onLongClick = if (onLongPress != null) {
                    {
                        TouchHaptics.medium(view)
                        onLongPress()
                    }
                } else {
                    null
                },
            ),
    ) {
        content()
    }
}

private fun extractLyricSnippet(lyrics: String, query: String): String? {
    val lowerLyrics = lyrics.lowercase()
    val lowerQuery = query.lowercase()
    val index = lowerLyrics.indexOf(lowerQuery)
    if (index == -1) return null

    var start = index
    var truncatedStart = false
    while (start > 0 && lyrics[start - 1] != '\n') {
        start--
        if (index - start > 40) {
            truncatedStart = true
            break
        }
    }

    var end = index + query.length
    var truncatedEnd = false
    while (end < lyrics.length && lyrics[end] != '\n') {
        end++
        if (end - index > 60) {
            truncatedEnd = true
            break
        }
    }

    var snippet = lyrics.substring(start, end).trim()
    if (truncatedStart) snippet = "...$snippet"
    if (truncatedEnd) snippet = "$snippet..."
    return snippet
}
