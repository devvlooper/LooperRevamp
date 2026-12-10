package com.looper.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.looper.music.R
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppSpacing
import com.looper.music.platform.TouchHaptics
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
    titleChild: (@Composable () -> Unit)? = null,
    showSearch: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
    val searchLabel = stringResource(R.string.search)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = AppSpacing.s24, top = AppSpacing.s20, end = AppSpacing.s20, bottom = AppSpacing.s16),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (eyebrow.isNotBlank()) {
                Text(
                    text = eyebrow,
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        color = Color.White.copy(alpha = 0.50f),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = (22f * 1.05f).sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (titleChild != null) {
                titleChild()
            } else {
                Text(
                    text = title,
                    style = AppFonts.familyStyle(
                        assets = assets,
                        familyName = AppFonts.JOST,
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = (32f * 1.05f).sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s6),
        ) {
            trailingContent?.invoke()

            if (showSearch && navbarStyle == NavbarStyle.Classic && onSearchClick != null) {
                RoundIconButton(
                    icon = Icons.Rounded.Search,
                    tooltip = searchLabel,
                    onTap = {
                        TouchHaptics.light(view)
                        onSearchClick()
                    },
                )
            }

            if (onProfileClick != null) {
                RoundIconButton(
                    icon = Icons.Rounded.Person,
                    tooltip = stringResource(R.string.account),
                    onTap = {
                        TouchHaptics.light(view)
                        onProfileClick()
                    },
                    content = if (!profilePhotoPath.isNullOrBlank()) {
                        {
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
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/**
 * The filled 42.dp circle button from the tab headers (`large_tab_header.dart`).
 */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    tooltip: String? = null,
    content: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.11f))
            .then(
                if (tooltip != null) {
                    Modifier.semantics { contentDescription = tooltip }
                } else {
                    Modifier
                },
            )
            .clickable(role = Role.Button, onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        if (content != null) {
            content()
        } else {
            Icon(
                imageVector = icon,
                contentDescription = tooltip,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
fun TabHeaderFade(
    visible: Boolean,
    modifier: Modifier = Modifier,
    seeThrough: Boolean = false,
    surfaceColor: Color = MaterialTheme.colorScheme.surface,
) {
    if (seeThrough) return
    val stops = floatArrayOf(0.0f, 0.3f, 0.5f, 0.7f, 0.88f, 1.0f)
    val fade = floatArrayOf(1.0f, 1.0f, 0.7f, 0.3f, 0.08f, 0.0f)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(AppDurations.short4)),
        exit = fadeOut(tween(AppDurations.short4)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(
                    Brush.verticalGradient(
                        colorStops = stops.zip(fade.map { surfaceColor.copy(alpha = it) }).toTypedArray(),
                    ),
                ),
        )
    }
}
