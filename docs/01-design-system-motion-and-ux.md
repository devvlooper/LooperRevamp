# 01 — Design System, Motion Physics, Assets & Haptics

> **Parity Status**: `Partial` (`AppTokens.kt`, `AppFonts.kt`, `LooperTheme.kt`, `TouchHaptics.kt` exist; motion physics, SVG icon loading, Lottie/GIF assets, HCT vibrancy slider/persistence, and blur backdrop snapshots are missing).  
> **Android Scope**: Pure Jetpack Compose + AndroidX `Palette` / Material Color Utilities + `coil-svg` + `lottie-compose` + `VibrationEffect`.

---

## 1. Source → Target File Mapping

| `looper_music` (Flutter) | `LooperKotlin` (Current) | `LooperKotlin` (Target) |
| --- | --- | --- |
| `lib/core/theme/app_tokens.dart` | `core/theme/AppTokens.kt` | Expand `AppTokens.kt` with full `AppColors`, `AppDurations`, `AppCurves`/`AppSprings`, `AppMotion` |
| `lib/core/theme/app_fonts.dart` | `core/theme/AppFonts.kt` | Load all weights for 12 families + `StackSansHeadline` + `NotoSansDevanagari` + `-2%` letter spacing + `settingsTextStyle()` + `homeDisplayStyle()` |
| `lib/core/theme/app_icons.dart` | *(Material Icons only)* | `core/theme/AppIcons.kt` (SVG asset registry mapping `assets/icons/android/*.svg` + active variants) |
| `lib/core/theme/app_assets.dart` | *(Unused files in `assets/`)* | `core/theme/AppAssets.kt` (avatars, animations, about images, logo mark) |
| `lib/core/theme/theme_provider.dart` + `lib/core/utils/artwork_colors.dart` | `core/theme/LooperTheme.kt` | Upgrade `ArtworkColorExtractor` (URL + file bitmap decoding, HCT tone/chroma boost, LRU-48 cache, 450ms debounce) |
| `lib/core/motion/rubber_band.dart` + `looper_scroll_physics.dart` | *(None)* | `core/motion/LooperOverscroll.kt` (Compose `OverscrollFactory` / nested scroll 12% rubber-band stretch) |
| `lib/core/motion/list_wave.dart` | *(None)* | `core/motion/ListWave.kt` (1000ms diagonal entrance wave modifier) |
| `lib/core/motion/reorder_lift.dart` | *(None)* | `core/motion/ReorderLift.kt` (1.02x scale + 8dp shadow + tile radius drag modifier) |
| `lib/core/motion/scroll_stage.dart` + `scroll_settler.dart` + `pause_when_offscreen.dart` | *(None)* | `core/motion/ScrollStage.kt` (scroll parallax/scale fade + `ScrollSettler` fling idle gate) |
| `lib/core/motion/app_routes.dart` | *(Manual `SubRoute` switch)* | `core/motion/AppRoutes.kt` (Compose Navigation `drillRoute`, `riseRoute`, `showTaskDialog` transitions + reduced motion) |
| `lib/core/services/haptics/app_haptics.dart` + `haptic_snack_bar.dart` | `platform/TouchHaptics.kt` | Expand `TouchHaptics.kt` with all 12 named patterns + `HapticStrength` scale `[1.0, 1.6, 2.3]` + synced `SnackbarHost` helper |

---

## 2. Design Tokens & Color Architecture

### 2.1 Radii, Spacing, and Durations (`AppTokens.kt`)
Maintain exact parity with `app_tokens.dart`:
- **`AppRadius`**:
  - Scale: `xxs = 2.dp`, `xs = 4.dp`, `sm = 6.dp`, `md = 8.dp`, `ml = 10.dp`, `lg = 12.dp`, `xl = 16.dp`, `xxl = 20.dp`, `xxxl = 24.dp`, `x4l = 28.dp`, `x5l = 32.dp`, `x6l = 36.dp`, `x7l = 40.dp`, `full = 999.dp`.
  - Semantic roles: `sheet = 28.dp`, `dialog = 28.dp`, `card = 16.dp`, `tile = 12.dp`, `chip = 8.dp`, `pill = 999.dp`.
- **`AppSpacing`**: `s2..s24` (every integer step needed, especially `2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22, 24`), `s28`, `s30`, `s32`, `s36`, `s40`.
- **`AppDurations`**:
  - `short1 = 50`, `short2 = 100`, `short3 = 150`, `short4 = 200`
  - `medium1 = 250`, `medium2 = 300`, `medium3 = 350`, `medium4 = 400`
  - `long1 = 450`, `long2 = 500`, `long3 = 550`, `long4 = 600`
  - `extraLong1 = 700`, `extraLong2 = 800`, `extraLong3 = 900`, `extraLong4 = 1000`
- **`AppCurves` (Compose `CubicBezierEasing`)**:
  - `standard = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)` (`easeOutCubic`)
  - `exit = CubicBezierEasing(0.32f, 0f, 0.67f, 0f)` (`easeInCubic`)
  - `emphasized = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)`
  - `emphasizedExit = CubicBezierEasing(0.68f, 0f, 0.77f, 0f)`
  - `drawer = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)`
  - `drawerExit = CubicBezierEasing(1f, 0f, 0.68f, 0.28f)`
  - `overshoot = OvershootInterpolator` / `CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)`

### 2.2 Complete `AppColors` Palette
Ensure `AppTokens.kt` exports every constant used by `looper_music`:
- **Accents**: `Lime = Color(0xFFC0E200)`, `Sand = Color(0xFFF1D9AE)`, `Gold = Color(0xFFF5C469)`, `GoldMuted = Color(0xFFD9B97F)`, `GoldPale = Color(0xFFF7EAA6)`, `Amber = Color(0xFFFFD54F)`, `Green = Color(0xFF41C25E)`, `Red = Color(0xFFFF5252)`, `Purple30 = Color(0x4D973BB3)`, `PinkGlow = Color(0x05FFAAAA)`.
- **Surfaces**: `Black05 = Color(0xFF050403)`, `Grey08 = Color(0xFF080808)`, `Grey0A = Color(0xFF0A0A0A)`, `Grey0D = Color(0xFF0D0D0D)`, `Warm0F = Color(0xFF0F0F0C)`, `Grey10 = Color(0xFF101010)`, `Warm11 = Color(0xFF11110E)`, `Grey11 = Color(0xFF111111)`, `Grey14`..`Grey2A`, `Grey38`..`Grey88`, `GreyD9 = Color(0xFFD9D9D9)`, `GreyE9 = Color(0xFFE9E9E9)`.
- **Overlays**: `WhiteClear`, `White5`..`White12`, `White50`, `White72`, `Black20`, `Black35`.

### 2.3 OLED Surface, Dynamic Theming & HCT Vibrancy
1. **Surface Rules**:
   - `darkTheme == true` (default): `background = Color.Black`, `surface = Color.Black`, `surfaceContainer = AppColors.Grey0A`.
   - `darkTheme == false` (Warm Dark mode, NOT light mode): `background = AppColors.Warm11`, `surface = AppColors.Warm11`, `surfaceContainer = AppColors.Grey1E`.
2. **Artwork Color Extraction (`ArtworkColorExtractor`)**:
   - Fix `LooperKotlin` bug: support BOTH local file paths AND `https://` artwork URLs (resolve through Coil disk cache / `ImageLoader.execute()` before running `Palette` or HCT quantizer).
   - Downscale bitmap to `112x112`, cache up to `48` entries in `LruCache<String, ArtworkThemePalette>`.
   - Implement HCT-equivalent readability & vibrancy:
     - `readableOnDark(minTone = 58f)`: convert RGB to HSL/Lab/HCT, lift lightness/tone above `58` without desaturating chroma.
     - `applyVibrancy(color, t)`: interpolate saturation/chroma toward max displayable chroma at constant tone (memoized by `(argb, t)`).
   - Debounce track-change theme updates by **`450ms`** (`delay(450)` via `collectLatest` on `currentSong?.artPath`) so color transitions land in one clean pass after artwork swipe/expand motion.

---

## 3. Typography & Assets (`AppFonts.kt`, `AppIcons.kt`, `AppAssets.kt`)

### 3.1 Font System (`AppFonts.kt`)
1. **Selectable Families (8 primary + 4 special)**:
   - User-selectable list: `Jost`, `Stack Sans Text`, `DM Sans` (default), `Poppins`, `Space Grotesk`, `Plus Jakarta Sans`, `Sora`, `Google Sans`.
   - Special families bundled in `assets/fonts/`: `Stack Sans Headline` (variable), `Noto Sans Devanagari` (fallback), `Playfair Display` (editorial/poster lyrics), `JetBrains Mono` (audio lab/timestamps/monospaced stats).
2. **Load ALL Bundled Weights**:
   - Map `FontWeight.Thin (100)` through `FontWeight.Black (900)` from `app/src/main/assets/fonts/` for `Jost`, `Poppins`, `DM Sans`, `Sora`, `Plus Jakarta Sans`, `Space Grotesk`, `Google Sans`, `Stack Sans Text`, `Noto Sans Devanagari`.
   - Apply `customFontWeightDelta` (`-2..+2` steps clamped to `[100, 900]`) and `letterSpacing = fontSize * (letterSpacingPercent / 100f)` (default `-2.0%`).
   - Provide `AppFonts.settingsTextStyle()` (locked to `DM Sans`, delta `0`, `0` letter spacing) and `AppFonts.homeDisplayStyle()` (locked to `Stack Sans Text`, delta `0`) so settings & home hero titles remain crisp regardless of experimental user font choices.

### 3.2 SVG Icon & Asset Registry (`AppIcons.kt`, `AppAssets.kt`)
- Wire `coil-svg` (already in `app/build.gradle.kts`) with a shared singleton `ImageLoader` supporting SVG + animated GIF (`GifDecoder` / `ImageDecoderDecoder` on API 29+).
- **`AppIcons.kt`**: Map all `assets/icons/android/*.svg` (tabs: `home`, `songs`, `library`, `search`, `settings` + `*_active.svg`; transport: `play`, `pause`, `next`, `mini_next`, `previous`, `shuffle`, `shuffle_home`, `repeat_off`, `repeat_all`, `repeat_one`, `queue`, `lyrics`; common: `heart`, `more`, `back`, `close`) + `assets/icons/library/*.svg`, `assets/icons/player_styles/*.svg`, `assets/icons/settings/*.svg`, `assets/icons/social/*.svg`, `assets/icons/app/*.svg`.
- **Standard Icon Sizes**: `navbarIcon = 19.dp`, `miniPlayerIcon = 20.dp`, `expandedPlayerMainControl = 28.dp`, `expandedPlayerSecondaryControl = 16.dp`, `moreButtonSize = 24.dp`, `headerIcon = 12.dp`.
- **`AppAssets.kt`**: Expose `assets/animations/loading.json` (Lottie), `assets/animations/playing.gif`, `assets/avatars/*.svg` (10 avatars, default `looper_mark.svg`, `logo_full.svg` offline vs `logo_full_music.svg` online, dynamic `#C0E200` / `#FFFFFF` SVG fill tinting when `avatarDynamicColor` is enabled), `assets/images/about/*`.

---

## 4. Motion Physics, Blur & Haptics

### 4.1 Rubber-Band Scroll Physics (`LooperOverscroll.kt`)
- Implement exact iOS/Mochy rubber-band curve:
  ```kotlin
  fun rubberBand(x: Float, dimension: Float, c: Float = 0.55f): Float =
      if (x <= 0f || dimension <= 0f) 0f else (x * dimension * c) / (dimension + c * x)
  ```
- Implement a custom Compose `OverscrollEffect` (`LooperOverscrollEffect`) with `maxStretchFraction = 0.12f` (12% of viewport height/width), translating/stretching content on drag and settling with spring physics (`stiffness = 380f`, `dampingRatio = 0.92f`) while disabling default Android `StretchOverscrollEffect` glow/stretch.

### 4.2 List & Navigation Motion
- **`ListWave.kt`**: `Modifier.listWaveItem(index, viewportBounds, enabled)`: 1000ms wave (`itemShare = 0.45f`, `distance = 18.dp`, `AppCurves.standard`). Items below the fold snap immediately; disabled when `reducedMotion` is enabled or route is still transitioning.
- **`ReorderLift.kt`**: Drag proxy applies `scale = 1.02f` (`AppCurves.emphasized`), `shadowElevation = 8.dp`, and `RoundedCornerShape(AppRadius.tile)`.
- **`ScrollStage.kt`**: Scroll-driven item scaling/fading (`lag = 0.45f`, `endScale = 0.86f`) + `ScrollSettler` state tracking active flings so heavy background/palette jobs wait up to `350ms` until scroll settles.
- **`AppRoutes.kt`**:
  - `drillRoute`: `300ms` push / `250ms` pop horizontal slide `0.06f -> 0f` (`AppCurves.emphasized`), outgoing screen shifts `0f -> -0.06f` with fade.
  - `riseRoute`: `300ms` push / `250ms` pop vertical slide `0.08f -> 0f` + fade.
  - `dialogTransition`: `260ms` vertical `0.04f -> 0f` + fade.
  - Reduced motion (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f` or Accessibility): collapses to `100ms–120ms` crossfade.

### 4.3 Blur, Glass & Darkness System
- Centralize `SheetBlurHelper`:
  - `sheetShouldBlur = if (enableDynamicTheming) !disableBlur else alwaysBlurSheets`
  - `musicBarShouldBlur = if (enableDynamicTheming) !disableBlur else blurMusicBar`
  - `navbarShouldBlur = if (enableDynamicTheming) !disableBlur else blurNavbar`
  - `pageHeaderBlur = pageHeaderBlurPref ?: sheetShouldBlur`
- On API 31+, use `Modifier.blur(...)` or RenderEffect on background layers; never run expensive live multi-layer blurs mid-animation—freeze/bake or fade scrim during sheet/player open-close motion.

### 4.4 Expanded `TouchHaptics.kt`
Expand `TouchHaptics` with `HapticStrength` multipliers `[1.0f, 1.6f, 2.3f]` and all 12 patterns:
- `light` (10ms / low tick), `tick` (8ms / crisp tick), `medium` (12ms / click), `selection` (8ms), `detent(force)`, `snap`, `soft`, `success` (low + click), `warning` (double click), `error` (double click + low), `heartbeat` (low + click), `giggle` (5 decaying clicks for Fluid Player overshoot Easter egg).
- Create `HapticSnackbarHost`: cancels active snackbar before showing the next so haptic feedback and visual toast fire on the exact same frame.

---

## 5. Step-by-Step Checklist
1. Expand `AppTokens.kt` with all `AppColors`, `AppRadius`, `AppSpacing`, `AppDurations`, `AppCurves`.
2. Update `AppFonts.kt` to load all 12 asset font families + all weights + `-2%` tracking + `settingsTextStyle()`/`homeDisplayStyle()`.
3. Create `AppIcons.kt` & `AppAssets.kt` and configure Coil SVG + GIF `ImageLoader`.
4. Upgrade `ArtworkColorExtractor` in `LooperTheme.kt` for URL+file decoding, LRU-48 cache, HCT tone/vibrancy, and 450ms debounce.
5. Implement `core/motion/` (`LooperOverscroll.kt`, `ListWave.kt`, `ReorderLift.kt`, `ScrollStage.kt`, `AppRoutes.kt`).
6. Expand `TouchHaptics.kt` with all 12 patterns and `HapticSnackbarHost`.

## 6. Verification Gate
- `./gradlew assembleGithubDebug` compiles cleanly.
- Visual check: toggling `darkTheme` switches `#000000` ↔ `#11110E`; font picker switches all weights; artwork color extraction updates accent on both local MP3/FLAC and YouTube Music tracks; lists overscroll with smooth 12% rubber band.
