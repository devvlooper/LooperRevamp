package com.looper.music

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.OpenableColumns
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Floating `ACTION_VIEW` audio player ("Open with Looper") that previews local
 * or `content://` audio files without disturbing the main app queue or stats.
 * Features full `MediaMetadataRetriever` + `jaudiotagger` metadata extraction,
 * artwork rendering, interactive seek slider, play/pause, repeat, playback
 * speed toggle, audio focus + becoming-noisy handling, and "Open in Looper".
 */
class QuickPlayActivity : Activity() {
    private data class QuickMetadata(
        val title: String,
        val artist: String,
        val album: String,
        val qualityBadge: String,
        val durationMs: Long,
        val artwork: Bitmap?,
    )

    private var player: MediaPlayer? = null
    private var prepared = false
    private var currentUri: Uri? = null
    private var focusRequest: AudioFocusRequest? = null
    private var resumeOnFocusGain = false
    private var noisyReceiverRegistered = false
    private var isUserSeeking = false
    private var repeatEnabled = false
    private var speedIndex = 1 // 1.0x

    private val handler = Handler(Looper.getMainLooper())
    private val metadataExecutor = Executors.newSingleThreadExecutor()
    private val openGeneration = AtomicInteger(0)

    private lateinit var artworkView: ImageView
    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var qualityView: TextView
    private lateinit var playPauseView: ImageView
    private lateinit var repeatButton: ImageButton
    private lateinit var speedButton: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var elapsedView: TextView
    private lateinit var durationView: TextView
    private lateinit var openInLooperButton: TextView

    private val audioManager by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }
    private val dmSansTypeface: Typeface? by lazy {
        runCatching { ResourcesCompat.getFont(this, R.font.dm_sans) }.getOrNull()
    }

    private val tick = object : Runnable {
        override fun run() {
            updateProgress()
            handler.postDelayed(this, 250L)
        }
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocusGain = false
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (player?.isPlaying == true) resumeOnFocusGain = true
                pause()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    play()
                }
            }
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                resumeOnFocusGain = false
                pause()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.quick_play_enter, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, R.anim.quick_play_exit)
        }

        setContentView(buildFloatingCardUi())
        registerNoisyReceiver()
        open(intent)
    }

    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, R.anim.quick_play_exit)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        open(intent)
    }

    override fun onStop() {
        super.onStop()
        val power = getSystemService(POWER_SERVICE) as PowerManager
        if (power.isInteractive && !isChangingConfigurations) {
            finish()
        }
    }

    override fun onDestroy() {
        openGeneration.incrementAndGet()
        handler.removeCallbacks(tick)
        unregisterNoisyReceiver()
        release()
        metadataExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun buildFloatingCardUi(): View {
        val cardWidthPx = dp(348)
        val root = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            )
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(20f)
                setColor(Color.parseColor("#161618"))
                setStroke(dp(1), Color.parseColor("#1FFFFFFF"))
            }
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        root.addView(card, FrameLayout.LayoutParams(cardWidthPx, FrameLayout.LayoutParams.WRAP_CONTENT))

        // Header row: "Quick Play" badge + "Open in Looper" deep-link CTA
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brandBadge = TextView(this).apply {
            text = "QUICK PLAY"
            textSize = 10f
            letterSpacing = 0.08f
            setTextColor(Color.parseColor("#88FFFFFF"))
            typeface = Typeface.create(dmSansTypeface, Typeface.BOLD)
        }
        openInLooperButton = TextView(this).apply {
            text = "Open in Looper ↗"
            textSize = 11.5f
            setTextColor(Color.parseColor("#141414"))
            typeface = Typeface.create(dmSansTypeface, Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(99f)
                setColor(Color.parseColor("#D8D5C2"))
            }
            setPadding(dp(10), dp(4), dp(10), dp(4))
            isClickable = true
            isFocusable = true
            setOnClickListener { openInLooperApp() }
        }
        headerRow.addView(
            brandBadge,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        headerRow.addView(openInLooperButton)
        card.addView(headerRow)

        // Track info row: Artwork + Title / Artist / Quality pill
        val trackRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val trackRowLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(12) }
        card.addView(trackRow, trackRowLp)

        artworkView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_XY
        }
        trackRow.addView(artworkView, LinearLayout.LayoutParams(dp(96), dp(96)))

        val metaColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val metaColLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(14)
        }
        trackRow.addView(metaColumn, metaColLp)

        titleView = TextView(this).apply {
            textSize = 15.5f
            setTextColor(Color.WHITE)
            typeface = Typeface.create(dmSansTypeface, Typeface.BOLD)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        metaColumn.addView(titleView)

        artistView = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#AAFFFFFF"))
            typeface = dmSansTypeface
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        metaColumn.addView(
            artistView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(3) },
        )

        qualityView = TextView(this).apply {
            textSize = 10.5f
            setTextColor(Color.parseColor("#D8D5C2"))
            typeface = Typeface.create(dmSansTypeface, Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(6f)
                setColor(Color.parseColor("#1AD8D5C2"))
            }
            setPadding(dp(7), dp(2), dp(7), dp(2))
            visibility = View.GONE
        }
        metaColumn.addView(
            qualityView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(6) },
        )

        // Seek slider + timestamps
        seekBar = SeekBar(this).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(Color.parseColor("#D8D5C2"))
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2AFFFFFF"))
            thumbTintList = ColorStateList.valueOf(Color.parseColor("#D8D5C2"))
            setPadding(dp(6), dp(4), dp(6), dp(4))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val dur = player?.takeIf { prepared }?.duration?.coerceAtLeast(0) ?: 0
                        val previewMs = (dur.toLong() * progress / max).coerceAtLeast(0L)
                        elapsedView.text = formatTime(previewMs)
                    }
                }

                override fun onStartTrackingTouch(bar: SeekBar?) {
                    isUserSeeking = true
                }

                override fun onStopTrackingTouch(bar: SeekBar?) {
                    isUserSeeking = false
                    val mp = player ?: return
                    if (!prepared) return
                    val dur = mp.duration.coerceAtLeast(0)
                    val target = ((dur.toLong() * (bar?.progress ?: 0)) / max).toInt().coerceIn(0, dur)
                    mp.seekTo(target)
                    updateProgress()
                }
            })
        }
        card.addView(
            seekBar,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(12) },
        )

        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        elapsedView = TextView(this).apply {
            text = "0:00"
            textSize = 11f
            setTextColor(Color.parseColor("#88FFFFFF"))
            typeface = dmSansTypeface
        }
        durationView = TextView(this).apply {
            text = "0:00"
            textSize = 11f
            setTextColor(Color.parseColor("#88FFFFFF"))
            typeface = dmSansTypeface
            gravity = Gravity.END
        }
        timeRow.addView(elapsedView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        timeRow.addView(durationView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(timeRow)

        // Controls row: Repeat | -10s | Play/Pause | +10s | Speed
        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        card.addView(
            controlsRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(8) },
        )

        repeatButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_repeat)
            setBackgroundColor(Color.TRANSPARENT)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            imageTintList = ColorStateList.valueOf(Color.parseColor("#66FFFFFF"))
            contentDescription = "Repeat"
            setOnClickListener { toggleRepeat() }
        }
        controlsRow.addView(repeatButton, LinearLayout.LayoutParams(dp(40), dp(40)))

        val prevButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_widget_prev)
            setBackgroundColor(Color.TRANSPARENT)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = "Back 10 seconds"
            setOnClickListener { seekBy(-10_000) }
        }
        controlsRow.addView(
            prevButton,
            LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(10) },
        )

        val playContainer = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#D8D5C2"))
            }
            isClickable = true
            isFocusable = true
            contentDescription = "Play or pause"
            setOnClickListener { togglePlayPause() }
        }
        playPauseView = ImageView(this).apply {
            setImageResource(R.drawable.ic_widget_play)
            imageTintList = ColorStateList.valueOf(Color.parseColor("#141414"))
        }
        playContainer.addView(
            playPauseView,
            FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER),
        )
        controlsRow.addView(
            playContainer,
            LinearLayout.LayoutParams(dp(50), dp(50)).apply {
                marginStart = dp(12)
                marginEnd = dp(12)
            },
        )

        val nextButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_widget_next)
            setBackgroundColor(Color.TRANSPARENT)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = "Forward 10 seconds"
            setOnClickListener { seekBy(10_000) }
        }
        controlsRow.addView(
            nextButton,
            LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(10) },
        )

        speedButton = TextView(this).apply {
            text = "1.0x"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#CCFFFFFF"))
            typeface = Typeface.create(dmSansTypeface, Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(99f)
                setColor(Color.parseColor("#1AFFFFFF"))
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { cycleSpeed() }
        }
        controlsRow.addView(speedButton, LinearLayout.LayoutParams(dp(44), dp(30)))

        return root
    }

    private fun open(intent: Intent?) {
        val uri = intent?.data ?: run {
            finish()
            return
        }
        currentUri = uri
        release()
        repeatEnabled = false
        speedIndex = 1
        updateRepeatUi()
        updateSpeedUi()

        val fallbackName = displayName(uri)
        titleView.text = fallbackName
        artistView.text = ""
        artistView.visibility = View.GONE
        qualityView.visibility = View.GONE
        seekBar.progress = 0
        elapsedView.text = "0:00"
        durationView.text = "0:00"
        artworkView.setImageBitmap(
            PlayerWidgetProvider.renderArtwork(
                this,
                null,
                PlayerWidgetProvider.ArtBox(96, 96),
            ),
        )

        val generation = openGeneration.incrementAndGet()
        metadataExecutor.execute {
            val extracted = extractFullMetadata(uri, fallbackName)
            handler.post {
                if (generation != openGeneration.get() || isDestroyed) return@post
                applyMetadata(extracted)
            }
        }

        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                setDataSource(this@QuickPlayActivity, uri)
                setOnPreparedListener {
                    prepared = true
                    it.isLooping = repeatEnabled
                    applyPlaybackSpeed(it)
                    val dur = it.duration.coerceAtLeast(0)
                    if (dur > 0) durationView.text = formatTime(dur.toLong())
                    play()
                }
                setOnCompletionListener {
                    if (!repeatEnabled) {
                        updatePlayIcon()
                        seekBar.progress = seekBar.max
                        val dur = it.duration.coerceAtLeast(0).toLong()
                        if (dur > 0L) elapsedView.text = formatTime(dur)
                        handler.removeCallbacks(tick)
                        abandonFocus()
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "Playback error $what/$extra for $uri")
                    finish()
                    true
                }
            }
            player = mp
            mp.prepareAsync()
        } catch (e: Exception) {
            Log.e(TAG, "Can't open $uri", e)
            finish()
        }
    }

    private fun extractFullMetadata(uri: Uri, fallbackName: String): QuickMetadata {
        var songTitle: String? = null
        var songArtist: String? = null
        var songAlbum: String? = null
        var pictureBytes: ByteArray? = null
        var durationMs = 0L
        var bitrateKbps: Int? = null
        var sampleRateHz: Int? = null
        var bitsPerSample: Int? = null
        var codec: String? = null

        // 1. MediaMetadataRetriever pass (works directly on content:// & file://)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(this, uri)
            songTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            songArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
            songAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            bitrateKbps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()?.div(1000)?.takeIf { it > 0 }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                sampleRateHz = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                    ?.toIntOrNull()?.takeIf { it > 0 }
                bitsPerSample = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)
                    ?.toIntOrNull()?.takeIf { it > 0 }
            }
            codec = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?.substringAfter('/')
                ?.uppercase(Locale.US)
                ?.replace("MPEG", "MP3")
                ?.replace("X-FLAC", "FLAC")
            pictureBytes = retriever.embeddedPicture?.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            Log.w(TAG, "MediaMetadataRetriever failed for $uri", e)
        } finally {
            runCatching { retriever.release() }
        }

        // 2. jaudiotagger enrichment (direct File or temporary cache file for content://)
        var tempCopy: File? = null
        try {
            val targetFile: File? = when (uri.scheme?.lowercase(Locale.US)) {
                "file" -> uri.path?.let(::File)?.takeIf { it.exists() && it.canRead() }
                else -> {
                    val ext = inferExtension(uri)
                    val tmp = File(cacheDir, "qp_${System.nanoTime()}.$ext")
                    val copied = runCatching {
                        contentResolver.openInputStream(uri)?.use { input ->
                            tmp.outputStream().use { out -> input.copyTo(out) }
                            true
                        } ?: false
                    }.getOrDefault(false)
                    if (copied && tmp.length() > 0L) {
                        tempCopy = tmp
                        tmp
                    } else {
                        tmp.delete()
                        null
                    }
                }
            }

            if (targetFile != null) {
                val audioFile = AudioFileIO.read(targetFile)
                audioFile.audioHeader?.let { header ->
                    bitrateKbps = header.bitRateAsNumber.toInt().takeIf { it > 0 } ?: bitrateKbps
                    sampleRateHz = header.sampleRateAsNumber.takeIf { it > 0 } ?: sampleRateHz
                    bitsPerSample = header.bitsPerSample.takeIf { it > 0 } ?: bitsPerSample
                    codec = header.encodingType?.takeIf { it.isNotBlank() }?.uppercase(Locale.US)
                        ?: targetFile.extension.uppercase(Locale.US).takeIf { it.isNotBlank() }
                        ?: codec
                    if (durationMs <= 0L && header.trackLength > 0) {
                        durationMs = header.trackLength * 1000L
                    }
                }
                audioFile.tag?.let { tag ->
                    if (songTitle.isNullOrBlank()) {
                        songTitle = tag.getFirst(FieldKey.TITLE)?.takeIf { it.isNotBlank() }
                    }
                    if (songArtist.isNullOrBlank()) {
                        songArtist = tag.getFirst(FieldKey.ARTIST)?.takeIf { it.isNotBlank() }
                    }
                    if (songAlbum.isNullOrBlank()) {
                        songAlbum = tag.getFirst(FieldKey.ALBUM)?.takeIf { it.isNotBlank() }
                    }
                    if (pictureBytes == null) {
                        pictureBytes = tag.firstArtwork?.binaryData?.takeIf { it.isNotEmpty() }
                    }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "jaudiotagger enrichment skipped for $uri: ${e.message}")
        } finally {
            tempCopy?.delete()
        }

        val bitmap = pictureBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }

        val artistLine = listOfNotNull(
            songArtist?.takeIf { it.isNotBlank() },
            songAlbum?.takeIf { it.isNotBlank() },
        ).joinToString(" • ")

        val qualityParts = buildList {
            codec?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (bitsPerSample != null && sampleRateHz != null) {
                val khz = sampleRateHz / 1000.0
                val khzStr = if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else String.format(Locale.US, "%.1f kHz", khz)
                add("$bitsPerSample-bit / $khzStr")
            } else if (sampleRateHz != null) {
                val khz = sampleRateHz / 1000.0
                val khzStr = if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else String.format(Locale.US, "%.1f kHz", khz)
                add(khzStr)
            }
            if (bitrateKbps != null && (bitsPerSample == null || bitsPerSample <= 16)) {
                add("$bitrateKbps kbps")
            }
        }

        return QuickMetadata(
            title = songTitle?.takeIf { it.isNotBlank() } ?: fallbackName,
            artist = artistLine,
            album = songAlbum.orEmpty(),
            qualityBadge = qualityParts.joinToString(" • "),
            durationMs = durationMs,
            artwork = bitmap,
        )
    }

    private fun applyMetadata(meta: QuickMetadata) {
        titleView.text = meta.title
        if (meta.artist.isNotBlank()) {
            artistView.text = meta.artist
            artistView.visibility = View.VISIBLE
        } else {
            artistView.visibility = View.GONE
        }
        if (meta.qualityBadge.isNotBlank()) {
            qualityView.text = meta.qualityBadge
            qualityView.visibility = View.VISIBLE
        } else {
            qualityView.visibility = View.GONE
        }
        if (meta.durationMs > 0L && durationView.text == "0:00") {
            durationView.text = formatTime(meta.durationMs)
        }
        artworkView.setImageBitmap(
            PlayerWidgetProvider.renderArtwork(
                this,
                meta.artwork,
                PlayerWidgetProvider.ArtBox(96, 96),
            ),
        )
    }

    private fun inferExtension(uri: Uri): String {
        val nameExt = displayNameWithExtension(uri).substringAfterLast('.', "").lowercase(Locale.US)
        if (nameExt.isNotBlank() && nameExt.length <= 5) return nameExt
        val mime = contentResolver.getType(uri)
        return MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "mp3"
    }

    private fun displayName(uri: Uri): String =
        displayNameWithExtension(uri).substringBeforeLast('.').ifBlank { "Audio Preview" }

    private fun displayNameWithExtension(uri: Uri): String {
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val name = cursor.getString(0)
                        if (!name.isNullOrBlank()) return name
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: ""
    }

    private fun togglePlayPause() {
        val mp = player ?: return
        if (!prepared) return
        resumeOnFocusGain = false
        if (mp.isPlaying) pause() else play()
    }

    private fun play() {
        val mp = player ?: return
        if (!prepared || !requestFocus()) return
        applyPlaybackSpeed(mp)
        mp.start()
        updatePlayIcon()
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun pause() {
        val mp = player ?: return
        if (prepared && mp.isPlaying) mp.pause()
        updatePlayIcon()
        handler.removeCallbacks(tick)
        updateProgress()
    }

    private fun seekBy(deltaMs: Int) {
        val mp = player ?: return
        if (!prepared) return
        val target = (mp.currentPosition + deltaMs).coerceIn(0, mp.duration.coerceAtLeast(0))
        mp.seekTo(target)
        updateProgress()
    }

    private fun toggleRepeat() {
        repeatEnabled = !repeatEnabled
        player?.takeIf { prepared }?.isLooping = repeatEnabled
        updateRepeatUi()
    }

    private fun updateRepeatUi() {
        repeatButton.setImageResource(if (repeatEnabled) R.drawable.ic_repeat_one else R.drawable.ic_repeat)
        repeatButton.imageTintList = ColorStateList.valueOf(
            Color.parseColor(if (repeatEnabled) "#D8D5C2" else "#66FFFFFF"),
        )
    }

    private fun cycleSpeed() {
        speedIndex = (speedIndex + 1) % SPEED_PRESETS.size
        updateSpeedUi()
        player?.takeIf { prepared }?.let { applyPlaybackSpeed(it) }
    }

    private fun updateSpeedUi() {
        val speed = SPEED_PRESETS[speedIndex]
        speedButton.text = if (speed == 1.0f) "1.0x" else "${speed}x"
        speedButton.setTextColor(
            Color.parseColor(if (speed == 1.0f) "#CCFFFFFF" else "#141414"),
        )
        (speedButton.background as? GradientDrawable)?.setColor(
            Color.parseColor(if (speed == 1.0f) "#1AFFFFFF" else "#D8D5C2"),
        )
    }

    private fun applyPlaybackSpeed(mp: MediaPlayer) {
        val targetSpeed = SPEED_PRESETS[speedIndex]
        runCatching {
            val wasPlaying = mp.isPlaying
            mp.playbackParams = mp.playbackParams.setSpeed(targetSpeed)
            if (!wasPlaying && mp.isPlaying) {
                mp.pause()
            }
        }.onFailure { err ->
            Log.w(TAG, "Playback speed $targetSpeed failed", err)
        }
    }

    private fun openInLooperApp() {
        val uri = currentUri
        val launch = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = uri
            if (uri != null) {
                putExtra("quick_play_uri", uri.toString())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        runCatching { startActivity(launch) }
            .onFailure { Log.w(TAG, "Failed opening MainActivity from QuickPlay", it) }
        finish()
    }

    private fun updatePlayIcon() {
        val playing = prepared && player?.isPlaying == true
        playPauseView.setImageResource(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
    }

    private fun updateProgress() {
        val mp = player ?: return
        if (!prepared || isUserSeeking) return
        val duration = mp.duration.coerceAtLeast(0)
        val position = mp.currentPosition.coerceAtLeast(0)
        seekBar.progress = if (duration > 0) (position.toLong() * seekBar.max / duration).toInt().coerceIn(0, seekBar.max) else 0
        elapsedView.text = formatTime(position.toLong())
        if (duration > 0) durationView.text = formatTime(duration.toLong())
    }

    private fun requestFocus(): Boolean {
        val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(focusListener, handler)
            .build()
            .also { focusRequest = it }
        return audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(noisyReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(noisyReceiver, filter)
        }
        noisyReceiverRegistered = true
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { unregisterReceiver(noisyReceiver) }
        noisyReceiverRegistered = false
    }

    private fun release() {
        handler.removeCallbacks(tick)
        prepared = false
        player?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        player = null
        abandonFocus()
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun dpF(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    companion object {
        private const val TAG = "QuickPlay"
        private val SPEED_PRESETS = floatArrayOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    }
}
