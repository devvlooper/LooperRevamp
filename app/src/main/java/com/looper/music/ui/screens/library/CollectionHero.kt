package com.looper.music.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.looper.music.core.navigation.CollectionType
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.LooperAssetIcon
import java.io.File

@Composable
fun CollectionHero(
    type: CollectionType,
    title: String,
    subtitle: String,
    artPath: String?,
    isShuffleActive: Boolean = false,
    isFollowing: Boolean = false,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onSort: () -> Unit,
    onMore: () -> Unit,
    onFollowToggle: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(440.dp)
            .background(Color(0xFF0A0A0A)),
    ) {
        if (!artPath.isNullOrBlank()) {
            val model: Any = if (artPath.startsWith("http")) artPath else File(artPath)
            AsyncImage(
                model = model,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.25f),
                        0.55f to Color.Black.copy(alpha = 0.45f),
                        1f to Color.Black,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            Text(
                text = title,
                fontFamily = AppFonts.family(
                    if (type == CollectionType.ARTIST) AppFonts.STACK_SANS_TEXT else AppFonts.JOST,
                ),
                fontWeight = FontWeight.Bold,
                fontSize = if (type == CollectionType.ARTIST) 56.sp else 36.sp,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HeroPillButton(
                    iconAsset = AppIcons.play,
                    label = "Play",
                    containerColor = accent,
                    contentColor = Color.Black,
                    onClick = onPlay,
                )

                HeroRoundButton(
                    iconAsset = AppIcons.shuffle,
                    contentDescription = "Shuffle",
                    containerColor = if (isShuffleActive) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f),
                    tint = if (isShuffleActive) accent else Color.White,
                    onClick = onShuffle,
                )

                HeroRoundButton(
                    icon = Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = "Sort",
                    containerColor = Color.White.copy(alpha = 0.12f),
                    tint = Color.White,
                    onClick = onSort,
                )

                if (type == CollectionType.ARTIST && onFollowToggle != null) {
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(AppRadius.full))
                            .background(if (isFollowing) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(AppRadius.full))
                            .clickable(onClick = onFollowToggle)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isFollowing) "Following" else "Follow",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                } else {
                    HeroRoundButton(
                        iconAsset = AppIcons.more,
                        contentDescription = "More",
                        containerColor = Color.White.copy(alpha = 0.12f),
                        tint = Color.White,
                        onClick = onMore,
                    )
                }
            }
        }
    }
}

/**
 * 1:1 port of `CollectionHeroBar` (`collection_hero.dart`).
 */
@Composable
fun CollectionHeroBar(
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onSort: () -> Unit,
    onMore: () -> Unit,
    isShuffleActive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HeroPillButton(
            iconAsset = AppIcons.play,
            label = "Play",
            containerColor = accent,
            contentColor = Color.Black,
            onClick = onPlay,
        )
        HeroRoundButton(
            iconAsset = AppIcons.shuffle,
            contentDescription = "Shuffle",
            containerColor = if (isShuffleActive) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f),
            tint = if (isShuffleActive) accent else Color.White,
            onClick = onShuffle,
        )
        HeroRoundButton(
            icon = Icons.AutoMirrored.Rounded.Sort,
            contentDescription = "Sort",
            containerColor = Color.White.copy(alpha = 0.12f),
            tint = Color.White,
            onClick = onSort,
        )
        HeroRoundButton(
            iconAsset = AppIcons.more,
            contentDescription = "More",
            containerColor = Color.White.copy(alpha = 0.12f),
            tint = Color.White,
            onClick = onMore,
        )
    }
}

/**
 * 1:1 port of `HeaderBackdrop` (`collection_hero.dart`).
 */
@Composable
fun HeaderBackdrop(
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = alpha.coerceIn(0f, 1f))),
    )
}

/**
 * 1:1 port of `HeroRoundButton` (`collection_hero.dart`).
 */
@Composable
fun HeroRoundButton(
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconAsset: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    containerColor: Color = Color.White.copy(alpha = 0.12f),
    tint: Color = Color.White,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(containerColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            iconAsset != null -> LooperAssetIcon(
                assetPath = iconAsset,
                contentDescription = contentDescription,
                tint = tint,
                size = AppIcons.miniPlayerIcon,
            )
            icon != null -> Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 1:1 port of `HeroPillButton` (`collection_hero.dart`).
 */
@Composable
fun HeroPillButton(
    iconAsset: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = Color.Black,
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(AppRadius.full))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LooperAssetIcon(
            assetPath = iconAsset,
            contentDescription = label,
            tint = contentColor,
            size = 22.dp,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = contentColor,
        )
    }
}
