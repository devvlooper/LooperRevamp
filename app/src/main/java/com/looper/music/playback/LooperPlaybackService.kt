package com.looper.music.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.looper.music.MainActivity
import com.looper.music.playback.dsp.EqualizerEngine
import com.looper.music.playback.dsp.LooperAudioProcessor
import com.looper.music.playback.dsp.PcmTapListener
import com.looper.music.playback.dsp.SpectrumProcessor
import com.looper.music.platform.AudioFocusManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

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

        val player = ExoPlayer.Builder(this, renderersFactory)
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
