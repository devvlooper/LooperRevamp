package com.looper.music.playback

import android.content.Context
import android.media.AudioManager
import com.looper.music.R
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.playback.dsp.EqualizerEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Platform audio service facade for call-state checks, task-removal behavior,
 * normalization gain tracking, and audio cache configuration.
 * Mirrors `AudioService` from `audio_service.dart` for Media3 ExoPlayer.
 */
@Singleton
class AudioService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    val equalizerEngine: EqualizerEngine,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _onlineLoudnessGainDb = MutableStateFlow(0.0)
    val onlineLoudnessGainDb: StateFlow<Double> = _onlineLoudnessGainDb.asStateFlow()

    @Volatile
    var stopOnTaskRemoved: Boolean = AppDefaults.STOP_ON_TASK_REMOVED
        private set

    fun isOnCall(): Boolean {
        val mode = runCatching { audioManager.mode }.getOrDefault(AudioManager.MODE_NORMAL)
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
    }

    suspend fun setStopOnTaskRemoved(value: Boolean) {
        stopOnTaskRemoved = value
        settingsRepository.updateStopOnTaskRemoved(value)
    }

    fun setOnlineLoudnessGainDb(gainDb: Double) {
        _onlineLoudnessGainDb.value = gainDb
    }

    fun unknownArtistLabel(): String = context.getString(R.string.unknownArtist)

    fun unknownAlbumLabel(): String = context.getString(R.string.unknownAlbum)

    companion object {
        const val AUDIO_ROUTE_SETTLE_DELAY_MS = 800L
        const val CACHE_CHECK_TIMEOUT_MS = 4_000L
    }
}
