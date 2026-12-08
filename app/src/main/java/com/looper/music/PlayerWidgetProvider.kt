package com.looper.music

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.util.LruCache
import android.view.View
import android.widget.RemoteViews
import coil3.SingletonImageLoader
import com.looper.music.playback.PlaybackActionDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.TimeUnit

open class PlayerWidgetProvider : AppWidgetProvider() {

    internal data class ArtBox(
        val widthDp: Int,
        val heightDp: Int,
        val roundRightOnly: Boolean = false,
        val bottomScrim: Boolean = false,
        val fadeLeft: Boolean = false,
    )

    private class WidgetSpec(
        val layoutId: Int,
        val legacy: Boolean = false,
        val hasBackgroundTint: Boolean = false,
        val hasTitleArtist: Boolean = true,
        val hasPrev: Boolean = true,
        val hasProgress: Boolean = false,
        val hasLyrics: Boolean = false,
        val designWidthDp: Int = 0,
        val designHeightDp: Int = 0,
        val art: ((widthDp: Int, heightDp: Int) -> ArtBox)? = null,
    )

    companion object {
        const val PREFS_NAME = "HomeWidgetPreferences"
        const val ACTION_PLAY_PAUSE = "com.looper.music.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.looper.music.ACTION_NEXT"
        const val ACTION_PREV = "com.looper.music.ACTION_PREV"
        const val ACTION_SHUFFLE = "com.looper.music.ACTION_SHUFFLE"
        const val ACTION_REPEAT = "com.looper.music.ACTION_REPEAT"

        private const val TAG = "PlayerWidget"
        private const val CARD_RADIUS_DP = 10f
        private const val MAX_ART_SIDE_PX = 720
        private const val WIDGET_ART_DIR = "widget_art"
        private const val MAX_WIDGET_ART_FILES = 32

        private val artCache = LruCache<String, Bitmap>(12)
        private val inFlightArtKeys: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val artHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
        }

        val ALL_PROVIDERS: List<Class<out PlayerWidgetProvider>> = listOf(
            PlayerWidgetProvider::class.java,
            PlayerWidgetProviderSquareArtwork::class.java,
            PlayerWidgetProviderSquareProgress::class.java,
            PlayerWidgetProviderLargeLyrics::class.java,
            PlayerWidgetProviderBar::class.java,
            PlayerWidgetProviderMedium::class.java,
            PlayerWidgetProviderLargeArtwork::class.java,
            PlayerWidgetProviderLargeArtworkInfo::class.java,
            PlayerWidgetProviderTallArtwork::class.java,
            PlayerWidgetProviderTallArtworkInfo::class.java,
            PlayerWidgetProviderDial::class.java,
            PlayerWidgetProviderArtworkSide::class.java,
        )

        fun pushStateAndUpdateAll(
            context: Context,
            title: String?,
            artist: String?,
            isPlaying: Boolean,
            positionMs: Long,
            durationMs: Long,
            artPath: String?,
            accentColor: Int,
            lyricLine: String = "",
            nextLyricLine: String = "",
            isShuffle: Boolean = false,
            repeatMode: Int = 0,
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString("title", title ?: context.getString(R.string.noSongPlaying))
                .putString("artist", artist ?: "")
                .putBoolean("isPlaying", isPlaying)
                .putLong("position", positionMs)
                .putLong("duration", durationMs)
                .putString("artPath", artPath ?: "")
                .putInt("accentColor", accentColor)
                .putString("lyrics", lyricLine)
                .putString("nextLyrics", nextLyricLine)
                .putBoolean("isShuffle", isShuffle)
                .putInt("repeatMode", repeatMode)
                .apply()

            refreshAllWidgets(context)
        }

        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            for (providerClass in ALL_PROVIDERS) {
                val ids = manager.getAppWidgetIds(ComponentName(context, providerClass))
                for (id in ids) {
                    updateWidget(context, manager, id, providerClass)
                }
            }
        }

        private fun specFor(providerClass: Class<out PlayerWidgetProvider>): WidgetSpec =
            when (providerClass) {
                PlayerWidgetProviderSquareArtwork::class.java ->
                    WidgetSpec(R.layout.player_widget_square_artwork, legacy = true)
                PlayerWidgetProviderSquareProgress::class.java ->
                    WidgetSpec(
                        R.layout.player_widget_square_progress,
                        legacy = true,
                        hasBackgroundTint = true,
                        hasProgress = true,
                    )
                PlayerWidgetProviderLargeLyrics::class.java ->
                    WidgetSpec(
                        R.layout.player_widget_large_lyrics,
                        legacy = true,
                        hasBackgroundTint = true,
                        hasPrev = false,
                        hasLyrics = true,
                    )
                PlayerWidgetProviderBar::class.java ->
                    WidgetSpec(
                        R.layout.player_widget_bar,
                        hasPrev = false,
                        art = { _, _ -> ArtBox(50, 50) },
                    )
                PlayerWidgetProviderMedium::class.java ->
                    WidgetSpec(R.layout.player_widget_medium, art = { _, _ -> ArtBox(99, 99) })
                PlayerWidgetProviderLargeArtwork::class.java ->
                    WidgetSpec(
                        R.layout.player_widget_large_artwork,
                        hasTitleArtist = false,
                        designWidthDp = 347,
                        designHeightDp = 250,
                        art = { w, h -> ArtBox(w - 24, h - 98) },
                    )
                PlayerWidgetProviderLargeArtworkInfo::class.java ->
                    WidgetSpec(
                        R.layout.player_widget_large_artwork_info,
                        designWidthDp = 347,
                        designHeightDp = 250,
                        art = { w, h -> ArtBox(w - 24, h - 98) },
                    )
                PlayerWidgetProviderTallArtwork::class.java ->
                    WidgetSpec(
                        R.layout.player_widget_tall_artwork,
                        hasTitleArtist = false,
                        designWidthDp = 169,
                        designHeightDp = 224,
                        art = { w, h -> ArtBox(w - 21, h - 84) },
                    )
                PlayerWidgetProviderTallArtworkInfo::class.java ->
                    WidgetSpec(
                        R.layout.player_widget_tall_artwork_info,
                        designWidthDp = 169,
                        designHeightDp = 224,
                        art = { w, h -> ArtBox(w - 21, h - 137) },
                    )
                PlayerWidgetProviderDial::class.java ->
                    WidgetSpec(
                        R.layout.player_widget_dial,
                        hasProgress = true,
                        art = { _, _ -> ArtBox(156, 152, bottomScrim = true) },
                    )
                PlayerWidgetProviderArtworkSide::class.java ->
                    WidgetSpec(
                        R.layout.player_widget_artwork_side,
                        hasProgress = true,
                        designWidthDp = 347,
                        designHeightDp = 193,
                        art = { _, h -> ArtBox(187, h, roundRightOnly = true, fadeLeft = true) },
                    )
                else -> WidgetSpec(
                    R.layout.player_widget,
                    legacy = true,
                    hasBackgroundTint = true,
                )
            }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            providerClass: Class<out PlayerWidgetProvider> = PlayerWidgetProvider::class.java,
            options: Bundle? = null,
        ) {
            try {
                val spec = specFor(providerClass)
                val layoutId = spec.layoutId
                val views = RemoteViews(context.packageName, layoutId)
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

                val title = prefs.getString("title", null) ?: context.getString(R.string.noSongPlaying)
                val artist = prefs.getString("artist", "") ?: ""
                val isPlaying = prefs.getBoolean("isPlaying", false)
                val lyrics = prefs.getString("lyrics", "") ?: ""
                val nextLyrics = prefs.getString("nextLyrics", "") ?: ""
                val artPath = prefs.getString("artPath", "") ?: ""
                val accentColor = readInt(prefs, "accentColor", Color.parseColor("#55DF69"))

                if (spec.hasBackgroundTint) {
                    views.setInt(R.id.widget_background_image, "setColorFilter", Color.BLACK)
                }

                if (spec.hasTitleArtist) {
                    views.setTextViewText(R.id.widget_title, title)
                    views.setTextViewText(R.id.widget_artist, artist)
                }

                if (spec.legacy) {
                    views.setImageViewResource(
                        R.id.widget_play_pause,
                        if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                    )
                    views.setInt(R.id.widget_play_pause_background, "setColorFilter", accentColor)
                } else {
                    views.setImageViewResource(
                        R.id.widget_play_pause,
                        if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                    )
                }

                if (spec.hasProgress) {
                    val position = readLong(prefs, "position")
                    val duration = readLong(prefs, "duration")
                    val progress = if (duration > 0) (position * 100 / duration).toInt().coerceIn(0, 100) else 0
                    views.setProgressBar(R.id.widget_progress, 100, progress, false)
                }

                if (spec.hasLyrics) {
                    views.setTextViewText(
                        R.id.widget_lyric_active,
                        if (lyrics.isNotEmpty()) lyrics else "Lyrics will appear here...",
                    )
                    views.setTextViewText(R.id.widget_lyric_next, nextLyrics)
                    views.setViewVisibility(
                        R.id.widget_lyric_next,
                        if (lyrics.isNotEmpty() && nextLyrics.isNotEmpty()) View.VISIBLE else View.GONE,
                    )
                }

                val artFile = resolveArtFile(context, artPath)
                val artSpec = spec.art
                if (artSpec == null) {
                    bindLegacyArtwork(views, artFile)
                } else {
                    val (widthDp, heightDp) = widgetSizeDp(
                        context,
                        options ?: appWidgetManager.getAppWidgetOptions(appWidgetId),
                        spec,
                    )
                    views.setImageViewBitmap(
                        R.id.widget_artwork,
                        renderArtwork(context, artFile, artSpec(widthDp, heightDp)),
                    )
                }

                views.setOnClickPendingIntent(
                    R.id.widget_play_pause_container,
                    getPendingIntent(context, ACTION_PLAY_PAUSE, providerClass),
                )
                views.setOnClickPendingIntent(
                    R.id.widget_next,
                    getPendingIntent(context, ACTION_NEXT, providerClass),
                )
                if (spec.hasPrev) {
                    views.setOnClickPendingIntent(
                        R.id.widget_prev,
                        getPendingIntent(context, ACTION_PREV, providerClass),
                    )
                }

                // Wire optional shuffle & repeat buttons when present in the layout
                val shuffleId = context.resources.getIdentifier("widget_shuffle", "id", context.packageName)
                if (shuffleId != 0) {
                    val isShuffle = prefs.getBoolean("isShuffle", false)
                    views.setImageViewResource(
                        shuffleId,
                        if (isShuffle) R.drawable.ic_shuffle else R.drawable.ic_shuffle_off,
                    )
                    views.setOnClickPendingIntent(
                        shuffleId,
                        getPendingIntent(context, ACTION_SHUFFLE, providerClass),
                    )
                }

                val repeatId = context.resources.getIdentifier("widget_repeat", "id", context.packageName)
                if (repeatId != 0) {
                    val repeatMode = readInt(prefs, "repeatMode", 0)
                    views.setImageViewResource(
                        repeatId,
                        if (repeatMode == 2) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                    )
                    views.setInt(repeatId, "setImageAlpha", if (repeatMode == 0) 128 else 255)
                    views.setOnClickPendingIntent(
                        repeatId,
                        getPendingIntent(context, ACTION_REPEAT, providerClass),
                    )
                }

                val launchIntent = (context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: Intent(context, MainActivity::class.java)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                val launchPendingIntent = PendingIntent.getActivity(
                    context,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                if (spec.hasTitleArtist) {
                    views.setOnClickPendingIntent(R.id.widget_title, launchPendingIntent)
                    views.setOnClickPendingIntent(R.id.widget_artist, launchPendingIntent)
                }
                views.setOnClickPendingIntent(R.id.widget_artwork, launchPendingIntent)

                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (t: Throwable) {
                Log.e(TAG, "Error updating widget id=$appWidgetId", t)
            }
        }

        private fun readInt(prefs: SharedPreferences, key: String, fallback: Int): Int =
            try {
                prefs.getInt(key, fallback)
            } catch (_: ClassCastException) {
                try {
                    prefs.getLong(key, fallback.toLong()).toInt()
                } catch (_: Exception) {
                    fallback
                }
            }

        private fun readLong(prefs: SharedPreferences, key: String): Long =
            try {
                prefs.getLong(key, 0L)
            } catch (_: ClassCastException) {
                try {
                    prefs.getInt(key, 0).toLong()
                } catch (_: Exception) {
                    0L
                }
            }

        private fun resolveArtFile(context: Context, artPath: String): File? {
            val trimmed = artPath.trim()
            if (trimmed.isEmpty()) return null

            if (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true)
            ) {
                return resolveRemoteArtFile(context, trimmed)
            }

            if (trimmed.startsWith("content://", ignoreCase = true)) {
                return resolveContentArtFile(context, trimmed)
            }

            var cleanPath = trimmed
            if (cleanPath.startsWith("file://")) cleanPath = cleanPath.substring(7)
            else if (cleanPath.startsWith("file:")) cleanPath = cleanPath.substring(5)
            if (cleanPath.isEmpty()) return null

            var file = File(cleanPath)
            if (!file.isAbsolute) file = File(context.filesDir, cleanPath)
            if (!file.exists()) file = File(context.filesDir, "album_art/${file.name}")
            if (!file.exists()) file = File(context.filesDir, file.name)
            return file.takeIf { it.exists() }
        }

        private fun resolveRemoteArtFile(context: Context, url: String): File? {
            val cacheDir = File(context.cacheDir, WIDGET_ART_DIR).apply { mkdirs() }
            val cacheFile = File(cacheDir, "${sha256Hex(url)}.jpg")
            if (cacheFile.exists() && cacheFile.length() > 0L) {
                return cacheFile
            }

            // Check Coil's disk cache before hitting the network.
            val copiedFromCoil = runCatching {
                val diskCache = SingletonImageLoader.get(context).diskCache
                diskCache?.openSnapshot(url)?.use { snapshot ->
                    val source = snapshot.data.toFile()
                    if (source.exists() && source.length() > 0L) {
                        val tmp = File(cacheDir, "${cacheFile.name}.tmp")
                        source.copyTo(tmp, overwrite = true)
                        if (isValidImageFile(tmp) && tmp.renameTo(cacheFile)) {
                            true
                        } else {
                            tmp.delete()
                            false
                        }
                    } else {
                        false
                    }
                } ?: false
            }.getOrDefault(false)

            if (copiedFromCoil && cacheFile.exists()) {
                return cacheFile
            }

            // Not cached locally yet: download asynchronously and re-push widgets.
            if (inFlightArtKeys.add(url)) {
                val appCtx = context.applicationContext
                widgetScope.launch {
                    try {
                        val tmp = File(cacheDir, "${cacheFile.name}.tmp")
                        val request = Request.Builder().url(url).build()
                        val ok = runCatching {
                            artHttpClient.newCall(request).execute().use { resp ->
                                if (!resp.isSuccessful) return@use false
                                val body = resp.body ?: return@use false
                                tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
                                isValidImageFile(tmp) && tmp.renameTo(cacheFile)
                            }
                        }.getOrDefault(false)

                        if (!ok) {
                            tmp.delete()
                            return@launch
                        }

                        trimWidgetArtCache(cacheDir)
                        val currentArt = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .getString("artPath", "")
                            ?.trim()
                        if (currentArt == url) {
                            refreshAllWidgets(appCtx)
                        }
                    } finally {
                        inFlightArtKeys.remove(url)
                    }
                }
            }
            return null
        }

        private fun resolveContentArtFile(context: Context, uriString: String): File? {
            val cacheDir = File(context.cacheDir, WIDGET_ART_DIR).apply { mkdirs() }
            val cacheFile = File(cacheDir, "${sha256Hex(uriString)}.jpg")
            if (cacheFile.exists() && cacheFile.length() > 0L) {
                return cacheFile
            }

            if (inFlightArtKeys.add(uriString)) {
                val appCtx = context.applicationContext
                widgetScope.launch {
                    try {
                        val tmp = File(cacheDir, "${cacheFile.name}.tmp")
                        val ok = runCatching {
                            appCtx.contentResolver.openInputStream(Uri.parse(uriString))?.use { input ->
                                tmp.outputStream().use { out -> input.copyTo(out) }
                                isValidImageFile(tmp) && tmp.renameTo(cacheFile)
                            } ?: false
                        }.getOrDefault(false)
                        if (!ok) {
                            tmp.delete()
                            return@launch
                        }
                        trimWidgetArtCache(cacheDir)
                        val currentArt = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .getString("artPath", "")
                            ?.trim()
                        if (currentArt == uriString) {
                            refreshAllWidgets(appCtx)
                        }
                    } finally {
                        inFlightArtKeys.remove(uriString)
                    }
                }
            }
            return null
        }

        private fun isValidImageFile(file: File): Boolean {
            if (!file.exists() || file.length() <= 0L) return false
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            return opts.outWidth > 0 && opts.outHeight > 0
        }

        private fun trimWidgetArtCache(cacheDir: File) {
            val files = cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") } ?: return
            if (files.size <= MAX_WIDGET_ART_FILES) return
            files.sortedBy { it.lastModified() }
                .take(files.size - MAX_WIDGET_ART_FILES)
                .forEach { it.delete() }
        }

        private fun sha256Hex(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            return buildString(digest.size * 2) {
                for (b in digest) {
                    val v = b.toInt() and 0xFF
                    append("0123456789abcdef"[v ushr 4])
                    append("0123456789abcdef"[v and 0x0F])
                }
            }
        }

        private fun bindLegacyArtwork(views: RemoteViews, file: File?) {
            if (file == null) {
                views.setImageViewResource(R.id.widget_artwork, R.mipmap.ic_launcher)
                return
            }
            val bitmap = runCatching { decodeSampledBitmapFromFile(file.absolutePath, 128, 128) }.getOrNull()
            if (bitmap != null) {
                views.setImageViewBitmap(R.id.widget_artwork, getRoundedCornerBitmap(bitmap, 24))
            } else {
                views.setImageViewResource(R.id.widget_artwork, R.mipmap.ic_launcher)
            }
        }

        private fun widgetSizeDp(context: Context, options: Bundle?, spec: WidgetSpec): Pair<Int, Int> {
            val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val width = options?.getInt(
                if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
            ) ?: 0
            val height = options?.getInt(
                if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,
            ) ?: 0
            return Pair(
                if (width > 0) width else spec.designWidthDp,
                if (height > 0) height else spec.designHeightDp,
            )
        }

        private fun renderArtwork(context: Context, file: File?, box: ArtBox): Bitmap {
            val (width, height) = artPixelSize(context, box)
            val key = "${file?.absolutePath}|${file?.lastModified()}|$box|${width}x$height"
            artCache.get(key)?.let { return it }
            val source = file?.let { runCatching { decodeSampledBitmapFromFile(it.absolutePath, width, height) }.getOrNull() }
            return renderArtwork(context, source, box).also { artCache.put(key, it) }
        }

        private fun artPixelSize(context: Context, box: ArtBox): Pair<Int, Int> {
            val scale = artScale(context, box)
            return Pair(
                (box.widthDp * scale).toInt().coerceAtLeast(1),
                (box.heightDp * scale).toInt().coerceAtLeast(1),
            )
        }

        private fun artScale(context: Context, box: ArtBox): Float {
            val density = context.resources.displayMetrics.density
            val longestSide = maxOf(box.widthDp, box.heightDp) * density
            return if (longestSide > MAX_ART_SIDE_PX) density * MAX_ART_SIDE_PX / longestSide else density
        }

        internal fun renderArtwork(context: Context, source: Bitmap?, box: ArtBox): Bitmap {
            val scale = artScale(context, box)
            val (width, height) = artPixelSize(context, box)
            val content = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(content)
            if (source != null) {
                val fit = maxOf(width.toFloat() / source.width, height.toFloat() / source.height)
                val srcWidth = (width / fit).toInt().coerceAtMost(source.width)
                val srcHeight = (height / fit).toInt().coerceAtMost(source.height)
                val left = (source.width - srcWidth) / 2
                val top = (source.height - srcHeight) / 2
                canvas.drawBitmap(
                    source,
                    Rect(left, top, left + srcWidth, top + srcHeight),
                    Rect(0, 0, width, height),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
                )
            } else {
                canvas.drawColor(Color.parseColor("#242424"))
            }

            if (box.bottomScrim) {
                val scrim = Paint()
                scrim.shader = LinearGradient(
                    0f, height * 0.4f, 0f, height.toFloat(),
                    Color.TRANSPARENT, Color.parseColor("#D9000000"), Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrim)
            }
            if (box.fadeLeft) {
                val fade = Paint()
                fade.shader = LinearGradient(
                    0f, 0f, width * 0.75f, 0f,
                    Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP,
                )
                fade.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fade)
            }

            val radius = CARD_RADIUS_DP * scale
            val leftRadius = if (box.roundRightOnly) 0f else radius
            val outline = Path()
            outline.addRoundRect(
                RectF(0f, 0f, width.toFloat(), height.toFloat()),
                floatArrayOf(leftRadius, leftRadius, radius, radius, radius, radius, leftRadius, leftRadius),
                Path.Direction.CW,
            )
            val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = BitmapShader(content, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            Canvas(output).drawPath(outline, paint)
            return output
        }

        private fun decodeSampledBitmapFromFile(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, options)
            options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
            options.inJustDecodeBounds = false
            return BitmapFactory.decodeFile(path, options)
        }

        private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
            val height = options.outHeight
            val width = options.outWidth
            var inSampleSize = 1
            if (height > reqHeight || width > reqWidth) {
                val halfHeight = height / 2
                val halfWidth = width / 2
                while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                    inSampleSize *= 2
                }
            }
            return inSampleSize
        }

        private fun getPendingIntent(
            context: Context,
            action: String,
            providerClass: Class<out PlayerWidgetProvider>,
        ): PendingIntent {
            val intent = Intent(context, providerClass).apply { this.action = action }
            return PendingIntent.getBroadcast(
                context,
                action.hashCode() + providerClass.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun getRoundedCornerBitmap(bitmap: Bitmap, pixels: Int): Bitmap {
            val output = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint().apply {
                isAntiAlias = true
                color = -0xbdbdbe
            }
            val rect = Rect(0, 0, bitmap.width, bitmap.height)
            canvas.drawARGB(0, 0, 0, 0)
            canvas.drawRoundRect(RectF(rect), pixels.toFloat(), pixels.toFloat(), paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(bitmap, rect, rect, paint)
            return output
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId, javaClass)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        updateWidget(context, appWidgetManager, appWidgetId, javaClass, newOptions)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (PlaybackActionDispatcher.isSupportedAction(action)) {
            PlaybackActionDispatcher.dispatch(context, action)
        }
    }
}

class PlayerWidgetProviderSquareArtwork : PlayerWidgetProvider()
class PlayerWidgetProviderSquareProgress : PlayerWidgetProvider()
class PlayerWidgetProviderLargeLyrics : PlayerWidgetProvider()
class PlayerWidgetProviderBar : PlayerWidgetProvider()
class PlayerWidgetProviderMedium : PlayerWidgetProvider()
class PlayerWidgetProviderLargeArtwork : PlayerWidgetProvider()
class PlayerWidgetProviderLargeArtworkInfo : PlayerWidgetProvider()
class PlayerWidgetProviderTallArtwork : PlayerWidgetProvider()
class PlayerWidgetProviderTallArtworkInfo : PlayerWidgetProvider()
class PlayerWidgetProviderDial : PlayerWidgetProvider()
class PlayerWidgetProviderArtworkSide : PlayerWidgetProvider()
