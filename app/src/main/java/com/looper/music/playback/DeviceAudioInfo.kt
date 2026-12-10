package com.looper.music.playback

import android.content.Context
import com.looper.music.platform.AudioOutputInfo
import com.looper.music.platform.AudioSystemInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The kind of output device music is playing through.
 * Mirrors `OutputDeviceKind` from `device_audio_info.dart`.
 */
enum class OutputDeviceKind(val wireName: String) {
    Speaker("speaker"),
    Wired("wired"),
    Bluetooth("bluetooth"),
    Usb("usb"),
    Hdmi("hdmi"),
    HearingAid("hearingAid"),
    Dock("dock");

    companion object {
        fun fromWireName(name: String?): OutputDeviceKind =
            entries.firstOrNull { it.wireName == name } ?: Speaker
    }
}

data class OutputDeviceInfo(
    val name: String? = null,
    val kind: OutputDeviceKind,
    val sampleRates: List<Int> = emptyList(),
    val maxChannels: Int = 0,
    val maxBits: Int = 0,
    val supportsFloat: Boolean = false,
    val bitPerfect: Boolean = false,
    val bluetoothCodec: String? = null,
)

/**
 * Phone and output-device audio facts backed by [AudioOutputInfo].
 * Mirrors `DeviceAudioInfo` from `device_audio_info.dart`.
 */
data class DeviceAudioInfo(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val nativeSampleRate: Int? = null,
    val framesPerBuffer: Int? = null,
    val lowLatency: Boolean = false,
    val proAudio: Boolean = false,
    val spatialAvailable: Boolean? = null,
    val spatialEnabled: Boolean? = null,
    val device: OutputDeviceInfo? = null,
) {
    /** Mixer buffer length in milliseconds, when both parts are known. */
    val bufferMs: Double?
        get() {
            val rate = nativeSampleRate ?: return null
            val frames = framesPerBuffer ?: return null
            if (rate <= 0) return null
            return frames * 1000.0 / rate
        }

    companion object {
        @Volatile
        var cached: DeviceAudioInfo? = null
            private set

        suspend fun fetch(context: Context): DeviceAudioInfo? = withContext(Dispatchers.IO) {
            runCatching {
                val sys = AudioOutputInfo.collect(context)
                fromSystemInfo(sys).also { cached = it }
            }.getOrNull()
        }

        fun fromSystemInfo(sys: AudioSystemInfo): DeviceAudioInfo = DeviceAudioInfo(
            manufacturer = sys.manufacturer,
            model = sys.model,
            androidVersion = sys.androidVersion,
            sdkInt = sys.sdkInt,
            nativeSampleRate = sys.nativeSampleRate,
            framesPerBuffer = sys.framesPerBuffer,
            lowLatency = sys.lowLatency,
            proAudio = sys.proAudio,
            spatialAvailable = sys.spatialAvailable,
            spatialEnabled = sys.spatialEnabled,
            device = sys.activeDevice?.let { dev ->
                OutputDeviceInfo(
                    name = dev.name,
                    kind = OutputDeviceKind.fromWireName(dev.kind),
                    sampleRates = dev.sampleRates.sorted(),
                    maxChannels = dev.maxChannels,
                    maxBits = dev.maxBits,
                    supportsFloat = dev.supportsFloat,
                    bitPerfect = dev.bitPerfect,
                    bluetoothCodec = dev.bluetoothCodec,
                )
            },
        )
    }
}
