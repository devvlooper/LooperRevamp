# 04 — Now Playing (14 Layouts), Visualizers, Shaders & Quality Sheet

> **Parity Status**: `Partial` (`PlayerLayouts.kt` merges 14 enum values into 4 simplified composables; AGSL shader has 3 blobs instead of 5; no artwork swipe gestures, no `PlayerStylePicker`, no `LikeCelebration`, no `ArtworkVisualizer`, no `QualityDetailsSheet`, no landscape parity).

---

## 1. Source → Target File Mapping

| `looper_music` (Flutter) | `LooperKotlin` (Current) | `LooperKotlin` (Target) |
| --- | --- | --- |
| `lib/ui/android/player/expanded/android_expanded_player.dart` | `ui/screens/NowPlayingScreen.kt` | `ui/screens/NowPlayingScreen.kt` (classic + fluid motion host + dismiss + tutorial trigger) |
| `lib/ui/android/player/expanded/styled_player_layout.dart` + `studio_player_layout.dart` + `expressive_player_widgets.dart` | `ui/player/PlayerLayouts.kt`, `ExpressiveShapes.kt` | `ui/player/StyledPlayerLayout.kt`, `StudioPlayerLayout.kt`, `ExpressivePlayerLayout.kt`, `PlayerLandscapeLayout.kt`, `PlayerPortraitMetrics.kt` |
| `lib/ui/android/player/expanded/gesture_artwork.dart` + `player_style_picker.dart` | *(None)* | `ui/player/GestureArtwork.kt`, `PlayerStylePickerScreen.kt` |
| `lib/ui/android/player/expanded/favorite_button.dart` + `segmented_utility_row.dart` | Static icon buttons | `ui/player/FavoriteButton.kt` (`LikeCelebrationSlot` + `DislikeRecoil`), `SegmentedUtilityRow.kt`, `ExtrasMenu.kt` |
| `lib/ui/widgets/player/squiggly_slider/*` + `premium_progress_bar.dart` | `M3WavySeekBar` + `ArcProgressSeekBar` | `ui/player/ProgressBars.kt` (`SquigglySlider` 30fps phase + `LineThumbShape`, `ExpressiveSlider`, `M3GappedSeekRow`, `ProgressBarStyle`) |
| `lib/ui/widgets/player/fluid_background.dart` + `player_gradient/*` + `media/shaders/*.frag` | `ui/shaders/LooperShaders.kt` (3-blob) | Upgrade `LooperShaders.kt` to 5-blob `PLAYER_GRADIENT_AGSL` + 4-octave `AMBIENT_NOISE_AGSL` + `GradientAudioEnergy` + `PlayerBackgroundSwitcher` |
| `lib/ui/widgets/player/artwork_visualizer/*` + `player_spectrum.dart` | *(None)* | `ui/player/ArtworkVisualizer.kt` + `playback/dsp/SpectrumProcessor.kt` (Android `Visualizer` / PCM FFT) |
| `lib/ui/widgets/player/quality_badge.dart` + `quality_details_sheet.dart` + `quality_details_widgets.dart` | Static `QualityPill` | `ui/player/QualityBadge.kt` + `QualityDetailsSheet.kt` + `BitPerfectManager` |
| `lib/ui/android/player/expanded/now_playing_song_sheet.dart` + `now_playing_gestures_tutorial_sheet.dart` + `sleep_timer_clock.dart` | Basic `AlertDialog` sleep timer | `ui/player/NowPlayingSongSheet.kt`, `GesturesTutorialSheet.kt`, `SleepTimerClock.kt` |

---

## 2. All 14 `PlayerLayoutStyle` Variants (Portrait & Landscape)

Maintain canonical scaling: `PlayerPortraitMetrics` (`referenceWidth = 411.43f`, `referenceHeight = 891.43f`, `scale = min(w/411.43, h/891.43).coerceIn(1f, 1.6f)`, `maxLayoutWidth = 480.dp`) and `PlayerLandscapeMetrics` (`compact = h < 640`, `artWidthFraction = 0.42f`, `maxArtSize = 640.dp`, `maxControlsWidth = 520.dp`).

### 2.1 Distinct Layout Specifications
1. **`CLASSIC`**: Standard vertical stack with `ImmersiveHeroArt` (optional blurred/animated ambient background), `PlayerLyricLine` (cube/slide/fade inline preview), `ProgressBarStyle` (Classic, Squiggly, Expressive, etc.), Play/Pause + Skip + `SegmentedUtilityRow` (4 equal-width glass pills: Shuffle, Repeat, Next Up, Lyrics), `QualityBadge`.
2. **`STUDIO`** *(alias `linear`)*: Minimalist fullscreen deck (`_StudioMode { PLAYER, LYRICS, QUEUE }`): 3-second idle auto-hide (`_clean`) hiding OS nav/status bars via `SystemUiController`, bottom-anchored controls, native `AudioManager.STREAM_MUSIC` volume slider with `TouchHaptics.detent`, inline `_StudioQueue`, `_StudioMenu`.
3. **`VISTA`**: Studio-derived glass aesthetic with `_VistaBackground` (top-left/bottom-30% average tones + sigma 30 blurred art crop `(0.219, 0.662, 0.783, 0.894)`), floating frosted transport/seek card at bottom.
4. **`IMMERSIVE`**: Full-bleed edge-to-edge top art fading cleanly via vertical `ShaderMask` (`BlendMode.dstIn`) over `Vista` controls.
5. **`ARC`**: Arch/rounded-top artwork (`ArchArtShape`) paired with curved `_ArcSeekBar` hugging the bottom curve of the arch (and `_LandscapeArcSeekBar` in landscape).
6. **`CARD`**: Floating `346.7.dp x 351.dp` artwork card (`top: 68.dp`, `5.dp` radius, deep `(0, 40.dp)` `35.dp`-blur shadow), auto-shrinking `_BigTitle` (`42sp -> 24sp` to avoid mid-word wraps), `_ExtrasToggle` (`chevron_button.svg` / `close_button.svg`), and `_ExtrasMenu` (dims backdrop 80% black + staggers 6 circular action buttons at offsets `[50, 99, 148, 197, 246, 295]`: Repeat, Shuffle, Lyrics [tap=inline, long-press=screen], Player Style, Gesture Tips, Song Menu).
7. **`DISC`**: Vinyl circular `ClipOval` artwork (`0.88x` scale + `white 14%` border in landscape; subtle rotation while playing) + Styled controls + `_ExtrasMenu`.
8. **`ASYMMETRIC`**: Editorial asymmetric corner-cropped artwork (top-left/bottom-right `40.dp` radius) + Styled controls + `_ExtrasMenu`.
9. **`FULLBLEED`**: Borderless edge-to-edge artwork fading horizontally & vertically into background via dual `ShaderMask` + Styled controls + `_ExtrasMenu`.
10. **`CAPSULE`**: Tall pill-shaped `102.dp * artScale` radius artwork respecting `playerArtScale` (`0.70f..1.15f`) + Styled controls + `_ExtrasMenu`.
11. **`M3WAVY`**: Expressive `expressiveShapeForSong` artwork (`0.70..1.15` scale), `M3WavySeekRow` (`showEndDot = true`), morphing capsule Play button (`128x88.dp`, `28.dp` playing / `44.dp` paused radius) between `72.dp` circular skips + 4 utility pills.
12. **`M3SCALLOP`**: 7-lobe `ScallopEdgeShape` art, `M3GappedSeekRow` (`barHeight = 18.dp`, `thumbHeight = 40.dp`, `showStopDot = true`), segmented Prev/Play/Next pills (`14.dp` vs `40.dp` Play radius), inline lyrics `AnimatedContent`.
13. **`M3CLOVER`**: `CounterSpinningCloverArt` (24s spin + inner counter-spin while playing), `M3GappedSeekRow`, unified pill transport dock (`Shuffle + Prev + Play + Next + Repeat`).
14. **`M3BURST`**: Top `QualityBadge` + chevron, `290.dp * artScale` `BurstArtShape` + 3-cell `AudioSpecStrip` (`Format | Bit Depth / Bitrate | Sample Rate`) collapsing smoothly into a `56.dp` thumb beside title when inline lyrics are toggled on, `M3WavySeekRow`, and 14s rotating 12-point `SpinningBurstPlayButton`.

---

## 3. Gestures, Style Picker & Celebration Animations

### 3.1 `GestureArtwork` (`ui/player/GestureArtwork.kt`)
- **Play/Pause Inset**: `0.dp` playing, `2.dp` paused spring scale.
- **Horizontal Track Swipe**:
  - Uses horizontal pointer recognizer that rejects vertical drags (`> 6px`).
  - Commits `skipNext()` / `skipPrevious()` when `dragOffset + velocity * 0.15f >= width * 0.30f`; applies `rubberBand` (`0.18 * width`) at queue edges; blurs (`0..10f` sigma) and scales (`1.0 -> 0.95f`) outgoing art while sliding incoming neighbor cover in (precache `queue[index - 1]` and `queue[index + 1]` in Coil).
- **Double-Tap Left/Right Half**: Seeks `-10s` / `+10s` with `650ms` fading rewind/forward overlay indicator.
- **Single Tap**: Opens `AndroidLyricsScreen` (or toggles lyrics per layout).
- **Long Press (`500ms`)**: Opens `SongOptionsBottomSheet` (and shows `HoldForPlayerStyles` hint).
- **Extended Hold (`3000ms` total)**: Opens **`PlayerStylePickerScreen`** — horizontal `HorizontalPager` (`270/402` card fraction portrait, `0.62f` landscape) over `SheetBackdrop` previewing all 13 user-selectable styles live with current track artwork.

### 3.2 `FavoriteButton` & `LikeCelebrationSlot` (`ui/player/FavoriteButton.kt`)
- When `settings.likeCelebrationAnimation == true`:
  - **Like**: Launches root overlay (`1320ms`):
    - `0..340ms`: heart lifts along quadratic bezier to `(width/2, height*0.36)` leaving 5-dot stardust trail (`TouchHaptics.heartbeat()`).
    - `340..860ms`: center bounce + `2π` spin + radial bloom + 3 harmonic 6-lobe wavy shockwave rings + 14 orbiting mini-stars (`TouchHaptics.success()` at `340ms`, `tick()` at `540ms`).
    - `860..1320ms`: return bezier to button + magnetic dock ripple (`TouchHaptics.snap()` at `1240ms`).
  - **Unlike**: `DislikeRecoil` (`400ms`) with 6 burst shards + shrinking 5-lobe ring.
- When disabled: `56.dp` `PremiumSection` + 12-particle `LikedGlow` (`1000ms`).

### 3.3 `ProgressBars.kt` & `SleepTimerClock.kt`
- **`SquigglySlider`**: ~30fps phase ticker (`33ms`) driving sine wave `sin(x / wavelength + phase * 2π) * amplitude * easeFactor`, tapering amplitude at start/end over `3 * wavelength`, supporting `thumbGap`, `secondaryTrackValue` (buffer), and `LineThumbShape` (`8x32.dp` pill). Respects `disableSquiggle` and `ProgressBarStyle`.
- **`ExpressiveSlider`**: Suppresses wave for first 12%, ramps 12%–18%.
- **`SleepTimerClock`**: Circular countdown ring starting at `-90°` clockwise with remaining MM:SS / songs badge; opens `SleepTimerSheetContent` (presets `15/30/45/60m`, `"End of current song"` / N songs, custom duration wheel, cancel).

---

## 4. Shaders, Backgrounds & `ArtworkVisualizer`

### 4.1 Upgrade `LooperShaders.kt` to Exact Parity (API 33+ AGSL + <33 Canvas Fallback)
1. **`PLAYER_GRADIENT_AGSL`** (port `media/shaders/player_gradient.frag` directly):
   - Expand from 3 blobs to **5 animated elliptical blobs** (`uBlob0..uBlob4`: `posRot`, `invR`, `color`), `uDarkness`, `uBaseTop`, `uBaseBottom`, quadratic falloff `(1.0 - d2)^2`, and Jorge Jimenez Interleaved Gradient Noise (`ign`) triangular dither (`* 0.015`).
   - Drive blob drift & scale at 30fps using `GradientAudioEnergy` (attack `0.28s`, release `0.90s`, avg `3.0s` over bass `<180Hz`, mid `<2500Hz`, high `>=2500Hz`).
   - Canvas `<33` fallback: draw 5 radial gradient ellipses in Compose `Canvas`.
2. **`AMBIENT_NOISE_AGSL`** (port `media/shaders/ambient_noise.frag` directly):
   - 4-octave `fbm`, diagonal domain rotation `mat2(0.866, -0.5, 0.5, 0.866)`, flow advection `uTime * 0.028`, Gaussian-weighted 6-stop `ramp()` (`sigma = 0.85`), `1.18` luma saturation boost, 14fps stepped hash grain (`uGrain = 0.028`).
3. **`PlayerBackgroundSwitcher`**: `900ms` crossfade holding outgoing layer opaque while incoming fades in; honors `playerDynamicBackground`, `enablePlayerGradient`, `animatePlayerGradient`, `cardBlackBackground`, `cardAccentBackground`, `musicDarkness (0.39f)`, `playerBlurIntensity (18f)`.

### 4.2 `ArtworkVisualizer` (`ui/player/ArtworkVisualizer.kt` & `SpectrumProcessor.kt`)
- **Audio Feed (`SpectrumProcessor.kt`)**:
  - Attach `android.media.audiofx.Visualizer` to ExoPlayer's `audioSessionId` (when `RECORD_AUDIO` granted or via ExoPlayer custom `AudioProcessor` teeing PCM directly — **prefer ExoPlayer `AudioProcessor` PCM tap** so NO `RECORD_AUDIO` mic permission is ever needed!).
  - Compute 2048-pt FFT -> 16 log-spaced bands (`40Hz..16kHz`), adaptive floor/peak normalization (`peakDecayTau = 4s`, `floorRiseTau = 3s`, `minRange = 0.12`, `absoluteShare = 0.35`), attack `0.025s`, release `0.15s`, bass onset `beat` (`decayTau = 0.25s`), buffered by `syncMs (0..600ms)` delay queue, painted at 30fps.
- **5 Visualizer Modes (`ArtworkVisualizerType`)** + `Intensity` (`subtle 0.6`, `normal 1.0`, `strong 1.5`) + `Colors` (`artwork`, `theme`, `white`):
  - `AURA`: 2 orbiting blurred rounded-rect halos around art.
  - `RING`: 72 perimeter normal-aligned strokes rotating slowly (bass bottom, highs top).
  - `WAVE`: 2 smoothed quadratic-bezier wave layers + crest highlight mirrored around center.
  - `BARS`: 28 mirrored rounded vertical bars over bottom gradient shade.
  - `BREATHING`: `graphicsLayer` scale `1f + gain * (0.028f * beat + 0.008f * bass)`.

---

## 5. `QualityBadge` & `QualityDetailsSheet`

- **`QualityBadge`**: `QualityTier { DSD, HI_RES, LOSSLESS, HIGH, STANDARD }` (`HI_RES`: lossless `>= 24-bit` or `> 48 kHz`; `HIGH`: Opus `>= 128 kbps` or lossy `>= 192 kbps`). Colors: `DSD`/`HI_RES = #F5C451`, `LOSSLESS = #B9D7EA`, `HIGH = primary`. Draws `QualityRibbonIcon` (3 sine strokes). Configurable via `qualityBadgeLook/Icon/Colors/Separator/Shape/Layout/Fields`.
- **Interactive `QualityDetailsSheet`**:
  - Runs `AudioHeaderAnalyzer` + `AudioOutputInfo.collect()` + `BitPerfectManager` blocker evaluation + active ExoPlayer format probe, polling every `2.5s` while open.
  - Horizontal carousel of 6 `_InfoCard`s: **Format** (codec/bits/rate/integrity), **Decoder** (ExoPlayer codec/buffer), **Output** (route sample rate/bits/channels), **Device** (USB/BT/LDAC/Spatializer/Bit-perfect), **DSP** (active blockers + 1-tap "Bypass all for Bit-Perfect" with restore snapshot), **Phone** (device HAL capabilities).
  - Includes source switcher (`Play From`: Local Twin vs YouTube vs External Sources).

---

## 6. Step-by-Step Checklist
1. Split `PlayerLayouts.kt` into dedicated files (`StyledPlayerLayout.kt`, `StudioPlayerLayout.kt`, `ExpressivePlayerLayout.kt`, `PlayerLandscapeLayout.kt`) implementing distinct UI for all **14 `PlayerLayoutStyle`s** in Portrait & Landscape.
2. Implement `GestureArtwork.kt` (swipe skip + neighbor precache, double-tap ±10s, long press, 3s hold) and `PlayerStylePickerScreen.kt`.
3. Implement `FavoriteButton.kt` (`LikeCelebrationSlot`), `SegmentedUtilityRow.kt`, `ExtrasMenu.kt`, `SquigglySlider`, `SleepTimerClock.kt`, `NowPlayingSongSheet.kt`, and `GesturesTutorialSheet.kt`.
4. Upgrade `LooperShaders.kt` to 5-blob `PLAYER_GRADIENT_AGSL` + `AMBIENT_NOISE_AGSL` + `GradientAudioEnergy` + `PlayerBackgroundSwitcher`.
5. Implement ExoPlayer PCM `SpectrumProcessor` + `ArtworkVisualizer` (5 modes).
6. Implement `QualityBadge` customization + interactive `QualityDetailsSheet` + `BitPerfectManager`.

## 7. Verification Gate
- Every `PlayerLayoutStyle` (all 14) renders distinctly in both portrait and landscape and switches live from `PlayerStylePickerScreen`.
- Artwork horizontal swipe skips songs cleanly; double-tap seeks ±10s; Like button triggers bezier flight & haptics.
- `ArtworkVisualizer` reacts in real time to music PCM without requiring `RECORD_AUDIO` permission.
- Tapping `QualityBadge` opens the 6-card `QualityDetailsSheet` showing live DAC/BT codec/bit-perfect status.
