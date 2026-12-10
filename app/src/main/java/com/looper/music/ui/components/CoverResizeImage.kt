package com.looper.music.ui.components

import android.content.Context
import coil3.request.ImageRequest
import java.io.File

data class CoverResizeImageKey(
    val path: String,
    val width: Int?,
    val height: Int?,
)

/**
 * Decode-capped Coil [ImageRequest] factory matching `cover_resize_image.dart`.
 */
object CoverResizeImage {
    fun buildRequest(
        context: Context,
        key: CoverResizeImageKey,
    ): ImageRequest {
        val isUrl = key.path.startsWith("http://") || key.path.startsWith("https://")
        return ImageRequest.Builder(context)
            .data(if (isUrl) key.path else File(key.path))
            .apply {
                val w = key.width
                val h = key.height
                if (w != null && h != null && w > 0 && h > 0) {
                    size(w, h)
                } else if (w != null && w > 0) {
                    size(w, w)
                }
                if (isUrl) {
                    val cacheKey = artCacheKey(key.path)
                    diskCacheKey(cacheKey)
                    memoryCacheKey(cacheKey)
                }
            }
            .build()
    }
}
