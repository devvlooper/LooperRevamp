# 06 — Equalizer (48-Slot DSP, AutoEQ, Graph) & Crossmix Engine

> **Parity Status**: `Partial / Missing` (`EqualizerEngine.kt` applies 18-band PreEQ + 1-band MBC + Limiter on `DynamicsProcessing`, but slots 19–45 [Crossfeed, Loudnorm, Stereo Width, Pitch/Tempo, Speech, Lo-Fi, Reverb, Surround, Mono] are unused, EQ state is not persisted, `EqualizerScreen` lacks the 3-curve bezier graph & DSP cards, and **Crossmix** is completely missing).

---

## 1. Source → Target File Mapping

| `looper_music` (Flutter) | `LooperKotlin` (Current) | `LooperKotlin` (Target) |
| --- | --- | --- |
| `lib/core/services/audio/audio_dsp.dart` + `audio_normalization.dart` + `bit_perfect_manager.dart` | `playback/dsp/EqualizerEngine.kt` | `playback/dsp/EqualizerEngine.kt` (full 48-slot + `LooperAudioProcessor`), `AudioNormalization.kt`, `BitPerfectManager.kt` |
| `lib/features/playback/data/auto_eq_service.dart` + `equalizer_notifier.dart` + `equalizer_state.dart` | `EqualizerEngine.kt` (`AutoEqRepository`), `MainViewModel._dspConfig` (in-memory) | `playback/dsp/AutoEqRepository.kt` (speaker bypass + per-device auto-switch `speaker/wired/bt/usb`), `CustomEqPresets`, DataStore + per-song Room persistence |
| `lib/ui/android/player/equalizer/*` (13 files) | `ui/screens/EqualizerScreen.kt` | `ui/equalizer/EqualizerScreen.kt`, `InteractiveEqualizerGraph.kt`, `EqualizerCurveMath.kt`, `EqualizerSliderTrack.kt`, `PresetChips.kt`, `DspCard.kt`, `HeadphoneCorrectionCard.kt`, `CustomFilterInput.kt`, `AudioCapabilitiesSheet.kt`, `EqualizerModeDialog.kt` |
| `lib/features/playback/data/crossmix/*` + `transition_director.dart` + `volume_fader.dart` | *(None)* | `playback/crossmix/CrossmixSettings.kt`, `CueAnalyzer.kt`, `BeatTracker.kt`, `TransitionPlanner.kt`, `TransitionDirector.kt`, `VolumeFader.kt` |

---

## 2. Full 48-Slot DSP Pipeline (`playback/dsp/`)

### 2.1 Complete 48-Slot Array Contract (100% Parity with `AppDefaults`)
| Slots | Effect | Range / Default | Android Engine Mapping |
| --- | --- | --- | --- |
| `0..17` | 18-Band Peaking EQ (`65 Hz..20 kHz`) | `-20..+20 dB`, `0.0` | `DynamicsProcessing` PreEQ 18 bands + AutoEQ combined sum |
| `18` | Preamp | `-12..+12 dB`, `0.0` | `DynamicsProcessing` InputGain + Limiter ceiling `-0.5 dBFS` (`0.944f`) |
| `19, 20` | Silence Trim toggle / threshold | `0/1`, `-60..-30 dB (-50)` | ExoPlayer `SilenceSkippingAudioProcessor` / custom PCM gate |
| `21, 22` | Crossfeed toggle / strength | `0/1`, `0.0..1.0 (0.2)` | `LooperAudioProcessor` (Bauer stereophonic-to-binaural filter) |
| `23..27` | Compressor toggle / thresh / ratio / attack / release | `-40..0 (-20)`, `1..20 (2)`, `0.01..2000 (20)`, `0.01..9000 (250)` | `DynamicsProcessing` MBC band |
| `28, 29` | Loudnorm toggle / target LUFS | `0/1`, `-70..-5 (-24)` | `LooperAudioProcessor` EBU R128 / sliding-RMS AGC (mutually exclusive w/ ReplayGain) |
| `30, 31` | Stereo Width toggle / factor | `0/1`, `-10..10 (2.5)` | `LooperAudioProcessor` Mid/Side `M=(L+R)/2, S=(L-R)/2 * m` |
| `32, 33, 44` | Bass / Treble shelves / Shelving toggle | `-10..+15 dB`, `0/1 (1.0)` | `DynamicsProcessing` PostEQ low-shelf `100 Hz` & high-shelf `8000 Hz` |
| `34, 35, 45` | Pitch / Tempo / Toggle | `0.5..2.0 (1.0)`, `0.5..3.0 (1.0)`, `0/1 (1.0)` | ExoPlayer `PlaybackParameters(speed = tempo, pitch = pitch)` — **active even when master EQ off** |
| `36, 37` | ReplayGain Mode / Preamp | `0=off,1=track,2=album`, `-20..+20 dB` | `AudioNormalization.kt` track/album tag gain + `onlineLoudnessGain` (`<= 0 dB`) |
| `38..40` | Speech Enhancement / HPF / LPF | `0/1`, `100..300 (150)`, `3000..6000 (4000)` | `LooperAudioProcessor` 2nd-order Butterworth biquad HPF + LPF |
| `41` | Lo-Fi Mode | `0/1` | `LooperAudioProcessor` 8-bit bitcrusher + 4x sample-hold + `3000 Hz` LPF |
| `42` | Studio Room Reverb | `0/1` | `LooperAudioProcessor` multi-tap Schroeder delay (`40|60 ms`, `0.4|0.3` decay) |
| `43` | Virtual Surround | `0/1` | `LooperAudioProcessor` Haas / phase-decorrelated surround widening |

### 2.2 Persistence, AutoEQ & Bit-Perfect Manager
- **Persistence**:
  - Global gains (`48 floats`), `equalizerEnabled`, `equalizerGlobalMode` stored in `SettingsRepository` (`DataStore`) with **500ms debounce** + immediate flush on song change.
  - Per-song overrides stored in `SongEntity.hasCustomEqualizer` + `SongEntity.equalizerGains` (`Room`).
  - `CustomEqPresets`: saved in `AppJsonStore("custom_eq_presets")`; Audio Lab toggles (`monoEnabled`, `autoEqEnabled`, `autoEqBass`, `autoEqTilt`, `autoEqSelectedProfile`) in `AppJsonStore("audio_lab_settings_v1")`.
- **AutoEQ (`AutoEqRepository.kt`)**:
  - Keep 7-day cached `INDEX.md` + per-profile `ParametricEQ.txt` in `AppJsonStore`.
  - Add `autoEqBass` (`105 Hz` low-shelf) and `autoEqTilt` (`1000 Hz` tilt) adjustments.
  - **Speaker Auto-Bypass**: When `AudioOutputInfo` reports internal speaker (`isSpeaker == true`), bypass AutoEQ filters automatically so headphone correction never degrades phone speakers.
  - **Per-Device Auto-Switch (`autoeq_devices_v1`)**: Key devices as `speaker`, `wired`, `bt:<name>`, `usb:<name>`; triggered by `AudioRouteMonitor.onOutputDevicesChanged` (after 800ms settle).
- **`BitPerfectManager.kt`**: Audits all active DSP blockers (EQ bands/preamp/shelving/DSP slots when enabled, plus `mono`, `auto_eq`, `replay_gain`, `speed != 1.0`, `pitch != 1.0`, `crossfade`, `custom_filter` always). Supports 1-tap "Bypass all for Bit-Perfect" saving snapshot to `AppJsonStore("bitperfect_blockers_backup_v1")` for restore.

---

## 3. Equalizer UI (`ui/equalizer/`)

1. **`InteractiveEqualizerGraph.kt` + `EqualizerCurveMath.kt`**:
   - Canvas plot `-20..+20 dB` across log-frequency axis (`65 Hz..20 kHz`) with smooth cubic splines.
   - Renders **3 simultaneous curves**: dashed AutoEQ curve, solid User EQ curve, and thin combined output sum curve.
   - Interactive drag control points with magnetic zero-snap (`|gain| < 0.8 dB -> 0.0 dB` + `TouchHaptics.tick()`).
2. **`EqualizerSliderTrack.kt`**: 18 vertical custom-drawn band sliders with frequency labels (`65..20k`) and live dB badges.
3. **`PresetChips.kt`**: 8 built-in presets (`Flat`, `Bass Booster`, `Treble Booster`, `Vocal Booster`, `Electronic`, `Rock`, `Pop`, `Jazz` — configuring both 18 bands and bass/treble shelving) + user-saved `CustomEqPresets` + "Save Preset" dialog.
4. **`DspCard.kt`**: Interactive expandable cards for all **10 DSP modules** (`DRC`, `LUF`, `XF`, `ST`, `SIL`, `VOX`, `LO`, `REV`, `3D`, `M` Mono) + Pitch & Tempo sliders + Tone Bass/Treble + ReplayGain mode/preamp.
5. **`HeadphoneCorrectionCard.kt`**: AutoEQ search, profile selection, Bass (`-12..+12 dB`) & Tilt (`-1.5..+1.5 dB/oct`) sliders, per-device save badge, and `"Disabled on phone speaker"` banner when `isSpeaker`.
6. **`CustomFilterInput.kt`**, **`AudioCapabilitiesSheet.kt`** (live HAL capabilities), **`EqualizerModeDialog.kt`** (Global vs Per-Song scope).

---

## 4. Dual-Player Crossmix Engine (`playback/crossmix/`)

### 4.1 Architecture (`TransitionDirector.kt`)
Because Media3 `ExoPlayer` plays single streams cleanly with `AudioProcessor`, **dual-player Crossmix** in `LooperPlaybackService` runs **`playerA: ExoPlayer` and `playerB: ExoPlayer`** coordinated by `TransitionDirector`:
- `activePlayer` owns OS `MediaSession` & active `DynamicsProcessing` / `SpectrumProcessor`.
- `idlePlayer` pre-arms incoming track with synchronized DSP config, pitch/rate, and incoming track's own ReplayGain/loudness gain.

### 4.2 Modules
1. **`CrossmixSettings.kt`** (`AppJsonStore("crossmix_settings_v1")`): `crossfadeEnabled = false`, `durationSeconds = 6.0f` (`1..12s`), `smartTransitions = true`, `beatMixing = true`.
2. **`CueAnalyzer.kt`**:
   - Decodes PCM (via `MediaExtractor`/`MediaCodec` for local files; cached per `songId` in `AppJsonStore("crossmix_analysis_v2_<id>")`).
   - Detects `leadInMs` (first frame `>= -45 dB`), `leadOutMs` (last frame `>= -45 dB`), per-second RMS `energyProfile`, `hasFadeOut`, and `adjustTriggerForLyrics()` (`±300ms` safety buffer around active lyric lines).
3. **`BeatTracker.kt`**:
   - Ellis dynamic-programming beat tracker & onset autocorrelation over 10ms hop energy flux (`60..180 BPM`, 120 BPM log-Gaussian prior). Skips beat-matching if `confidence < 0.35`.
4. **`TransitionPlanner.kt`**:
   - `shouldSkipCrossfade()`: skips if disabled, `repeatMode == ONE`, sleep timer on last song, either track `< 45s`, or consecutive same-album tracks (preserves gapless album playback).
   - `planTransition()`: computes `outgoingTriggerOffset`, `incomingStartOffset` (lead-in capped `<= 3s`), `overlapDuration` (`1..12s`), and `TransitionStyle`:
     - Normalizes half/double-time BPM ratios; if ratio in `[0.90, 1.10]` tempo-matches incoming track (`BASS_SWAP` at `200 Hz`), else `FILTER_RIDE` (`350 Hz`), else `EQUAL_POWER` (`cos(t*π/2)` / `sin(t*π/2)`).
5. **`TransitionDirector.kt` & `VolumeFader.kt`**:
   - **Arming** (`remaining <= crossfadeDuration + 9s`): loads incoming track on `idlePlayer`, seeks to `incomingStartOffset`.
   - **Go/No-Go** (`remaining <= crossfadeDuration + 1.2s`): confirms `idlePlayer.duration > 0` and not buffering; cancels arm if stalled.
   - **Execution**: starts `idlePlayer`, runs 16ms coroutine curve for equal-power volume fade, swaps `MediaSession` target player at `0.5` progress, eases beat-matched speed back to `1.0x` in `0.4%` steps per beat, stops `outgoing`.
   - **Skip & Play/Pause Fades**: `VolumeFader` applies `playPauseStopFadeLength` (`150ms` default) on play/pause/stop and `1.5s` fade-out on user skip (double-press within `800ms` skips immediately).

---

## 5. Step-by-Step Checklist
1. Implement `LooperAudioProcessor` (Custom ExoPlayer `AudioProcessor` for Crossfeed, Stereo Width, HPF/LPF Speech, Lo-Fi Bitcrusher, Reverb, Surround, Mono, Loudnorm) and integrate with `EqualizerEngine` + `AudioNormalization` + `BitPerfectManager`.
2. Add DataStore + Room persistence for 48-slot EQ, `CustomEqPresets`, and `autoeq_devices_v1` with speaker auto-bypass.
3. Build `ui/equalizer/` (`InteractiveEqualizerGraph`, `EqualizerSliderTrack`, `PresetChips`, `DspCard`, `HeadphoneCorrectionCard`, `AudioCapabilitiesSheet`, `EqualizerModeDialog`).
4. Build `playback/crossmix/` (`CrossmixSettings`, `CueAnalyzer`, `BeatTracker`, `TransitionPlanner`, `TransitionDirector`, `VolumeFader`) and wire dual `ExoPlayer` instances inside `LooperPlaybackService`.

## 6. Verification Gate
- Dragging any of the 18 EQ bands updates the 3-curve bezier graph in real time, snaps near `0 dB`, and persists across restarts.
- Toggling `LO` (Lo-Fi), `XF` (Crossfeed), `REV` (Reverb), `M` (Mono), Pitch, and Tempo audibly transforms playback immediately.
- Selecting an AutoEQ profile disables automatically on phone speaker and auto-applies when reconnecting Bluetooth/USB headphones.
- Crossmix arms and executes smooth equal-power/beat-matched transitions between queued tracks while staying gapless on consecutive album tracks.
