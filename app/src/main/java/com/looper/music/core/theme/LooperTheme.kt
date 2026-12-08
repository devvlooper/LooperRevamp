package com.looper.music.core.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.looper.music.core.defaults.AppDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

data class ArtworkThemePalette(
    val primary: Color,
    val secondary: Color,
    val dominant: Color = primary,
    val accents: List<Color> = listOf(primary, secondary),
)

/**
 * Extracts perceptual accent palettes from local artwork paths or remote `https://` URLs,
 * downscaling to 112x112, caching up to 48 palettes, and applying HCT-equivalent tone & vibrancy.
 */
object ArtworkColorExtractor {
    private const val MAX_SAMPLE_DIM = 112
    private const val CACHE_SIZE = 48
    private const val VIBRANCY_CACHE_SIZE = 512

    private val paletteCache = LruCache<String, ArtworkThemePalette>(CACHE_SIZE)
    private val vibrancyCache = LruCache<Long, Int>(VIBRANCY_CACHE_SIZE)

    @Volatile
    private var appContext: Context? = null

    fun bindContext(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    fun clearCache() {
        paletteCache.evictAll()
        vibrancyCache.evictAll()
    }

    /**
     * Observes [artPathFlow] with a [debounceMs] (default 450ms) track-change debounce so
     * theme updates land in one clean pass after rapid skipping or expand motion settles.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDebouncedPalette(
        artPathFlow: Flow<String?>,
        debounceMs: Long = 450L,
        context: Context? = null,
    ): Flow<ArtworkThemePalette?> =
        artPathFlow
            .distinctUntilChanged()
            .transformLatest { artPath ->
                if (artPath.isNullOrBlank()) {
                    emit(null)
                } else {
                    if (debounceMs > 0L) delay(debounceMs)
                    emit(extract(artPath, context ?: appContext))
                }
            }

    suspend fun extract(
        artPath: String?,
        context: Context? = appContext,
    ): ArtworkThemePalette? = withContext(Dispatchers.IO) {
        if (artPath.isNullOrBlank()) return@withContext null
        paletteCache.get(artPath)?.let { return@withContext it }

        val ctx = context?.applicationContext ?: appContext
        val loaded = loadDownscaledBitmap(artPath, ctx) ?: return@withContext null
        val bitmap = loaded.bitmap
        val shouldRecycle = loaded.owned

        val palette = try {
            val generated = Palette.from(bitmap)
                .maximumColorCount(64)
                .clearFilters()
                .generate()
            buildPalette(generated)
        } finally {
            if (shouldRecycle && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }

        paletteCache.put(artPath, palette)
        palette
    }

    private data class LoadedBitmap(val bitmap: Bitmap, val owned: Boolean)

    private suspend fun loadDownscaledBitmap(artPath: String, context: Context?): LoadedBitmap? {
        val isNetwork = artPath.startsWith("https://", ignoreCase = true) ||
            artPath.startsWith("http://", ignoreCase = true)
        val isUri = artPath.contains("://")

        // Prefer Coil's shared ImageLoader when Context is available: handles https://, content://,
        // file://, disk cache hits, and local paths uniformly.
        if (context != null) {
            val request = ImageRequest.Builder(context)
                .data(if (!isUri) File(artPath) else artPath)
                .size(MAX_SAMPLE_DIM, MAX_SAMPLE_DIM)
                .allowHardware(false)
                .build()
            val result = runCatching { LooperImageLoader.get(context).execute(request) }.getOrNull()
            if (result is SuccessResult) {
                val raw = runCatching { result.image.toBitmap() }.getOrNull()
                if (raw != null) {
                    val ensured = ensureSoftwareAndScaled(raw, ownedInput = false)
                    if (ensured != null) return ensured
                }
            }
        }

        if (isNetwork) {
            return decodeRemoteFallback(artPath)
        }

        val filePath = if (artPath.startsWith("file://")) {
            artPath.removePrefix("file://")
        } else {
            artPath
        }
        return decodeLocalFile(filePath)
    }

    private fun decodeLocalFile(filePath: String): LoadedBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(filePath, bounds) }.getOrNull()
        val sampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = runCatching { BitmapFactory.decodeFile(filePath, options) }.getOrNull()
            ?: return null
        return ensureSoftwareAndScaled(decoded, ownedInput = true)
    }

    private fun decodeRemoteFallback(urlString: String): LoadedBitmap? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
            }
            if (connection.responseCode !in 200..299) return null
            val bytes = connection.inputStream.use { it.readBytes() }
            if (bytes.isEmpty()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                ?: return null
            ensureSoftwareAndScaled(decoded, ownedInput = true)
        } catch (_: Throwable) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun computeSampleSize(width: Int, height: Int): Int {
        if (width <= 0 || height <= 0) return 4
        var sample = 1
        while (width / (sample * 2) >= MAX_SAMPLE_DIM && height / (sample * 2) >= MAX_SAMPLE_DIM) {
            sample *= 2
        }
        return sample
    }

    private fun ensureSoftwareAndScaled(bitmap: Bitmap, ownedInput: Boolean): LoadedBitmap? {
        var current = bitmap
        var owned = ownedInput
        if (current.config == Bitmap.Config.HARDWARE) {
            val copy = current.copy(Bitmap.Config.ARGB_8888, false) ?: return null
            if (owned) current.recycle()
            current = copy
            owned = true
        }
        if (current.width > MAX_SAMPLE_DIM || current.height > MAX_SAMPLE_DIM) {
            val ratio = min(
                MAX_SAMPLE_DIM.toFloat() / current.width.coerceAtLeast(1),
                MAX_SAMPLE_DIM.toFloat() / current.height.coerceAtLeast(1),
            )
            val targetW = (current.width * ratio).roundToInt().coerceAtLeast(1)
            val targetH = (current.height * ratio).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(current, targetW, targetH, true)
            if (scaled !== current) {
                if (owned) current.recycle()
                current = scaled
                owned = true
            }
        }
        return LoadedBitmap(current, owned)
    }

    private fun buildPalette(palette: Palette): ArtworkThemePalette {
        val swatches = palette.swatches
        if (swatches.isEmpty()) {
            val fallback = readableOnDark(AppColors.Lime)
            return ArtworkThemePalette(primary = fallback, secondary = fallback)
        }

        val totalPopulation = swatches.sumOf { it.population }.coerceAtLeast(1)
        val dominantRgb = swatches.maxByOrNull { it.population }?.rgb ?: AppColors.Lime.toArgb()

        val hueShare = FloatArray(360)
        val lab = DoubleArray(3)
        data class RankedSwatch(
            val rgb: Int,
            val tone: Float,
            val chroma: Float,
            val hue: Float,
            val score: Float,
        )

        val candidates = ArrayList<RankedSwatch>(swatches.size)
        for (swatch in swatches) {
            ColorUtils.colorToLAB(swatch.rgb, lab)
            val tone = lab[0].toFloat()
            val chroma = hypot(lab[1], lab[2]).toFloat()
            val hue = sanitizeDegrees((Math.toDegrees(atan2(lab[2], lab[1]))).toFloat())
            val share = swatch.population.toFloat() / totalPopulation
            if (chroma >= 10f && tone >= 8f) {
                val baseHue = floor(hue).toInt()
                for (d in -14 until 16) {
                    hueShare[sanitizeDegreesInt(baseHue + d)] += share
                }
            }
            candidates.add(RankedSwatch(swatch.rgb, tone, chroma, hue, 0f))
        }

        val ranked = candidates.mapNotNull { item ->
            val share = hueShare[sanitizeDegreesInt(item.hue.roundToInt())]
            if (item.chroma < 8f || share <= 0.01f) return@mapNotNull null
            if (item.tone < 12f || item.tone > 94f) return@mapNotNull null
            val chromaWeight = if (item.chroma < 48f) 0.1f else 0.3f
            val score = share * 100f * 0.7f + (item.chroma - 48f) * chromaWeight
            item.copy(score = score)
        }.sortedByDescending { it.score }

        if (ranked.isEmpty()) {
            val primaryInt = palette.getVibrantColor(
                palette.getLightVibrantColor(dominantRgb),
            )
            val secondaryInt = palette.getMutedColor(
                palette.getDarkVibrantColor(primaryInt),
            )
            val p = readableOnDark(Color(primaryInt))
            val s = readableOnDark(Color(secondaryInt))
            return ArtworkThemePalette(
                primary = p,
                secondary = s,
                dominant = Color(dominantRgb),
                accents = listOf(p, s),
            )
        }

        val chosen = mutableListOf(ranked.first())
        fun fill(distinct: (RankedSwatch, RankedSwatch) -> Boolean) {
            for (candidate in ranked) {
                if (chosen.size >= 4) return
                if (chosen.all { distinct(it, candidate) }) {
                    chosen.add(candidate)
                }
            }
        }

        fill { a, b -> hueDiff(a.hue, b.hue) >= 40f }
        if (chosen.size < 2) fill { a, b -> hueDiff(a.hue, b.hue) >= 25f }
        fill { a, b ->
            hueDiff(a.hue, b.hue) >= 25f ||
                (hueDiff(a.hue, b.hue) >= 8f && abs(a.tone - b.tone) >= 22f)
        }
        if (chosen.size < 2) fill { a, b -> hueDiff(a.hue, b.hue) >= 15f }

        val primaryRaw = chosen.first()
        val secondaryRaw = if (chosen.size > 1) {
            chosen[1]
        } else {
            ranked.firstOrNull { abs(it.tone - primaryRaw.tone) >= 15f }
                ?: primaryRaw
        }

        val primaryColor = readableOnDark(Color(primaryRaw.rgb))
        val secondaryColor = readableOnDark(Color(secondaryRaw.rgb))
        val accentColors = chosen.map { readableOnDark(Color(it.rgb)) }

        return ArtworkThemePalette(
            primary = primaryColor,
            secondary = secondaryColor,
            dominant = Color(dominantRgb),
            accents = if (accentColors.size >= 2) accentColors else listOf(primaryColor, secondaryColor),
        )
    }

    /**
     * Lifts [color] just enough to stay legible as an accent on a dark/OLED background,
     * preserving hue and perceptual chroma (CIE Lab L* tone, not HSL lightness, so colors
     * don't wash out toward pastel). Colors with tone >= [minTone] are returned unchanged.
     */
    fun readableOnDark(color: Color, minTone: Float = 58f): Color {
        val argb = color.toArgb()
        val lab = DoubleArray(3)
        ColorUtils.colorToLAB(argb, lab)
        if (lab[0] >= minTone) return color

        val chroma = hypot(lab[1], lab[2])
        if (chroma < 1.0) {
            val lifted = ColorUtils.LABToColor(minTone.toDouble(), 0.0, 0.0)
            return Color(lifted).copy(alpha = color.alpha)
        }
        val hueRad = atan2(lab[2], lab[1])
        val maxChroma = maxInGamutChroma(minTone.toDouble(), hueRad)
        val targetChroma = min(chroma, maxChroma)
        val lifted = ColorUtils.LABToColor(
            minTone.toDouble(),
            targetChroma * cos(hueRad),
            targetChroma * sin(hueRad),
        )
        return Color(lifted).copy(alpha = color.alpha)
    }

    /**
     * Increases [color] vibrancy by [vibrancy] in `[0, 1]`, pushing chroma toward the maximum
     * displayable sRGB chroma at constant perceptual tone & hue. Memoized by `(rgb, t)`.
     */
    fun applyVibrancy(color: Color, vibrancy: Float): Color {
        if (vibrancy.isNaN() || vibrancy <= 0f) return color
        val t = vibrancy.coerceIn(0f, 1f)
        val quantizedT = (t * 1000f).roundToInt()
        val rgb24 = color.toArgb() and 0x00FFFFFF
        val cacheKey = (rgb24.toLong() shl 16) or quantizedT.toLong()

        vibrancyCache.get(cacheKey)?.let { cachedRgb ->
            return Color(cachedRgb).copy(alpha = color.alpha)
        }

        val lab = DoubleArray(3)
        ColorUtils.colorToLAB(color.toArgb(), lab)
        val tone = lab[0]
        val chroma = hypot(lab[1], lab[2])
        if (chroma < 4.0) {
            vibrancyCache.put(cacheKey, color.toArgb())
            return color
        }

        val hueRad = atan2(lab[2], lab[1])
        val maxChroma = maxInGamutChroma(tone, hueRad)
        if (maxChroma <= chroma) {
            vibrancyCache.put(cacheKey, color.toArgb())
            return color
        }

        val boostedChroma = chroma + (maxChroma - chroma) * t
        val resultInt = ColorUtils.LABToColor(
            tone,
            boostedChroma * cos(hueRad),
            boostedChroma * sin(hueRad),
        )
        vibrancyCache.put(cacheKey, resultInt)
        return Color(resultInt).copy(alpha = color.alpha)
    }

    /**
     * Binary-searches the maximum sRGB-gamut chroma for a given CIE Lab [tone] (L*) and [hueRad].
     */
    private fun maxInGamutChroma(tone: Double, hueRad: Double): Double {
        var low = 0.0
        var high = 150.0
        val cosH = cos(hueRad)
        val sinH = sin(hueRad)
        repeat(14) {
            val mid = (low + high) * 0.5
            if (isLabInSrgbGamut(tone, mid * cosH, mid * sinH)) {
                low = mid
            } else {
                high = mid
            }
        }
        return low
    }

    private fun isLabInSrgbGamut(l: Double, a: Double, b: Double): Boolean {
        val fy = (l + 16.0) / 116.0
        val fx = a / 500.0 + fy
        val fz = fy - b / 200.0

        val xr = if (fx.pow(3.0) > 0.008856) fx.pow(3.0) else (116.0 * fx - 16.0) / 903.3
        val yr = if (l > 7.9996248) ((l + 16.0) / 116.0).pow(3.0) else l / 903.3
        val zr = if (fz.pow(3.0) > 0.008856) fz.pow(3.0) else (116.0 * fz - 16.0) / 903.3

        // D65 reference white
        val x = xr * 0.95047
        val y = yr * 1.00000
        val z = zr * 1.08883

        val rLin = 3.2404542 * x - 1.5371385 * y - 0.4985314 * z
        val gLin = -0.9692660 * x + 1.8760108 * y + 0.0415560 * z
        val bLin = 0.0556434 * x - 0.2040259 * y + 1.0572252 * z

        val eps = 0.002
        return rLin in -eps..(1.0 + eps) &&
            gLin in -eps..(1.0 + eps) &&
            bLin in -eps..(1.0 + eps)
    }

    private fun sanitizeDegrees(deg: Float): Float {
        val rem = deg % 360f
        return if (rem < 0f) rem + 360f else rem
    }

    private fun sanitizeDegreesInt(deg: Int): Int {
        val rem = deg % 360
        return if (rem < 0) rem + 360 else rem
    }

    private fun hueDiff(a: Float, b: Float): Float =
        180f - abs(abs(a - b) - 180f)
}

/**
 * Resolved blur policy booleans computed via [SheetBlurHelper] for sheets, music bar,
 * navbar, and page headers.
 */
@Immutable
data class LooperBlurPolicy(
    val sheetShouldBlur: Boolean = false,
    val musicBarShouldBlur: Boolean = true,
    val navbarShouldBlur: Boolean = true,
    val pageHeaderBlur: Boolean = false,
) {
    companion object {
        fun fromSettings(
            enableDynamicTheming: Boolean,
            disableBlur: Boolean,
            alwaysBlurSheets: Boolean,
            blurMusicBar: Boolean,
            blurNavbar: Boolean,
            pageHeaderBlurPref: Boolean? = null,
        ): LooperBlurPolicy = LooperBlurPolicy(
            sheetShouldBlur = SheetBlurHelper.sheetShouldBlur(
                enableDynamicTheming = enableDynamicTheming,
                disableBlur = disableBlur,
                alwaysBlurSheets = alwaysBlurSheets,
            ),
            musicBarShouldBlur = SheetBlurHelper.musicBarShouldBlur(
                enableDynamicTheming = enableDynamicTheming,
                disableBlur = disableBlur,
                blurMusicBar = blurMusicBar,
            ),
            navbarShouldBlur = SheetBlurHelper.navbarShouldBlur(
                enableDynamicTheming = enableDynamicTheming,
                disableBlur = disableBlur,
                blurNavbar = blurNavbar,
            ),
            pageHeaderBlur = SheetBlurHelper.pageHeaderBlur(
                pageHeaderBlurPref = pageHeaderBlurPref,
                enableDynamicTheming = enableDynamicTheming,
                disableBlur = disableBlur,
                alwaysBlurSheets = alwaysBlurSheets,
            ),
        )
    }
}

val LocalLooperBlurPolicy = staticCompositionLocalOf { LooperBlurPolicy() }

fun buildLooperColorScheme(
    accentColor: Color,
    tertiaryColor: Color = accentColor,
    oledBlack: Boolean = true,
): ColorScheme {
    val surface = if (oledBlack) Color.Black else AppColors.Warm11
    val container = if (oledBlack) AppColors.Grey0A else AppColors.Grey1E
    val onAccent = if (accentColor.luminance() > 0.55f) Color.Black else Color.White

    return darkColorScheme(
        primary = accentColor,
        onPrimary = onAccent,
        secondary = tertiaryColor,
        tertiary = tertiaryColor,
        background = surface,
        onBackground = Color.White,
        surface = surface,
        onSurface = Color.White,
        surfaceContainer = container,
        surfaceContainerHigh = AppColors.Grey18,
        surfaceContainerHighest = AppColors.Grey23,
        onSurfaceVariant = Color(0xFFB3B3B3),
        outline = AppColors.Grey2A,
    )
}

@Composable
fun LooperTheme(
    accentColor: Color = AppColors.Lime,
    tertiaryColor: Color = AppColors.Sand,
    oledBlack: Boolean = true,
    fontFamilyName: String = AppFonts.DEFAULT_FONT_FAMILY,
    fontWeightDelta: Int = AppDefaults.CUSTOM_FONT_WEIGHT_DELTA,
    letterSpacingPercent: Float = AppDefaults.LETTER_SPACING_PERCENT,
    blurPolicy: LooperBlurPolicy = LooperBlurPolicy(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    ArtworkColorExtractor.bindContext(context)
    AppFonts.activeFontFamilyName = fontFamilyName
    AppFonts.appFontWeightDelta = fontWeightDelta
    AppFonts.appLetterSpacingPercent = letterSpacingPercent

    val fontFamily = remember(fontFamilyName) {
        AppFonts.loadFontFamily(context.assets, fontFamilyName)
    }
    val typography = remember(fontFamily, fontWeightDelta, letterSpacingPercent) {
        AppFonts.typographyFor(
            family = fontFamily,
            customFontWeightDelta = fontWeightDelta,
            letterSpacingPercent = letterSpacingPercent,
        )
    }
    val colorScheme = remember(accentColor, tertiaryColor, oledBlack) {
        buildLooperColorScheme(
            accentColor = accentColor,
            tertiaryColor = tertiaryColor,
            oledBlack = oledBlack,
        )
    }

    CompositionLocalProvider(LocalLooperBlurPolicy provides blurPolicy) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
