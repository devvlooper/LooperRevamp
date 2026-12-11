package com.looper.music.core.theme

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AnimatedImageDrawable
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.math.min

/**
 * Every bundled (non-icon) asset path in one place: images, about graphics,
 * Lottie/GIF animations, and selectable user avatars.
 */
typealias Assets = AppAssets

@JvmInline
value class AssetGenImage(val path: String)

@JvmInline
value class SvgGenImage(val path: String)

@JvmInline
value class LottieGenImage(val path: String)

object AppAssets {
    // Images
    const val logo = "images/logo.svg"
    const val looperUpdateLogo = "images/looper_update_logo.svg"
    const val sessionIcon = "images/session_icon.png"

    // About images
    const val aboutMark = "images/about/about_mark.svg"
    const val aboutDownload = "images/about/about_download.svg"
    const val aboutInfo = "images/about/about_info.svg"
    const val aboutStar = "images/about/about_star.svg"
    const val aboutPattern = "images/about/about_pattern.png"
    const val aboutCurve = "images/about/about_curve.svg"
    const val aboutDiscord = "images/about/social_discord.svg"
    const val aboutGithub = "images/about/social_github.svg"
    const val aboutTelegram = "images/about/social_telegram.svg"
    const val maintainerAvatar = "images/about/maintainer_avatar.png"
    const val designerAvatar = "images/about/designer_avatar.png"
    const val freeRiderAvatar = "images/about/free_rider_avatar.png"

    // Animations
    const val loadingAnimation = "animations/loading.json"
    const val playingGif = "animations/playing.gif"

    // Avatars
    const val avatarDir = "avatars/"
    const val defaultAvatar = "looper_mark.svg"
    const val wordmarkLogoAsset = "logo_full.svg"
    const val onlineLogoAsset = "logo_full_music.svg"

    val bundledAvatars: List<String> = listOf(
        "looper_mark.svg",
        "buds.svg",
        "car.svg",
        "cat.svg",
        "logo.png",
        "logo_full.svg",
        "looper_player_logo.svg",
        "looper_player_logo_NB.svg",
        "rabit.svg",
    )

    // Social icons
    const val github = AppIcons.socialGithub
    const val telegram = AppIcons.socialTelegram

    private const val AVATAR_ACCENT_HEX = "C0E200"
    private val whiteFillRegex = Regex(
        """fill=(["'])\s*(?:white|#fff|#ffffff)\s*\1""",
        RegexOption.IGNORE_CASE,
    )
    private val accentHexRegex = Regex("#$AVATAR_ACCENT_HEX", RegexOption.IGNORE_CASE)
    private val viewBoxRegex = Regex(
        """viewBox=["']\s*[-\d.eE]+[\s,]+[-\d.eE]+[\s,]+([\d.eE]+)[\s,]+([\d.eE]+)""",
    )
    private val widthAttrRegex = Regex("""\swidth=["']([\d.]+)""")
    private val heightAttrRegex = Regex("""\sheight=["']([\d.]+)""")
    private val rasterExtensions = listOf(".png", ".jpg", ".jpeg", ".webp")

    fun isRasterAvatar(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return rasterExtensions.any { lower.endsWith(it) }
    }

    /**
     * Discovers every avatar asset bundled under `assets/avatars/`, excluding
     * [onlineLogoAsset] (which swaps in for [wordmarkLogoAsset] automatically when
     * online music is enabled). Default avatar sorts first.
     */
    fun availableAvatars(context: Context): List<String> {
        val listed = runCatching {
            context.assets.list("avatars")?.toList().orEmpty()
        }.getOrDefault(bundledAvatars)
        return listed
            .filter { name ->
                (name.lowercase().endsWith(".svg") || isRasterAvatar(name)) &&
                    name != onlineLogoAsset
            }
            .sortedWith { a, b ->
                when {
                    a == defaultAvatar -> -1
                    b == defaultAvatar -> 1
                    else -> a.compareTo(b)
                }
            }
    }

    fun resolveWordmarkAsset(fileName: String, onlineActive: Boolean): String =
        if (fileName == wordmarkLogoAsset && onlineActive) onlineLogoAsset else fileName

    /**
     * Replaces the default `#C0E200` accent or `fill="white"`/`#fff`/`#ffffff`
     * fills in an avatar SVG with the live theme [accent].
     */
    fun recolorAvatarSvg(svg: String, accent: Color): String {
        val argb = accent.toArgb()
        val hex = String.format("#%06X", argb and 0xFFFFFF)
        return svg
            .replace(accentHexRegex, hex)
            .replace(whiteFillRegex) { match ->
                val quote = match.groupValues[1]
                "fill=$quote$hex$quote"
            }
    }

    fun svgAspectRatio(svg: String): Float {
        val svgStart = svg.indexOf("<svg")
        if (svgStart < 0) return 1f
        val end = svg.indexOf('>', svgStart)
        val root = if (end < 0) svg else svg.substring(svgStart, end)
        val vb = viewBoxRegex.find(root)
        var w = vb?.groupValues?.getOrNull(1)?.toFloatOrNull()
        var h = vb?.groupValues?.getOrNull(2)?.toFloatOrNull()
        if (w == null || h == null) {
            w = widthAttrRegex.find(root)?.groupValues?.getOrNull(1)?.toFloatOrNull()
            h = heightAttrRegex.find(root)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        }
        if (w == null || h == null || w <= 0f || h <= 0f) return 1f
        return w / h
    }
}

/**
 * Renders one bundled avatar from `assets/avatars/`, optionally recoloring SVG
 * `#C0E200` / `#FFFFFF` / `white` fills to [accent] when dynamic avatar coloring is enabled.
 */
@Composable
fun LooperAvatarIcon(
    assetFileName: String,
    modifier: Modifier = Modifier,
    accent: Color? = null,
    size: Dp = 40.dp,
    maxWidth: Dp? = null,
    onlineActive: Boolean = false,
) {
    val context = LocalContext.current
    val resolvedName = AppAssets.resolveWordmarkAsset(assetFileName, onlineActive)
    val assetPath = "${AppAssets.avatarDir}$resolvedName"

    if (AppAssets.isRasterAvatar(resolvedName)) {
        AsyncImage(
            model = AppIcons.assetUri(assetPath),
            contentDescription = null,
            imageLoader = LooperImageLoader.get(context),
            contentScale = ContentScale.Fit,
            modifier = modifier
                .widthIn(max = maxWidth ?: size)
                .size(height = size, width = maxWidth ?: size),
        )
        return
    }

    val rawSvg by produceState<String?>(initialValue = null, resolvedName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(assetPath).bufferedReader().use { it.readText() }
            }.getOrNull()
        }
    }

    val svg = rawSvg
    if (svg == null) {
        Box(modifier = modifier.size(size))
        return
    }

    val aspect = remember(svg) { AppAssets.svgAspectRatio(svg) }
    val boxWidth = if (aspect <= 1f) size else min(size.value * aspect, (maxWidth ?: size).value).dp
    val boxHeight = if (aspect <= 1f) size else (boxWidth.value / aspect).dp
    val finalSvg = remember(svg, accent) {
        if (accent == null) svg else AppAssets.recolorAvatarSvg(svg, accent)
    }

    val request = remember(finalSvg, resolvedName, accent) {
        ImageRequest.Builder(context)
            .data(ByteBuffer.wrap(finalSvg.toByteArray(Charsets.UTF_8)))
            .memoryCacheKey("avatar_${resolvedName}_${accent?.toArgb() ?: 0}")
            .build()
    }

    AsyncImage(
        model = request,
        contentDescription = null,
        imageLoader = LooperImageLoader.get(context),
        contentScale = ContentScale.Fit,
        modifier = modifier.size(width = boxWidth, height = boxHeight),
    )
}

/**
 * Renders the bundled Lottie loading animation (`assets/animations/loading.json`).
 */
@Composable
fun LooperLottieLoading(
    modifier: Modifier = Modifier,
    iterations: Int = LottieConstants.IterateForever,
    isPlaying: Boolean = true,
) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.Asset(AppAssets.loadingAnimation),
    )
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = iterations,
        isPlaying = isPlaying,
    )
    LottieAnimation(
        composition = composition,
        progress = { progress },
        modifier = modifier,
    )
}

/**
 * Renders the bundled `assets/animations/playing.gif` using Android's native
 * [ImageDecoder] + [AnimatedImageDrawable] (API 29+), falling back to four static
 * dots when paused or when Reduced Motion is active.
 */
@Composable
fun LooperPlayingGif(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = Color.White,
    isPlaying: Boolean = true,
) {
    val context = LocalContext.current
    val reducedMotion = AppMotion.isReducedMotion()

    if (!isPlaying || reducedMotion) {
        val dotSize = size * (2.2f / 24f)
        val dotGap = size * (0.8f / 24f)
        Row(
            modifier = modifier
                .size(size)
                .padding(top = size * (5.2f / 24f)),
            horizontalArrangement = Arrangement.spacedBy(dotGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(4) {
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(tint),
                )
            }
        }
        return
    }

    val drawable = remember(context) {
        runCatching {
            val source = ImageDecoder.createSource(context.assets, AppAssets.playingGif)
            ImageDecoder.decodeDrawable(source)
        }.getOrNull()
    }

    if (drawable == null) {
        Box(modifier = modifier.size(size))
        return
    }

    DisposableEffect(drawable) {
        val anim = drawable as? AnimatedImageDrawable
        anim?.start()
        onDispose { anim?.stop() }
    }

    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(drawable)
                colorFilter = PorterDuffColorFilter(tint.toArgb(), PorterDuff.Mode.SRC_IN)
            }
        },
        update = { view ->
            view.colorFilter = PorterDuffColorFilter(tint.toArgb(), PorterDuff.Mode.SRC_IN)
            val anim = view.drawable as? AnimatedImageDrawable
            if (isPlaying) anim?.start() else anim?.stop()
        },
        modifier = modifier.size(size),
    )
}
