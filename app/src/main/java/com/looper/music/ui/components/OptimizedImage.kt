package com.looper.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import java.io.File
import java.net.URI

/**
 * Cache key for a cover URL: YouTube thumbnails (`ytimg.com`) carry changing signature query
 * params (`sqp`, `rs`) for the same picture, so key them by path alone.
 */
fun artCacheKey(url: String): String {
    val q = url.indexOf('?')
    if (q < 0) return url
    val host = runCatching { URI(url).host }.getOrNull().orEmpty()
    return if (host.endsWith("ytimg.com")) url.substring(0, q) else url
}

/**
 * Shared artwork loader matching `optimized_image.dart` (4000-entry / 120-day Coil disk cache,
 * decode size cap, and `White @ 0.04f` fallback with `MusicNote` `White @ 0.3f`).
 */
@Composable
fun OptimizedImage(
    modifier: Modifier = Modifier,
    imagePath: String? = null,
    imageUrl: String? = null,
    width: Dp? = null,
    height: Dp? = null,
    borderRadius: Shape = RectangleShape,
    placeholder: (@Composable () -> Unit)? = null,
    fit: ContentScale = ContentScale.Crop,
    cacheWidth: Int? = null,
    cacheHeight: Int? = null,
) {
    val resolvedUrl = imageUrl ?: imagePath?.takeIf {
        it.startsWith("http://") || it.startsWith("https://")
    }
    val resolvedPath = if (resolvedUrl == null) imagePath else null

    val iconSize = if (width != null && width.value.isFinite()) {
        (width * 0.5f).coerceIn(16.dp, 48.dp)
    } else {
        32.dp
    }

    val fallback: @Composable () -> Unit = {
        if (placeholder != null) {
            placeholder()
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.04f), borderRadius),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }

    val modelData: Any? = when {
        !resolvedUrl.isNullOrBlank() -> resolvedUrl
        !resolvedPath.isNullOrBlank() -> File(resolvedPath)
        else -> null
    }

    val sizeModifier = modifier
        .then(if (width != null && height != null) Modifier.size(width, height) else Modifier)
        .clip(borderRadius)

    if (modelData == null) {
        Box(modifier = sizeModifier) { fallback() }
        return
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val decodeW = cacheWidth ?: width?.let { with(density) { it.roundToPx() } } ?: 400
    val decodeH = cacheHeight ?: height?.let { with(density) { it.roundToPx() } } ?: decodeW

    val request = ImageRequest.Builder(context)
        .data(modelData)
        .size(decodeW.coerceAtLeast(1), decodeH.coerceAtLeast(1))
        .apply {
            if (resolvedUrl != null) {
                diskCacheKey(artCacheKey(resolvedUrl))
                memoryCacheKey(artCacheKey(resolvedUrl))
            }
        }
        .crossfade(false)
        .build()

    SubcomposeAsyncImage(
        model = request,
        contentDescription = null,
        contentScale = fit,
        modifier = sizeModifier,
        loading = { fallback() },
        error = { fallback() },
    )
}
