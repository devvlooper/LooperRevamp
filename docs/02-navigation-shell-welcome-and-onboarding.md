# 02 — Navigation Shell, Welcome Onboarding, 5 Navbars & Fluid Music Bar

> **Parity Status**: `Partial / Stub` (`LooperApp.kt` only has a 1-screen audio permission gate, manual `SubRoute` enum, 1 M3 `NavigationBar`, and a static `MiniPlayerBar`).  
> **Scope**: Welcome/First-Run Flow, Root Navigation Architecture, Dynamic Background Layer, All 5 Navbar Styles, All 4 MusicBar Styles, and 120Hz `FluidPlayerMotion`.

---

## 1. Source → Target File Mapping

| `looper_music` (Flutter) | `LooperKotlin` (Current) | `LooperKotlin` (Target) |
| --- | --- | --- |
| `lib/ui/welcome/welcome_screen.dart` + `setup_exit_transition.dart` | `ui/LooperApp.kt:162-183` (1-screen audio gate) | `ui/welcome/WelcomeScreen.kt` + `SetupExitTransition.kt` |
| `lib/ui/widgets/common/setup_kit.dart` + `setup_logo_shapes.dart` + `first_scan_stage.dart` | *(None)* | `ui/welcome/SetupKit.kt` + `SetupLogoShapes.kt` + `FirstScanStage.kt` |
| `lib/features/online/presentation/taste_setup_screen.dart` | *(None)* | `ui/welcome/TasteSetupScreen.kt` |
| `lib/core/providers/navigation_provider.dart` + `collection_navigation.dart` | `SubRoute` enum in `LooperApp.kt` | `core/navigation/AppNavigation.kt` + typed Navigation Compose graph |
| `lib/core/providers/player_expand_provider.dart` + `player_expand_focus.dart` | `showNowPlaying: Boolean` | `ui/shell/FluidPlayerState.kt` (float `expandProgress 0f..1f`, artwork anchor `Rect`) |
| `lib/ui/android/shell/android_main_screen.dart` + `nav_depth_observer.dart` | `ui/LooperApp.kt` | `ui/LooperApp.kt` + `ui/shell/AndroidShell.kt` + `RecedingPage.kt` |
| `lib/ui/android/shell/bar_styles.dart` + `premium_navbar.dart` + `classic_navbar.dart` + `capsule_navbar.dart` + `minimal_navbar.dart` + `dock_navbar.dart` | M3 `NavigationBar` | `ui/shell/BarStyles.kt` + `Navbars.kt` (all 5 styles) |
| `lib/ui/android/shell/music_bar/premium_music_bar.dart` + `mini_player_content.dart` + `fluid_player_motion.dart` | `ui/components/MiniPlayerBar.kt` | `ui/shell/musicbar/FluidMusicBar.kt` + `MiniPlayerContent.kt` + `FluidPlayerMotion.kt` |
| `lib/ui/android/shell/blurred_background_art.dart` + `smooth_blur.dart` | *(None)* | `ui/shell/BlurredBackgroundArt.kt` (dithered pixel blur + video art host) |

---

## 2. Welcome & First-Run Onboarding (`ui/welcome/`)

### 2.1 Bypass Gating (`WelcomeBypassed`)
Skip `WelcomeScreen` ONLY when `!forceWelcome` AND any of:
- `onlineSettings.enabled == true` (after initial setup)
- `settings.libraryFolders.isNotEmpty()`
- Up to 5 existing `SongEntity` paths exist on disk.
Otherwise set `cameFromWelcome = true` and render `WelcomeScreen`.

### 2.2 Fixed Setup Design System (`SetupKit.kt`)
- Fixed dark palette independent of user theme: `kSetupAccent = AppColors.Lime (#C0E200)`, `kSetupBg = AppColors.Grey0A`, `kSetupCard = Color(0xFF161615)`, `kSetupInner = AppColors.Grey23`, `kSetupMuted = AppColors.Grey4D`.
- **`SetupBackground`**: Animates radial `#262626` highlights gliding along 3 giant Looper logo vector paths (`SetupLogoShapes.kt`) on a 9-second continuous loop.
- **`SetupSwitcher`**: `AnimatedContent` using Material Shared Axis X transition (`500ms`, slide + fade).
- **`FirstScanStage`**: 3D perspective stage (`graphicsLayer { rotationX = 0.38f }` + 7s sinusoidal sway) hosting `LottieAnimation("assets/animations/loading.json")` above a radial lime floor glow while scanning runs in background.

### 2.3 Six-Step Flow (`enum class WelcomeStep { WELCOME, PERMISSIONS, COMMUNITY, TASTE, DONE }`)
1. **Welcome**: `AboutHeroCard` + `SetupBottomBar` featuring Language Selector (`Icons.Rounded.Translate` -> bottom sheet with system default + 14 locales matching `res/values-*`) and `Begin` CTA.
2. **Permissions**: `SetupCard` with interactive `SetupRow` + `SetupCheck` toggles:
   - **Notifications** (`POST_NOTIFICATIONS` on Android 13+)
   - **Music & Audio** (`READ_MEDIA_AUDIO` on API 33+, `READ_EXTERNAL_STORAGE` on API 29–32)
   - **All Files Access** (`MANAGE_EXTERNAL_STORAGE` — **`github` flavor only** via `Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`; hidden on `play` flavor)
   - Actions: `Back`, `Skip`, `Continue`. Both `Skip` and `Continue` enable online mode (`OnlineSettings.enabled = true`) and kick off background scan (`wholeStorageRoots()` if All Files Access granted, else 12 standard `/storage/emulated/0/{Music,Download,Downloads,Audio,Podcasts,Audiobooks,Recordings,Ringtones,Notifications,Alarms,DCIM,Documents}` roots + SAF picker option).
3. **Community**: `SetupCard` with links for GitHub Star (`AppLinks.githubRepo`), Telegram community, Ko-fi, and optional UPI (`AppLinks.upi`).
4. **Taste (`TasteSetupScreen.kt`)**: Two-substep onboarding (`Genres` from 70+ base genres with `_similarGenres` expansion -> `Artists` with animated `_SlideToSlot` reordering), persisted to `AppJsonStore("online_taste")`.
5. **Done**: `SetupDoneBadge` (80.dp lime circle with `EaseOutBack`/`elasticOut` pop + 12s rotating 18-dash ring) + `Start listening` CTA.
6. **Exit Transition (`SetupExitTransition.kt`)**:
   - `WelcomeScreen` fades `1f -> 0f` and scales `1.0f -> 1.04f` (`400ms`, `AppCurves.exit`), fires `onlineHome.load(force = true)`, and marks welcome completed.
   - `AndroidShell` runs `HomeReveal` (`550ms`: alpha `0f -> 1f` + scale `0.96f -> 1.0f` from `#0A0A0A`).

---

## 3. Root Shell & Typed Navigation Architecture

### 3.1 `NavRoutes` & Back Stack (`core/navigation/AppNavigation.kt`)
Replace `SubRoute` enum + `showNowPlaying` boolean with an explicit `NavHost` (using `navigation-compose` & `hilt-navigation-compose`) + root tab state:
- **4 Root Tabs**: `Home`, `Search` (tab when `navbarStyle != CLASSIC`; pushed route when `CLASSIC`), `Songs`, `Library`. Keep all root tab composables mounted (`saveState = true`) and crossfade via `300ms` Material fade-through (`outgoing 1->0` first 30%, `incoming 0->1` + `0.96->1.0` scale last 70%, `AppCurves.emphasized`).
- **Push Routes (`drillRoute` transition)**:
  - `CollectionDetail(type, idOrName, sourceFilter, heroTag)` (Album, Artist, Playlist, Folder, Genre)
  - `Favorites`, `Albums`, `Artists`, `Genres`, `Folders`, `RecentlyPlayed`, `Downloads`, `Playlists`, `Queue`
  - `OnlineCollection(browseId, title, kind)` / `OnlineViewAll(browseId, title, params)` / `TasteProfiles` / `Sources` / `AccountManagement`
  - `Settings` -> `SettingsCategory(categoryId, title)`
  - `Analyze`, `Equalizer`
  - `SongInfo(songPath)` (`riseRoute` transition)
  - `PlayerStylePicker`, `LyricsStylePicker`, `AndroidLyricsScreen` (`riseRoute` / custom hero route)
  - `GoogleWebLogin` (Activity or full-screen dialog)
- **Back Navigation Priority (`PredictiveBackHandler` / `BackHandler`)**:
  1. Collapse Fluid/Expanded Player (`expandProgress -> 0f`).
  2. Exit Home Reorder Mode or Songs/Search Multi-Select mode.
  3. Pop `NavController` sub-route.
  4. Rewind tab history stack (`Home <- Search/Songs/Library`).
  5. Double-back-to-exit (`2000ms` window with haptic snackbar).

### 3.2 Shell Layers & Dynamic Background (`AndroidShell.kt`)
1. **`RecedingPage` Wrapper**: When any modal bottom sheet opens (`SheetBackdrop` progress `t`), snapshot/scale the underlying page `1f - 0.08f * t` with corner radius `28.dp * t`.
2. **Global Dynamic Background (`BlurredBackgroundArt.kt`)**:
   - Active when `enableDynamicTheming || keepBackgroundGradient`.
   - Crossfades (`800ms`) between:
     - **Blurred Art**: `ArtBlurStyle.CLASSIC` -> dithered low-res (`64px` -> 3-pass box blur + triangular 8-bit dither) + `activeDarkness` black scrim (or animated artwork video when `immersiveBackground` is enabled); `ArtBlurStyle.EXPRESSIVE/VISTA/STUDIO` -> GPU blur + crop.
     - **Animated Gradient**: `DitheredPlayerGradientBackground` (5-blob AGSL).
     - **Static Radial Tint**: `Brush.radialGradient(primary.copy(alpha = 0.18f))`.
   - `activeDarkness` follows active root tab: `homeDarkness (0.35f)`, `songsDarkness (0.72f)`, `libraryDarkness (0.72f)`.
3. **Under-Player Freeze**: When `expandProgress >= 0.999f`, pause heavy offscreen animations behind the opaque expanded player (`TickerMode` / lifecycle pause).

---

## 4. All 5 Navbar Styles (`ui/shell/Navbars.kt`)

Select via `settings.navbarStyle` (`NavbarStyle { PREMIUM, CLASSIC, CAPSULE, MINIMAL, DOCK }`; default `PREMIUM`). All support compact heights when `screenHeightDp < 640` and optional blur (`navbarShouldBlur`, `navbarBlurIntensity = 3f`):

| Style | Height (Normal / Compact) | Tabs Shown | Visual & Animation Behavior |
| --- | --- | --- | --- |
| **`PREMIUM`** *(default)* | `76.dp / 52.dp` | 4 (`Home, Search, Songs, Library`) | Transparent surface over bottom black fade scrim; `19.dp` SVG icon over `14.sp` label; white active / `#666666` inactive |
| **`CLASSIC`** | `90.dp / 66.dp` | 3 (`Home, Songs, Library`; Search moves to top bar) | Morphing frosted glass pill groups (`BackdropGroup` / `PremiumSection`): active tab isolated in accent-tinted pill; unselected neighbors share one pill (except when `Songs` is active -> 3 separate pills) |
| **`CAPSULE`** | `92.dp / 76.dp` (pill `60 / 52.dp`) | 4 | Floating `#0A0A0A` outer capsule (`28.dp` radius); `#1F1F1F` active inner pill expands width (`weight 2.2f` vs `1.0f`, `350ms` animated size) to reveal text label next to icon |
| **`MINIMAL`** | `82.dp / 60.dp` | 4 (icon-only) | Edge-to-edge bar with `1.dp` top hairline (`white 6%`) and animated `16.dp x 3.dp` white indicator pill beneath active icon |
| **`DOCK`** | `107.dp / 78.dp` (pill `70 / 54.dp`) | 4 (icon-only) | Floating `#181819` (`#CC181819` when blurred) dock pill with sliding `#D9D9D9` (`15%` alpha) highlight box (`320ms` spring slide) |

---

## 5. All 4 MusicBar Styles & 120Hz Fluid Player Motion (`ui/shell/musicbar/`)

### 5.1 Four Mini-Player Content Styles (`MusicBarStyle`)
1. **`PILL`** *(default)*: `66.dp` height (`56.dp` compact), `15.dp` horizontal margin, `33.dp` corner radius. Left circular `47.dp` artwork (`40.dp` compact), `ScrollingText` marquee title/artist, `1.dp` vertical divider (`white 15%`), Play/Pause (`AnimatedPlayPauseIcon` + buffering ring) & Next (`mini_next.svg`). Supports `frostedMusicBar` (`white 5%` + blur) or dark glass (`#80262626`).
2. **`SECTIONS`**: 3 separated glass cards with `6.dp` gaps: info pill (left radius `32.dp`, right `12.dp`), play button (`60.dp` wide, `12.dp` radius), next button (`56.dp` wide, right radius `32.dp`). Pauses blur while `isFluidMoving` is true.
3. **`ARTGLOW`**: Pill (`32.dp` radius) filled with HSL-darkened (`L: 0.15 -> 0.11 -> #181818`) horizontal gradient sampled from `artworkPalette.primary`, plus `white 6%` progress fill sweeping behind content.
4. **`BARE`**: Unboxed `56.dp` row with `8.dp`-rounded `46.dp` art and a `2.dp` white progress bar along the bottom edge.

### 5.2 Fluid Player Motion (`FluidPlayerMotion.kt`)
When `settings.enableSlideGesture == true` (default):
- **Single-Host Continuous Morph (`expandProgress: Animatable<Float>`)**:
  - `p = expandProgress.coerceIn(0f, 1f)` drives simultaneous interpolation from collapsed mini-bar rect to full-screen Now Playing (`kFluidHandoff = 0.999f`).
  - `panelRadius`: stays at `33.dp` (pill) / `15.dp` until `p = 0.94f`, then eases to `0.dp` at `p = 1.0f`.
  - `artRect`: lerps position & size from mini artwork (`left: 11.dp, top: 9.5.dp, size: 47.dp`, radius `size/2` or `8.dp`) to expanded artwork frame (`12.dp` radius).
  - **Staggered Section Reveals** (`48.dp` vertical slide + fade):
    - Background fill (`0.00..1.00`, fade only)
    - Utility row (`0.30..0.75`)
    - Transport row (`0.35..0.80`)
    - Seek bar (`0.40..0.85`)
    - Song info (`0.45..0.90`)
    - Top bar (`0.55..1.00`)
  - **Drag & Release Physics**:
    - Vertical drag velocity `< -200 px/s` -> snap open (`1f`); `> 150 px/s` -> snap close (`0f`); else threshold `p > 0.72f`.
    - Springs: open bounce (`stiffness = 200f, dampingRatio = 0.90f`), tap open (`stiffness = 200f, dampingRatio = 0.94f`), close bounce (`stiffness = 220f, dampingRatio = 0.92f`), neutral (`380f, 1.0f`).
  - **Overshoot & Dismiss Gestures**:
    - Pulling **up past `p = 1.0f`**: applies `rubberBand((r - 1) * travel, screenHeight * 0.12f)`; crossing 60% max stretch triggers `TouchHaptics.giggle()` and reveals a hidden `"Thanks for listening"` strip Easter egg at top.
    - Pulling **down past `p = 0.0f`**: applies downward rubber band; releasing `> 70.dp` or velocity `> 700 px/s` dismisses the mini-bar and calls `PlaybackController.clearQueue()`.
  - **Horizontal Swipe on Collapsed Mini-Bar**:
    - Commits track skip when `dragX + velocityX * 0.15f` exceeds `max(width * 0.25f, 60.dp)`, rubber-bands at queue start/end, slides current card off-screen while incoming track enters from opposite side.
  - **Blur Optimization**: Fade mini-bar blur out by `p = 0.15f` (`FluidBarBlur`) to prevent full-screen backdrop blur frame drops during expansion.
- **Classic Mode Fallback (`enableSlideGesture == false`)**:
  - Mini-bar sits above navbar, supports pan-to-skip (`|dx| > 70.dp`) with 3D `rotationX/Y` tilt, drag down (`dy > 70.dp`) to clear queue, tap/drag up (`dy < -70.dp`) to open `NowPlaying` route (`400ms`, `AppCurves.drawer`).

---

## 6. Step-by-Step Checklist
1. Implement `SetupKit.kt`, `SetupLogoShapes.kt`, `FirstScanStage.kt`, `TasteSetupScreen.kt`, `WelcomeScreen.kt`, and `SetupExitTransition.kt`; wire `WelcomeBypassed` gate into `LooperApp.kt`.
2. Replace `SubRoute` enum with typed Jetpack Navigation Compose graph (`AppNavigation.kt`), predictive back handler, `RecedingPage`, and `300ms` fade-through root tab switcher.
3. Build `BlurredBackgroundArt.kt` (dithered pixel blur + video artwork support) and shell background switcher.
4. Build all 5 navbar composables in `ui/shell/Navbars.kt` wired to `settings.navbarStyle`.
5. Build `FluidPlayerMotion.kt`, `MiniPlayerContent.kt` (all 4 `MusicBarStyle`s), and `FluidMusicBar.kt` supporting both 120Hz continuous morph and Classic bar mode.

## 7. Verification Gate
- Fresh install launches `WelcomeScreen` -> requests Notifications, Audio, and (on `github` flavor) All Files Access -> runs background scan + `FirstScanStage` Lottie -> completes `TasteSetupScreen` -> exits with `HomeReveal` into `AndroidShell`.
- Switching all 5 navbar styles and 4 mini-player styles in Settings updates live without restart.
- Fluid mini-player expands smoothly at display refresh rate, supports horizontal swipe track skipping, pull-down queue clear, and pull-up overshoot Easter egg.
