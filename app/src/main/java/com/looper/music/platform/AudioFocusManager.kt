package com.looper.music.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.data.settings.AppSettingsState
import com.looper.music.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class AudioFocusPolicy(
    val audioFocus: Boolean = AppDefaults.AUDIO_FOCUS,
    val audioFocusRequestOnPlay: Boolean = AppDefaults.AUDIO_FOCUS_REQUEST_ON_PLAY,
    val audioFocusReleaseOnPause: Boolean = AppDefaults.AUDIO_FOCUS_RELEASE_ON_PAUSE,
    val audioFocusStopOnOtherSession: Boolean = AppDefaults.AUDIO_FOCUS_STOP_ON_OTHER_SESSION,
    val audioFocusRestartOnGain: Boolean = AppDefaults.AUDIO_FOCUS_RESTART_ON_GAIN,
    val resumeAfterCall: Boolean = AppDefaults.RESUME_AFTER_CALL,
    val pauseOnDuck: Boolean = AppDefaults.PAUSE_ON_DUCK,
    val permanentAudioFocusChange: Boolean = AppDefaults.PERMANENT_AUDIO_FOCUS_CHANGE,
) {
    companion object {
        fun fromSettings(settings: AppSettingsState): AudioFocusPolicy = AudioFocusPolicy(
            audioFocus = settings.audioFocus,
            audioFocusRequestOnPlay = settings.audioFocusRequestOnPlay,
            audioFocusReleaseOnPause = settings.audioFocusReleaseOnPause,
            audioFocusStopOnOtherSession = settings.audioFocusStopOnOtherSession,
            audioFocusRestartOnGain = settings.audioFocusRestartOnGain,
            resumeAfterCall = settings.resumeAfterCall,
            pauseOnDuck = settings.pauseOnDuck,
            permanentAudioFocusChange = settings.permanentAudioFocusChange,
        )
    }
}

sealed interface AudioFocusCommand {
    data object Pause : AudioFocusCommand
    data object Stop : AudioFocusCommand
    data object Resume : AudioFocusCommand
    data class Duck(val volumeMultiplier: Float = 0.25f) : AudioFocusCommand
    data object RestoreVolume : AudioFocusCommand
}

data class AudioFocusState(
    val hasFocus: Boolean = false,
    val isDucked: Boolean = false,
    val pausedByFocusLoss: Boolean = false,
    val pausedByTransientLoss: Boolean = false,
    val pausedByDuck: Boolean = false,
    val policy: AudioFocusPolicy = AudioFocusPolicy(),
)

/**
 * Coordinates Android system audio focus transitions with Looper's full audio-focus
 * settings matrix (`audioFocus`, `audioFocusRequestOnPlay`, `audioFocusReleaseOnPause`,
 * `audioFocusStopOnOtherSession`, `audioFocusRestartOnGain`, `resumeAfterCall`,
 * `pauseOnDuck`, `permanentAudioFocusChange`).
 */
@Singleton
class AudioFocusManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) {
    interface Listener {
        fun onAudioFocusCommand(command: AudioFocusCommand)
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AudioFocusState())
    val state: StateFlow<AudioFocusState> = _state.asStateFlow()

    private val _commands = MutableSharedFlow<AudioFocusCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<AudioFocusCommand> = _commands.asSharedFlow()

    @Volatile
    var listener: Listener? = null

    @Volatile
    private var isPlaybackActive: Boolean = false

    private var activeFocusRequest: AudioFocusRequest? = null
    private var builtForPauseOnDuck: Boolean? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        handleFocusChange(focusChange)
    }

    init {
        scope.launch {
            settingsRepository.settings.collect { settings ->
                updatePolicy(AudioFocusPolicy.fromSettings(settings))
            }
        }
    }

    fun updatePolicy(settings: AppSettingsState) {
        updatePolicy(AudioFocusPolicy.fromSettings(settings))
    }

    fun updatePolicy(policy: AudioFocusPolicy) {
        val prevPolicy = _state.value.policy
        _state.update { it.copy(policy = policy) }

        if (!policy.audioFocus) {
            // User disabled audio focus management: abandon focus and restore any duck.
            val wasDucked = _state.value.isDucked
            abandonFocus()
            _state.update {
                it.copy(
                    isDucked = false,
                    pausedByFocusLoss = false,
                    pausedByTransientLoss = false,
                    pausedByDuck = false,
                )
            }
            if (wasDucked) emitCommand(AudioFocusCommand.RestoreVolume)
            return
        }

        if (prevPolicy.pauseOnDuck != policy.pauseOnDuck) {
            // Rebuild request on next acquisition so `willPauseWhenDucked` stays accurate.
            builtForPauseOnDuck = null
            if (_state.value.hasFocus) {
                requestFocusInternal(policy)
            }
        }

        if (!policy.audioFocusRequestOnPlay && !_state.value.hasFocus) {
            requestFocusInternal(policy)
        }
    }

    /**
     * Notifies [AudioFocusManager] whether the underlying player is actively outputting audio.
     */
    fun onPlaybackStateChanged(isPlaying: Boolean) {
        isPlaybackActive = isPlaying
        if (isPlaying) {
            _state.update {
                it.copy(
                    pausedByFocusLoss = false,
                    pausedByTransientLoss = false,
                    pausedByDuck = false,
                )
            }
        }
    }

    /**
     * Should be called right before starting playback. Returns `true` if playback is allowed
     * to proceed (either focus is granted or `settings.audioFocus == false`).
     */
    fun onPlayRequested(): Boolean {
        val policy = _state.value.policy
        if (!policy.audioFocus) return true

        _state.update {
            it.copy(
                pausedByFocusLoss = false,
                pausedByTransientLoss = false,
                pausedByDuck = false,
            )
        }

        if (!policy.audioFocusRequestOnPlay && _state.value.hasFocus) {
            return true
        }
        return requestFocusInternal(policy)
    }

    /**
     * Should be called when the user explicitly pauses playback.
     */
    fun onPausedByUser() {
        isPlaybackActive = false
        val wasDucked = _state.value.isDucked
        _state.update {
            it.copy(
                isDucked = false,
                pausedByFocusLoss = false,
                pausedByTransientLoss = false,
                pausedByDuck = false,
            )
        }
        if (wasDucked) emitCommand(AudioFocusCommand.RestoreVolume)
        if (_state.value.policy.audioFocusReleaseOnPause) {
            abandonFocus()
        }
    }

    /**
     * Should be called when playback stops or the player releases.
     */
    fun onStopped() {
        isPlaybackActive = false
        val wasDucked = _state.value.isDucked
        _state.update {
            it.copy(
                isDucked = false,
                pausedByFocusLoss = false,
                pausedByTransientLoss = false,
                pausedByDuck = false,
            )
        }
        if (wasDucked) emitCommand(AudioFocusCommand.RestoreVolume)
        abandonFocus()
    }

    fun abandonFocus() {
        activeFocusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
                .onFailure { Log.w(TAG, "Failed abandoning audio focus", it) }
        }
        _state.update { it.copy(hasFocus = false) }
    }

    fun release() {
        abandonFocus()
        activeFocusRequest = null
        builtForPauseOnDuck = null
    }

    fun createMediaAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

    /**
     * Evaluates an Android [AudioManager] focus change event against the current
     * [AudioFocusPolicy] and updates state / emits [AudioFocusCommand]s.
     */
    internal fun handleFocusChange(focusChange: Int) {
        val snapshot = _state.value
        val policy = snapshot.policy
        if (!policy.audioFocus) return

        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                _state.update { it.copy(hasFocus = false, isDucked = false) }
                if (!policy.audioFocusStopOnOtherSession && !policy.permanentAudioFocusChange) {
                    return
                }
                val wasPlaying = isPlaybackActive
                val canRestart = wasPlaying &&
                    policy.audioFocusRestartOnGain &&
                    !policy.permanentAudioFocusChange
                _state.update {
                    it.copy(
                        pausedByFocusLoss = canRestart,
                        pausedByTransientLoss = false,
                        pausedByDuck = false,
                    )
                }
                if (wasPlaying) {
                    isPlaybackActive = false
                    val cmd = if (policy.permanentAudioFocusChange) {
                        AudioFocusCommand.Stop
                    } else {
                        AudioFocusCommand.Pause
                    }
                    emitCommand(cmd)
                }
                if (policy.permanentAudioFocusChange) {
                    abandonFocus()
                }
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val wasPlaying = isPlaybackActive || snapshot.pausedByDuck
                _state.update {
                    it.copy(
                        hasFocus = false,
                        isDucked = false,
                        pausedByTransientLoss = wasPlaying,
                        pausedByDuck = false,
                    )
                }
                if (isPlaybackActive) {
                    isPlaybackActive = false
                    emitCommand(AudioFocusCommand.Pause)
                }
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (policy.pauseOnDuck) {
                    val wasPlaying = isPlaybackActive
                    _state.update {
                        it.copy(
                            isDucked = false,
                            pausedByDuck = wasPlaying,
                        )
                    }
                    if (wasPlaying) {
                        isPlaybackActive = false
                        emitCommand(AudioFocusCommand.Pause)
                    }
                } else {
                    _state.update { it.copy(isDucked = true) }
                    emitCommand(AudioFocusCommand.Duck(DUCK_VOLUME_MULTIPLIER))
                }
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                val shouldRestoreDuck = snapshot.isDucked
                val shouldResume = when {
                    snapshot.pausedByDuck -> policy.audioFocusRestartOnGain || policy.resumeAfterCall
                    snapshot.pausedByTransientLoss -> policy.resumeAfterCall
                    snapshot.pausedByFocusLoss -> policy.audioFocusRestartOnGain && !policy.permanentAudioFocusChange
                    else -> false
                }
                _state.update {
                    it.copy(
                        hasFocus = true,
                        isDucked = false,
                        pausedByFocusLoss = false,
                        pausedByTransientLoss = false,
                        pausedByDuck = false,
                    )
                }
                if (shouldRestoreDuck) {
                    emitCommand(AudioFocusCommand.RestoreVolume)
                }
                if (shouldResume) {
                    isPlaybackActive = true
                    emitCommand(AudioFocusCommand.Resume)
                }
            }
        }
    }

    private fun requestFocusInternal(policy: AudioFocusPolicy): Boolean {
        val req = getOrBuildFocusRequest(policy.pauseOnDuck)
        val result = runCatching { audioManager.requestAudioFocus(req) }
            .onFailure { Log.w(TAG, "requestAudioFocus failed", it) }
            .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        val granted = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        _state.update { it.copy(hasFocus = granted) }
        return granted
    }

    private fun getOrBuildFocusRequest(pauseOnDuck: Boolean): AudioFocusRequest {
        val existing = activeFocusRequest
        if (existing != null && builtForPauseOnDuck == pauseOnDuck) {
            return existing
        }
        return AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(createMediaAudioAttributes())
            .setAcceptsDelayedFocusGain(true)
            .setWillPauseWhenDucked(pauseOnDuck)
            .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
            .build()
            .also {
                activeFocusRequest = it
                builtForPauseOnDuck = pauseOnDuck
            }
    }

    private fun emitCommand(command: AudioFocusCommand) {
        _commands.tryEmit(command)
        listener?.onAudioFocusCommand(command)
    }

    companion object {
        private const val TAG = "AudioFocusManager"
        private const val DUCK_VOLUME_MULTIPLIER = 0.25f
    }
}
