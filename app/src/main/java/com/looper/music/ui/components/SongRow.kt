package com.looper.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.LooperAssetIcon
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.db.SongEntity
import java.io.File

@Composable
fun ArtworkBox(
    artPath: String?,
    contentDescription: String?,
    size: Dp = 48.dp,
    cornerRadius: Dp = AppRadius.xs,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(AppColors.Grey1E),
        contentAlignment = Alignment.Center,
    ) {
        if (!artPath.isNullOrBlank()) {
            val model: Any = if (artPath.startsWith("http://") || artPath.startsWith("https://")) {
                artPath
            } else {
                File(artPath)
            }
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LooperAssetIcon(
                assetPath = AppIcons.songs,
                contentDescription = null,
                tint = AppColors.Grey80,
                size = size * 0.45f,
            )
        }
    }
}

@Composable
fun SongPlaybackOverlay(
    isPlaying: Boolean,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    indicatorSize: Dp = 24.dp,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        SongPlaybackIndicator(
            isPlaying = isPlaying,
            size = indicatorSize,
            accent = accent,
        )
    }
}

@Composable
fun SongPlaybackIndicator(
    isPlaying: Boolean,
    size: Dp = 24.dp,
    accent: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "eqBars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "eqPhase",
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = modifier.height(size * 0.67f),
    ) {
        val heights = if (isPlaying) {
            listOf(
                0.35f + 0.65f * phase,
                0.95f - 0.55f * phase,
                0.45f + 0.50f * (1f - phase),
                0.75f - 0.40f * phase,
            )
        } else {
            listOf(0.45f, 0.80f, 0.55f, 0.70f)
        }
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width((size * 0.125f).coerceAtLeast(2.dp))
                    .height((size * 0.67f * frac).coerceAtLeast(3.dp))
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(accent),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: SongEntity,
    isCurrent: Boolean,
    showAlbum: Boolean = true,
    isPlaying: Boolean = false,
    collectionIndex: Int? = null,
    isSelected: Boolean = false,
    isOfflineUnavailable: Boolean = false,
    lyricSnippet: String? = null,
    highlightedTitle: AnnotatedString? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onArtistClick: (() -> Unit)? = null,
    onFavoriteClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "songRowPress",
    )

    val subtitle = buildString {
        append(song.artist ?: "Unknown Artist")
        if (showAlbum && !song.album.isNullOrBlank()) {
            append(" • ")
            append(song.album)
        }
    }

    val rowBg by animateColorAsState(
        targetValue = if (isSelected) accent.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "songRowBg",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .alpha(if (isOfflineUnavailable) 0.45f else 1f)
            .background(rowBg)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s8),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (collectionIndex != null) {
                Text(
                    text = collectionIndex.toString(),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCurrent) accent else AppColors.Grey80,
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(28.dp),
                )
                Spacer(Modifier.width(AppSpacing.s8))
            }

            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(AppRadius.xs)),
            ) {
                ArtworkBox(
                    artPath = song.artPath,
                    contentDescription = song.title,
                    size = 52.dp,
                    cornerRadius = AppRadius.xs,
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = isCurrent,
                    enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.85f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.85f),
                ) {
                    SongPlaybackOverlay(isPlaying = isPlaying, accent = accent)
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSelected,
                    enter = fadeIn(tween(160)) + scaleIn(tween(160), initialScale = 0.78f),
                    exit = fadeOut(tween(130)) + scaleOut(tween(130), targetScale = 0.78f),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        LooperAssetIcon(
                            assetPath = AppIcons.settingsCheck,
                            contentDescription = "Selected",
                            tint = accent,
                            size = 22.dp,
                        )
                    }
                }
            }

            Spacer(Modifier.width(AppSpacing.s12))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (highlightedTitle != null) {
                        Text(
                            text = highlightedTitle,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = if (isCurrent) accent else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    } else {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = if (isCurrent) accent else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (isOfflineUnavailable) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = "Offline unavailable",
                            tint = AppColors.Grey80,
                            modifier = Modifier.size(14.dp),
                        )
                    } else if (song.codec?.contains("FLAC", ignoreCase = true) == true) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = accent.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "FLAC",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp),
                    color = Color.White.copy(alpha = 0.50f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (onArtistClick != null) {
                        Modifier.clickable(onClick = onArtistClick)
                    } else {
                        Modifier
                    },
                )
            }

            Text(
                text = formatDuration(song.durationMs ?: 0L),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            IconButton(onClick = onFavoriteClick) {
                LooperAssetIcon(
                    assetPath = AppIcons.heart,
                    contentDescription = "Favorite",
                    tint = if (song.isFavorite) accent else AppColors.Grey80.copy(alpha = 0.45f),
                    size = AppIcons.miniPlayerIcon,
                )
            }

            if (onMoreClick != null) {
                IconButton(onClick = onMoreClick) {
                    LooperAssetIcon(
                        assetPath = AppIcons.more,
                        contentDescription = "More options",
                        tint = Color.White.copy(alpha = 0.55f),
                        size = AppIcons.miniPlayerIcon,
                    )
                }
            }
        }

        if (!lyricSnippet.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (collectionIndex != null) 36.dp else 0.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "\"$lyricSnippet\"",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontStyle = FontStyle.Italic,
                        color = Color.White.copy(alpha = 0.72f),
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}
