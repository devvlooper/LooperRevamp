package com.looper.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperAssetIcon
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
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppSpacing
import java.io.File

@Composable
fun LargeTabHeader(
    eyebrow: String,
    title: String,
    navbarStyle: NavbarStyle = NavbarStyle.Premium,
    profilePhotoPath: String? = null,
    onSearchClick: (() -> Unit)? = null,
    onProfileClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 24.dp, top = 20.dp, end = 20.dp, bottom = 16.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (eyebrow.isNotBlank()) {
                Text(
                    text = eyebrow,
                    fontFamily = AppFonts.family(AppFonts.JOST),
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    lineHeight = (22f * 1.05f).sp,
                    color = Color.White.copy(alpha = 0.50f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = title,
                fontFamily = AppFonts.family(AppFonts.JOST),
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = (32f * 1.05f).sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s6),
        ) {
            trailingContent?.invoke()

            if (navbarStyle == NavbarStyle.Classic && onSearchClick != null) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(onClick = onSearchClick),
                    contentAlignment = Alignment.Center,
                ) {
                    LooperAssetIcon(
                        assetPath = AppIcons.search,
                        contentDescription = "Search",
                        tint = Color.White,
                        size = AppIcons.miniPlayerIcon,
                    )
                }
            }

            if (onProfileClick != null) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(onClick = onProfileClick),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!profilePhotoPath.isNullOrBlank()) {
                        val model: Any = if (profilePhotoPath.startsWith("http")) {
                            profilePhotoPath
                        } else {
                            File(profilePhotoPath)
                        }
                        AsyncImage(
                            model = model,
                            contentDescription = "Profile",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape),
                        )
                    } else {
                        LooperAssetIcon(
                            assetPath = AppIcons.settingsUserCircle,
                            contentDescription = "Profile",
                            tint = Color.White,
                            size = AppIcons.miniPlayerIcon,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TabHeaderFade(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.85f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
    }
}
