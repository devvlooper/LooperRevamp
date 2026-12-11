package com.looper.music.playback.dsp

/**
 * 1:1 port of `AudioServiceDsp` (`lib/core/services/audio/audio_dsp.dart`).
 * Facade for applying DSP parameters to the active audio processor.
 */
object AudioServiceDsp {
    fun applyConfig(processor: LooperAudioProcessor, config: DspConfig, monoEnabled: Boolean = false) {
        processor.updateParams(ProcessorDspParams.fromDspConfig(config, monoEnabled))
    }
}
