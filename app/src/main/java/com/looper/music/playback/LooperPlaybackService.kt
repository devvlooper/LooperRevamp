package com.looper.music.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.looper.music.MainActivity
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.features.online.InnerTubeClients
import com.looper.music.features.online.OnlinePlayback
import com.looper.music.playback.dsp.EqualizerEngine
import com.looper.music.playback.dsp.LooperAudioProcessor
import com.looper.music.playback.dsp.PcmTapListener
import com.looper.music.playback.dsp.SpectrumProcessor
import com.looper.music.platform.AudioFocusManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.inject.Inject

@UnstableApi
@AndroidEntryPoint
class LooperPlaybackService : MediaSessionService() {
    @Inject
    lateinit var equalizerEngine: EqualizerEngine

    @Inject
    lateinit var looperAudioProcessor: LooperAudioProcessor

    @Inject
    lateinit var spectrumProcessor: SpectrumProcessor

    @Inject
    lateinit var audioFocusManager: AudioFocusManager

    @Inject
    lateinit var onlinePlayback: OnlinePlayback

    @Inject
    lateinit var songDao: SongDao

    private val pcmTapListener = PcmTapListener { monoSamples, sampleRateHz, _ ->
        spectrumProcessor.onPcmSamples(monoSamples, sampleRateHz)
    }

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(looperAudioProcessor))
                .build()
        }

        looperAudioProcessor.addPcmTapListener(pcmTapListener)

        val dataSourceFactory = DataSource.Factory {
            InnerTubeAwareDataSource(
                context = this,
                onlinePlayback = onlinePlayback,
                songDao = songDao,
            )
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_OFF
                addListener(object : Player.Listener {
                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        equalizerEngine.attachToSession(audioSessionId)
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        spectrumProcessor.setPlaying(isPlaying)
                    }
                })
                equalizerEngine.attachToSession(audioSessionId)
            }

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        looperAudioProcessor.removePcmTapListener(pcmTapListener)
        equalizerEngine.release()
        spectrumProcessor.release()
        audioFocusManager.abandonFocus()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}

@UnstableApi
private class InnerTubeAwareDataSource(
    private val context: Context,
    private val onlinePlayback: OnlinePlayback,
    private val songDao: SongDao,
) : DataSource {
    private val transferListeners = mutableListOf<TransferListener>()
    private var activeDelegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        transferListeners += transferListener
        activeDelegate?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val rawUri = dataSpec.uri
        val effectiveSpec = if (rawUri.scheme == "yt") {
            val videoId = rawUri.host?.takeIf { it.isNotBlank() }
                ?: rawUri.schemeSpecificPart.removePrefix("//").trim()
            val resolved = runBlocking {
                val path = "yt:$videoId"
                val existing = songDao.getByPaths(listOf(path)).firstOrNull()
                    ?: SongEntity(
                        path = path,
                        title = videoId,
                        dateAdded = System.currentTimeMillis(),
                    )
                onlinePlayback.sourceFor(existing)
            }
            val nextUri = if (resolved.path.startsWith("http", ignoreCase = true)) {
                Uri.parse(resolved.path)
            } else {
                Uri.fromFile(File(resolved.path))
            }
            dataSpec.buildUpon().setUri(nextUri).build()
        } else {
            dataSpec
        }

        val scheme = effectiveSpec.uri.scheme?.lowercase()
        val delegate: DataSource = if (scheme == "http" || scheme == "https") {
            val ua = InnerTubeClients.userAgentFor(effectiveSpec.uri.toString())
            DefaultHttpDataSource.Factory()
                .setUserAgent(ua)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(30_000)
                .createDataSource()
        } else {
            DefaultDataSource.Factory(context).createDataSource()
        }
        transferListeners.forEach { delegate.addTransferListener(it) }
        activeDelegate = delegate
        return delegate.open(effectiveSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        activeDelegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun close() {
        try {
            activeDelegate?.close()
        } finally {
            activeDelegate = null
        }
    }
}
