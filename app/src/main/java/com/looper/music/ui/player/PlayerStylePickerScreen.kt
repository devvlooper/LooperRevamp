package com.looper.music.ui.player

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.data.db.SongEntity
import com.looper.music.ui.components.ArtworkBox
import kotlin.math.abs

private val PICKER_STYLES: List<PlayerStyle> = PlayerStyle.entries.filter { it != PlayerStyle.Linear }

@Composable
fun PlayerStylePickerScreen(
    currentStyle: PlayerStyle,
    song: SongEntity?,
    accentColor: Color,
    onSelectStyle: (PlayerStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val initialPage = PICKER_STYLES.indexOf(currentStyle).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { PICKER_STYLES.size })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.88f))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Player Style",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val cardFraction = if (isLandscape) 0.62f else 270f / 402f
                val cardWidth = maxWidth * cardFraction
                val sidePadding = ((maxWidth - cardWidth) / 2f).coerceAtLeast(16.dp)

                HorizontalPager(
                    state = pagerState,
                    pageSize = PageSize.Fixed(cardWidth),
                    contentPadding = PaddingValues(horizontal = sidePadding),
                    pageSpacing = 16.dp,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val style = PICKER_STYLES[page]
                    val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                    val scale = 1f - abs(pageOffset).coerceIn(0f, 1f) * 0.08f
                    val isSelected = style == currentStyle

                    StylePreviewCard(
                        style = style,
                        song = song,
                        accentColor = accentColor,
                        isSelected = isSelected,
                        onClick = {
                            onSelectStyle(style)
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 12.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            },
                    )
                }
            }

            val focusedStyle = PICKER_STYLES[pagerState.currentPage]
            Button(
                onClick = {
                    onSelectStyle(focusedStyle)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .height(50.dp),
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Use ${focusedStyle.label}",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
            }
        }
    }
}

@Composable
private fun StylePreviewCard(
    style: PlayerStyle,
    song: SongEntity?,
    accentColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (isSelected) accentColor else Color.White.copy(alpha = 0.14f)
    val artShape = when (style) {
        PlayerStyle.Arc -> ArchArtShape
        PlayerStyle.Disc -> CircleShape
        PlayerStyle.M3Scallop -> ScallopEdgeShape
        PlayerStyle.M3Clover -> CloverArtShape
        PlayerStyle.M3Burst -> BurstArtShape
        PlayerStyle.Capsule -> RoundedCornerShape(48.dp)
        PlayerStyle.Asymmetric -> RoundedCornerShape(topStart = 28.dp, bottomEnd = 28.dp, topEnd = 6.dp, bottomStart = 6.dp)
        else -> RoundedCornerShape(14.dp)
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF141414))
            .border(if (isSelected) 2.dp else 1.dp, borderColor, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = style.label,
            color = if (isSelected) accentColor else Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Box(
            modifier = Modifier
                .size(170.dp)
                .clip(artShape),
            contentAlignment = Alignment.Center,
        ) {
            ArtworkBox(
                artPath = song?.artworkPath,
                contentDescription = style.label,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = song?.title ?: "Now Playing",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = song?.artist ?: "Artist",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
    }
}

/**
 * 1:1 port of `HoldForPlayerStyles` (`lib/ui/android/player/expanded/player_style_picker.dart`).
 */
@Composable
fun HoldForPlayerStyles(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Hold for Player Styles",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
