package com.looper.music.ui.player

/**
 * 1:1 port of `PlayerSpectrum` (`lib/ui/widgets/player/player_spectrum.dart`).
 * Shared spectrum configuration for animated gradient and artwork visualizers.
 */
object PlayerSpectrum {
    const val FFT_SIZE = 1024
    const val BAND_COUNT = 16
    const val OVERLAP_FACTOR = 1
    const val EMIT_INTERVAL_MS = 50L
}
