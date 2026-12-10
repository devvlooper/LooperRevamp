package com.looper.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/**
 * The italic "i" glyph from `assets/icons/app/info.svg`, tinted.
 */
@Composable
fun InfoGlyph(
    modifier: Modifier = Modifier,
    height: Dp = 13.dp,
    color: Color = Color.White,
) {
    AsyncImage(
        model = "file:///android_asset/icons/app/info.svg",
        contentDescription = null,
        modifier = modifier.height(height),
        contentScale = ContentScale.FillHeight,
        colorFilter = ColorFilter.tint(color),
    )
}

/**
 * Round "i" button (Figma Frame 68017): 37.dp diameter, 5% white fill, with italic i 13.dp tall.
 */
@Composable
fun InfoCircleButton(
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    tooltip: String? = null,
) {
    Box(
        modifier = modifier
            .size(37.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.05f))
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
        InfoGlyph()
    }
}
