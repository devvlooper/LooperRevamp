package com.looper.music.ui.shell

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Rect as AndroidRect
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.looper.music.core.defaults.AppBackgroundMode
import com.looper.music.core.defaults.AppBlurStyle
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.navigation.RootTab
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.features.artwork.AnimatedArtwork
import com.looper.music.ui.components.AnimatedArtworkWidget
import com.looper.music.ui.shaders.DitheredPlayerGradientBackground
import com.looper.music.ui.shaders.PlayerBackgroundSwitcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Figma-compatible image adjustments, each in `-1f..1f` (`0f = unchanged`).
 * Mirrors `ArtAdjust` typedef from `blurred_background_art.dart`.
 */
data class ArtAdjust(
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
)

/**
 * Applies [adjust] to opaque RGBA8888 pixels in place, matching `adjustPixels` in
 * `blurred_background_art.dart` (fill adjustments before layer blur).
 */
fun adjustPixels(rgba: ByteArray, adjust: ArtAdjust) {
    val ex = 2.0.pow(adjust.exposure.toDouble()).toFloat()
    val con = 1f + 0.5f * adjust.contrast
    val sat = 1f + adjust.saturation
    var i = 0
    while (i + 2 < rgba.size) {
        var r = (rgba[i].toInt() and 0xFF) / 255f * ex
        var g = (rgba[i + 1].toInt() and 0xFF) / 255f * ex
        var b = (rgba[i + 2].toInt() and 0xFF) / 255f * ex
        val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
        // Highlights act above mid grey, shadows below it.
        val hw = ((l - 0.5f) * 2f).coerceIn(0f, 1f)
        val sw = (1f - l * 2f).coerceIn(0f, 1f)
        val tone = 1f + 0.5f * (adjust.highlights * hw + adjust.shadows * sw)
        r = (r * tone - 0.5f) * con + 0.5f
        g = (g * tone - 0.5f) * con + 0.5f
        b = (b * tone - 0.5f) * con + 0.5f
        val l2 = 0.2126f * r + 0.7152f * g + 0.0722f * b
        rgba[i] = ((l2 + (r - l2) * sat) * 255f).roundToInt().coerceIn(0, 255).toByte()
        rgba[i + 1] = ((l2 + (g - l2) * sat) * 255f).roundToInt().coerceIn(0, 255).toByte()
        rgba[i + 2] = ((l2 + (b - l2) * sat) * 255f).roundToInt().coerceIn(0, 255).toByte()
        i += 4
    }
}

private const val kBlurLongSidePx = 256f
private const val kSoftBlurScale = 8
private const val kMaxBlurCacheEntries = 8

private object BlurredArtCache {
    private val map = object : LinkedHashMap<String, ImageBitmap>(kMaxBlurCacheEntries + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
            return size > kMaxBlurCacheEntries
        }
    }

    @Synchronized
    fun get(key: String): ImageBitmap? = map[key]

    @Synchronized
    fun put(key: String, bitmap: ImageBitmap) {
        map[key] = bitmap
    }
}

fun activeDarknessForTab(
    tab: RootTab,
    homeDarkness: Float = AppDefaults.HOME_DARKNESS,
    songsDarkness: Float = AppDefaults.SONGS_DARKNESS,
    libraryDarkness: Float = AppDefaults.LIBRARY_DARKNESS,
): Float {
    val raw = when (tab) {
        RootTab.Home -> homeDarkness
        RootTab.Songs -> songsDarkness
        RootTab.Library -> libraryDarkness
        RootTab.Search -> 0.72f
    }
    return if (raw.isNaN() || raw.isInfinite()) 0.72f else raw.coerceIn(0f, 1f)
}

/**
 * Renders the global shell background (`BlurredBackgroundArt` / animated 5-blob gradient /
 * radial tint) with smooth `800ms` crossfades and animated per-tab darkness scrim.
 *
 * Uses [smoothBlur] off-thread so blurred art works identically on API < 31 and API >= 31
 * without GPU blur banding.
 */
@Composable
fun BlurredBackgroundArt(
    artworkModel: Any?,
    activeTab: RootTab,
    backgroundMode: AppBackgroundMode = AppBackgroundMode.Blur,
    blurStyle: AppBlurStyle = AppBlurStyle.Classic,
    enableDynamicTheming: Boolean = true,
    keepBackgroundGradient: Boolean = true,
    animateBackgroundGradient: Boolean = false,
    homeDarkness: Float = AppDefaults.HOME_DARKNESS,
    songsDarkness: Float = AppDefaults.SONGS_DARKNESS,
    libraryDarkness: Float = AppDefaults.LIBRARY_DARKNESS,
    secondaryColor: Color = MaterialTheme.colorScheme.secondary,
    blurRadius: Dp = AppDefaults.PLAYER_BLUR_INTENSITY.dp,
    zoom: Float = 1.0f,
    saturation: Float = 1.0f,
    artZoom: Float = 1.0f,
    artAlignment: Alignment = Alignment.Center,
    artCrop: Rect? = null,
    placeholder: Boolean = true,
    crossfade: Boolean = false,
    adjust: ArtAdjust? = null,
    motion: Boolean = true,
    immersiveBackground: Boolean = false,
    animatedArtwork: AnimatedArtwork? = null,
    modifier: Modifier = Modifier,
) {
    val surface = MaterialTheme.colorScheme.surface
    if (!enableDynamicTheming && !keepBackgroundGradient) {
        Box(modifier = modifier.fillMaxSize().background(surface))
        return
    }

    val primary = MaterialTheme.colorScheme.primary
    val targetDarkness = activeDarknessForTab(
        tab = activeTab,
        homeDarkness = homeDarkness,
        songsDarkness = songsDarkness,
        libraryDarkness = libraryDarkness,
    )
    val darkness by animateFloatAsState(
        targetValue = targetDarkness,
        animationSpec = tween(AppDurations.medium2),
        label = "bgDarkness",
    )

    val showBlurArt = enableDynamicTheming &&
        backgroundMode == AppBackgroundMode.Blur &&
        artworkModel != null

    val targetKey = Triple(
        when {
            showBlurArt -> "art"
            animateBackgroundGradient -> "animatedGradient"
            else -> "gradient"
        },
        if (showBlurArt) artworkModel else null,
        blurStyle,
    )

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(
            targetState = targetKey,
            animationSpec = tween(AppDurations.ExtraLong2), // 800ms
            label = "globalBgCrossfade",
        ) { (modeKey, model, style) ->
            when (modeKey) {
                "art" -> {
                    val effectiveSigma = if (style == AppBlurStyle.Classic) blurRadius else blurRadius * 0.8f
                    BlurredArtLayer(
                        artworkModel = model,
                        blurStyle = style,
                        sigma = effectiveSigma,
                        zoom = zoom,
                        saturation = saturation,
                        artZoom = artZoom,
                        artAlignment = artAlignment,
                        artCrop = artCrop,
                        placeholder = placeholder,
                        crossfade = crossfade,
                        adjust = adjust,
                        motion = motion,
                        immersiveBackground = immersiveBackground,
                        animatedArtwork = animatedArtwork,
                    )
                }

                "animatedGradient" -> {
                    DitheredPlayerGradientBackground(
                        primaryColor = primary,
                        secondaryColor = secondaryColor,
                        darkness = darkness,
                        animate = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                else -> {
                    val animatedPrimary by animateColorAsState(
                        targetValue = primary.copy(alpha = 0.18f),
                        animationSpec = tween(durationMillis = 600, easing = AppCurves.inOut),
                        label = "radialPrimary",
                    )
                    val animatedSurface by animateColorAsState(
                        targetValue = surface,
                        animationSpec = tween(durationMillis = 600, easing = AppCurves.inOut),
                        label = "radialSurface",
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(animatedPrimary, animatedSurface),
                                    center = Offset.Zero, // TopRight fallback resolved below in BoxWithConstraints
                                ),
                            ),
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                            val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            0.0f to animatedPrimary,
                                            1.0f to animatedSurface,
                                            center = Offset(w, 0f),
                                            radius = max(w, h) * 0.75f,
                                        ),
                                    ),
                            )
                        }
                    }
                }
            }
        }

        if (targetKey.first != "animatedGradient") {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = darkness)),
            )
        }
    }
}

@Composable
private fun BlurredArtLayer(
    artworkModel: Any?,
    blurStyle: AppBlurStyle,
    sigma: Dp,
    zoom: Float,
    saturation: Float,
    artZoom: Float,
    artAlignment: Alignment,
    artCrop: Rect?,
    placeholder: Boolean,
    crossfade: Boolean,
    adjust: ArtAdjust?,
    motion: Boolean,
    immersiveBackground: Boolean,
    animatedArtwork: AnimatedArtwork?,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val modelKey = artworkModel?.toString().orEmpty()

    val staticArt: @Composable () -> Unit = {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthPx = constraints.maxWidth.coerceAtLeast(1)
            val heightPx = constraints.maxHeight.coerceAtLeast(1)
            val sigmaPx = with(density) { sigma.toPx() }
            val useScreenScale = blurStyle == AppBlurStyle.Classic

            val cacheKey = rememberBlurCacheKey(
                modelKey = modelKey,
                widthPx = widthPx,
                heightPx = heightPx,
                sigmaPx = sigmaPx,
                saturation = saturation,
                artZoom = artZoom,
                artCrop = artCrop,
                adjust = adjust,
                useScreenScale = useScreenScale,
            )

            val bakedBitmap by produceState<ImageBitmap?>(
                initialValue = BlurredArtCache.get(cacheKey),
                key1 = cacheKey,
                key2 = artworkModel,
            ) {
                val cached = BlurredArtCache.get(cacheKey)
                if (cached != null) {
                    value = cached
                    return@produceState
                }
                val rendered = withContext(Dispatchers.Default) {
                    renderBlurredArtBitmap(
                        context = context,
                        model = artworkModel,
                        targetWidthPx = widthPx,
                        targetHeightPx = heightPx,
                        sigmaPx = sigmaPx,
                        artZoom = artZoom,
                        artCrop = artCrop,
                        adjust = adjust,
                        keepAspect = useScreenScale,
                    )?.also { BlurredArtCache.put(cacheKey, it) }
                }
                value = rendered
            }

            val satFilter = if (saturation != 1f) {
                ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) })
            } else {
                null
            }

            val drawBitmap: @Composable (ImageBitmap?) -> Unit = { bmp ->
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        colorFilter = satFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                            },
                    )
                } else if (artworkModel != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !useScreenScale) {
                    AsyncImage(
                        model = artworkModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = satFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                            }
                            .blur(sigma),
                    )
                } else if (placeholder) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(primary.copy(alpha = 0.30f), surface),
                                ),
                            ),
                    )
                }
            }

            if (crossfade) {
                PlayerBackgroundSwitcher(
                    targetKey = bakedBitmap ?: cacheKey,
                    durationMs = 900,
                ) {
                    drawBitmap(bakedBitmap)
                }
            } else {
                drawBitmap(bakedBitmap)
            }
        }
    }

    if (motion && immersiveBackground && animatedArtwork?.hasMotion == true) {
        Box(modifier = Modifier.fillMaxSize()) {
            staticArt()
            AnimatedArtworkWidget(
                artPath = modelKey.takeIf { it.isNotBlank() },
                animatedArtwork = animatedArtwork,
                preferTall = true,
                enabled = true,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(sigma)
                        } else {
                            Modifier
                        },
                    ),
            )
        }
    } else {
        staticArt()
    }
}

private fun rememberBlurCacheKey(
    modelKey: String,
    widthPx: Int,
    heightPx: Int,
    sigmaPx: Float,
    saturation: Float,
    artZoom: Float,
    artCrop: Rect?,
    adjust: ArtAdjust?,
    useScreenScale: Boolean,
): String {
    val longSide = max(widthPx, heightPx).coerceAtLeast(1)
    val k = if (useScreenScale) 1f else kBlurLongSidePx / longSide
    val w = max(1, (widthPx * k).roundToInt())
    val h = max(1, (heightPx * k).roundToInt())
    return "$modelKey|${w}x$h|${sigmaPx.roundToInt()}|$saturation|$artZoom|$artCrop|$adjust|$useScreenScale"
}

private fun renderBlurredArtBitmap(
    context: Context,
    model: Any?,
    targetWidthPx: Int,
    targetHeightPx: Int,
    sigmaPx: Float,
    artZoom: Float,
    artCrop: Rect?,
    adjust: ArtAdjust?,
    keepAspect: Boolean,
): ImageBitmap? {
    if (model == null) return null
    val src = decodeSampledBitmap(context, model, if (keepAspect) 64 else 80) ?: return null
    return try {
        val longSide = max(targetWidthPx, targetHeightPx).coerceAtLeast(1)
        val k = if (keepAspect) 1f else kBlurLongSidePx / longSide
        val outW = max(1, (targetWidthPx * k).roundToInt()).coerceAtMost(720)
        val outH = max(1, (targetHeightPx * k).roundToInt()).coerceAtMost(1280)
        val smallW = max(1, (outW / kSoftBlurScale.toFloat()).roundToInt())
        val smallH = max(1, (outH / kSoftBlurScale.toFloat()).roundToInt())

        val smallBmp = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(smallBmp)
        val paint = AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG)

        if (artZoom != 1f) {
            canvas.save()
            canvas.scale(artZoom, artZoom, smallW / 2f, smallH / 2f)
        }

        val srcRect = if (artCrop != null) {
            AndroidRect(
                (artCrop.left * src.width).roundToInt().coerceIn(0, src.width - 1),
                (artCrop.top * src.height).roundToInt().coerceIn(0, src.height - 1),
                (artCrop.right * src.width).roundToInt().coerceIn(1, src.width),
                (artCrop.bottom * src.height).roundToInt().coerceIn(1, src.height),
            )
        } else {
            // Cover-fit crop
            val srcAspect = src.width.toFloat() / src.height.coerceAtLeast(1)
            val dstAspect = smallW.toFloat() / smallH.coerceAtLeast(1)
            if (srcAspect > dstAspect) {
                val cropW = (src.height * dstAspect).roundToInt().coerceIn(1, src.width)
                val left = (src.width - cropW) / 2
                AndroidRect(left, 0, left + cropW, src.height)
            } else {
                val cropH = (src.width / dstAspect).roundToInt().coerceIn(1, src.height)
                val top = (src.height - cropH) / 2
                AndroidRect(0, top, src.width, top + cropH)
            }
        }
        val dstRect = AndroidRect(0, 0, smallW, smallH)
        canvas.drawBitmap(src, srcRect, dstRect, paint)
        if (artZoom != 1f) canvas.restore()

        val rgba = ByteArray(smallW * smallH * 4)
        smallBmp.copyPixelsToBuffer(ByteBuffer.wrap(rgba))
        smallBmp.recycle()

        if (adjust != null) {
            adjustPixels(rgba, adjust)
        }
        val effectiveSigma = (sigmaPx * k * (smallW.toFloat() / outW.coerceAtLeast(1))).coerceAtLeast(1f)
        val blurredRgba = smoothBlur(rgba, smallW, smallH, effectiveSigma, outW, outH)
        if (blurredRgba.isEmpty()) return null

        val outBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        outBmp.copyPixelsFromBuffer(ByteBuffer.wrap(blurredRgba))
        outBmp.asImageBitmap()
    } catch (_: Throwable) {
        null
    } finally {
        if (!src.isRecycled) src.recycle()
    }
}

private fun decodeSampledBitmap(context: Context, model: Any, maxSize: Int): Bitmap? = runCatching {
    val bytes: ByteArray? = when (model) {
        is File -> if (model.exists()) model.readBytes() else null
        is String -> {
            if (model.startsWith("http://") || model.startsWith("https://")) {
                URL(model).openStream().use { it.readBytes() }
            } else {
                val f = File(model)
                if (f.exists()) f.readBytes() else null
            }
        }
        is android.net.Uri -> context.contentResolver.openInputStream(model)?.use { it.readBytes() }
        is Bitmap -> return model.copy(Bitmap.Config.ARGB_8888, false)
        else -> null
    }
    if (bytes == null || bytes.isEmpty()) return null

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > maxSize * 2 && bounds.outHeight / sample > maxSize * 2) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}.getOrNull()
