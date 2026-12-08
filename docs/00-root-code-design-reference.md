# 00 — Root Code Locator & 100% Exact Visual Design Reference

> **Purpose**: Single-stop lookup linking every visual component, token, layout, shader, icon, and screen directly to its **root source code** in `/home/hiteshsuthar/projects/looper_music` and its **target root path** in `/home/hiteshsuthar/projects/LooperKotlin`, together with **exact numeric visual specifications** (dp, radii, hex colors, gradients, shadows, and typography).

---

## 1. Root Codebase Lookup Map (`looper_music` → `LooperKotlin`)

### 1.1 Root Directories
| Role | Source Root (`/home/hiteshsuthar/projects/looper_music/`) | Target Root (`/home/hiteshsuthar/projects/LooperKotlin/`) |
| --- | --- | --- |
| **App Entry & Bootstrap** | `lib/main.dart`, `android/app/src/main/kotlin/com/looper/music/MainActivity.kt` | `app/src/main/java/com/looper/music/MainActivity.kt`, `LooperApplication.kt` |
| **Design Tokens & Fonts** | `lib/core/theme/app_tokens.dart`, `app_fonts.dart`, `app_icons.dart`, `app_assets.dart`, `theme_provider.dart` | `app/src/main/java/com/looper/music/core/theme/` |
| **Motion & Scroll Physics** | `lib/core/motion/` (`rubber_band.dart`, `looper_scroll_physics.dart`, `list_wave.dart`, `reorder_lift.dart`, `scroll_stage.dart`, `app_routes.dart`) | `app/src/main/java/com/looper/music/core/motion/` |
| **Android Shell & Navbars** | `lib/ui/android/shell/` (`android_main_screen.dart`, `bar_styles.dart`, `premium_navbar.dart`, `classic_navbar.dart`, `capsule_navbar.dart`, `minimal_navbar.dart`, `dock_navbar.dart`, `blurred_background_art.dart`, `smooth_blur.dart`) | `app/src/main/java/com/looper/music/ui/shell/` |
| **Mini-Player & Fluid Motion** | `lib/ui/android/shell/music_bar/` (`premium_music_bar.dart`, `mini_player_content.dart`, `fluid_player_motion.dart`) | `app/src/main/java/com/looper/music/ui/shell/musicbar/` |
| **Welcome & Onboarding** | `lib/ui/welcome/` (`welcome_screen.dart`, `setup_exit_transition.dart`), `lib/ui/widgets/common/setup_kit.dart`, `setup_logo_shapes.dart`, `first_scan_stage.dart`, `lib/features/online/presentation/taste_setup_screen.dart` | `app/src/main/java/com/looper/music/ui/welcome/` |
| **Home Tab** | `lib/ui/android/tabs/home/` (`android_home_tab.dart`, `home_hero.dart`, `home_sections.dart`, `hold_bloom.dart`, `home_reorder.dart`), `lib/ui/widgets/common/home_design_kit.dart`, `lib/ui/android/widgets/genre_card.dart`, `recent_song_pills.dart` | `app/src/main/java/com/looper/music/ui/screens/home/` |
| **Songs Tab** | `lib/ui/android/tabs/songs/android_songs_tab.dart`, `lib/features/library/presentation/widgets/songs/` (`songs_list.dart`, `song_tile.dart`, `sort_bottom_sheet.dart`), `lib/ui/android/widgets/large_tab_header.dart`, `lib/ui/widgets/common/fast_scroller.dart` | `app/src/main/java/com/looper/music/ui/screens/songs/` + `ui/components/` |
| **Library & Collection Detail** | `lib/ui/android/tabs/library/` (`android_library_tab.dart`, `library_pins.dart`, `categories/*`), `lib/features/library/presentation/screens/smart_views.dart`, `lib/features/playlists/presentation/screens/playlist_view.dart`, `lib/ui/widgets/collection_detail/*` | `app/src/main/java/com/looper/music/ui/screens/library/` |
| **Search Tab** | `lib/ui/android/tabs/search/` (`android_search_tab.dart`, `search_header.dart`, `search_idle.dart`, `search_results.dart`, `search_result_widgets.dart`, `search_actions.dart`), `lib/features/sources/presentation/source_search_sliver.dart` | `app/src/main/java/com/looper/music/ui/screens/search/` |
| **Now Playing (14 Layouts)** | `lib/ui/android/player/expanded/` (`android_expanded_player.dart`, `styled_player_layout.dart`, `studio_player_layout.dart`, `expressive_player_widgets.dart`, `gesture_artwork.dart`, `player_style_picker.dart`, `favorite_button.dart`, `segmented_utility_row.dart`, `player_backgrounds.dart`, `art_blur_background.dart`, `player_portrait_metrics.dart`, `player_landscape_layout.dart`, `player_lyric_line.dart`, `quality_details_sheet.dart`, `now_playing_song_sheet.dart`, `sleep_timer_clock.dart`) | `app/src/main/java/com/looper/music/ui/player/` |
| **Player Visualizers & Sliders** | `lib/ui/widgets/player/` (`artwork_visualizer/*`, `fluid_background.dart`, `player_gradient/*`, `squiggly_slider/*`, `premium_progress_bar.dart`, `quality_badge.dart`, `animated_play_pause_icon.dart`) | `app/src/main/java/com/looper/music/ui/player/` + `ui/shaders/LooperShaders.kt` |
| **Lyrics (12 Styles & Editor)** | `lib/ui/android/player/lyrics/` (`android_lyrics_screen.dart`, `lyrics_screen_style.dart`, `lyrics_styled_chrome.dart`, `lyrics_style_picker.dart`, `widgets/*`), `lib/features/playback/presentation/widgets/lyrics/*`, `lyrics_editor/*`, `lib/ui/widgets/player/lyrics_share_card.dart` | `app/src/main/java/com/looper/music/ui/lyrics/` |
| **Equalizer & DSP UI** | `lib/ui/android/player/equalizer/` (`android_equalizer_screen.dart`, `eq_layout.dart`, `interactive_equalizer_graph.dart`, `equalizer_curve_math.dart`, `equalizer_curve_painter.dart`, `equalizer_slider_track.dart`, `preset_chips.dart`, `dsp_card.dart`, `headphone_correction_card.dart`, `custom_filter_input.dart`, `audio_capabilities_sheet.dart`, `equalizer_mode_dialog.dart`) | `app/src/main/java/com/looper/music/ui/equalizer/` |
| **Song Info & Spectrogram** | `lib/ui/android/song_info/song_info_screen.dart`, `lib/ui/android/widgets/audio_analysis/` (`audio_analysis_widget.dart`, `audio_analysis_engine.dart`, `audio_info_card.dart`, `spectrogram_view.dart`) | `app/src/main/java/com/looper/music/ui/screens/songinfo/` |
| **Analyze Dashboard** | `lib/features/analyze/presentation/` (`screens/looper_analyze_view.dart`, `widgets/analyze_*.dart`) | `app/src/main/java/com/looper/music/ui/screens/analyze/` |
| **Bottom Sheets** | `lib/ui/widgets/sheets/` (`app_bottom_sheet.dart`, `sheet_backdrop.dart`, `sheet_drag_handle.dart`, `song_options_bottom_sheet.dart`, `add_to_playlist_sheet.dart`, `edit_*_sheet.dart`, `sort_menu_sheet.dart`, `sleep_timer_sheet_content.dart`, `apk_update_sheet.dart`, `support_us_sheet.dart`), `lib/ui/android/widgets/queue_bottom_sheet.dart`, `song_details_bottom_sheet.dart` | `app/src/main/java/com/looper/music/ui/sheets/` |
| **Settings & Pickers** | `lib/features/settings/presentation/` (`screens/settings_view/*`, `screens/settings_category_screen.dart`, `screens/account_view.dart`, `widgets/*`, `widgets/tiles/*`), `domain/settings_visibility.dart` | `app/src/main/java/com/looper/music/ui/screens/settings/` |
| **Assets & Shaders** | `assets/icons/android/*.svg`, `assets/avatars/*.svg`, `assets/animations/*`, `assets/fonts/*`, `media/shaders/*.frag` | `app/src/main/assets/{icons,avatars,animations,fonts,images,shaders}/` |

---

## 2. Exact Design Scaling & Global Tokens

### 2.1 Android Responsive & Figma Canvas Scaling Rules
- **`.s` / `.ts` (`lib/core/utils/ui_utils.dart` L8-53)**: On Android, `value.s = value * 0.85` (icons/element bounds) and `value.ts = value * 0.85` (font sizes); `value.sp = value * 0.7`. In Compose, multiply raw `.s` / `.ts` token numbers by `0.85f` (or define `val Number.s: Dp get() = (this.toFloat() * 0.85f).dp`, `val Number.ts: TextUnit get() = (this.toFloat() * 0.85f).sp`).
- **Figma Frame Scalers (`styled_player_layout.dart`, `studio_player_layout.dart`, `expressive_player_widgets.dart`)**:
  - **Group A (Figma 6)** & **Group B (Studio/Vista/Immersive)**: Design frame `402 x 874`, `designBottomInset = 34`, `controlsX = 352`. Compute `sx = screenWidth / 402f`, `sy = screenHeight / 874f`, `s = min(sx, sy)` (landscape uses `874 x 402`).
  - **Group C (M3 Expressive)**: Design frame `390 x 844`, `s = min(w / 390f, h / 844f)`.
  - **Group D (Classic Portrait)**: `PlayerPortraitMetrics`: `referenceWidth = 411.43f`, `referenceHeight = 891.43f`, `k = min(w / 411.43f, h / 891.43f).coerceIn(1f, 1.6f)`, `maxLayoutWidth = 480.dp * k`.

### 2.2 Complete `AppColors`, `AppRadius`, `AppSpacing`, `AppFonts` (`app_tokens.dart`, `app_fonts.dart`)
- **Surfaces (`theme_provider.dart`)**:
  - OLED (`darkTheme = true`): `surface = #FF000000`, `surfaceContainer = #FF0A0A0A`.
  - Warm Dark (`darkTheme = false`): `surface = #FF11110E`, `surfaceContainer = #FF1E1E1E`.
- **Accents (`app_tokens.dart` L123-132)**: `lime=#FFC0E200`, `sand=#FFF1D9AE`, `gold=#FFF5C469`, `goldMuted=#FFD9B97F`, `goldPale=#FFF7EAA6`, `amber=#FFFFD54F`, `green=#FF41C25E`, `red=#FFFF5252`, `purple30=#4D973BB3`, `pinkGlow=#05FFAAAA`.
- **Greys & Overlays (`app_tokens.dart` L135-180)**: `black05=#FF050403`, `grey08=#FF080808`, `grey0A=#FF0A0A0A`, `grey0D=#FF0D0D0D`, `warm0F=#FF0F0F0C`, `grey10=#FF101010`, `warm11=#FF11110E`, `grey11=#FF111111`, `grey14..grey2A`, `grey38`, `grey3A`, `grey43`, `grey4D`, `grey80`, `grey88`, `greyD9`, `greyE9`, `white5=#0DFFFFFF`..`white12=#1FFFFFFF`, `white50=#80FFFFFF`, `white72=#B8FFFFFF`, `black20=#33000000`, `black35=#59000000`.
- **Shared `PremiumSection` Container (`premium_section.dart`)**: border `#FFFFFF @ 0.05` (`0.8.dp`), blur fill `#FFFFFF @ 0.05`, non-blur fill `surfaceContainer`, shadow `#000000 @ 0.40` (`blurRadius: 15.dp, spread: 2.dp, offset: (0, 4).dp`).
- **Typography Defaults**: Primary `'DM Sans'` (`-2%` letter spacing = `-0.02f * fontSize`); Settings locked to `'DM Sans'` (`letterSpacing = 0`, `weightDelta = 0`); Home Display locked to `'Stack Sans Text'`; About Hero version badge uses `'Pixelify Sans'` (bundle TTF or fallback `JetBrains Mono` if asset absent).

---

## 3. Exact Shell Design (5 Navbars & 4 MusicBars)

### 3.1 Shell Bottom Scrim (`android_main_screen.dart` L867-904)
- **Classic Navbar**: `180.dp` tall `LinearGradient` (`top -> bottom`), colors `[transparent, #000000@0.45, #000000@0.80, #FF000000]`, stops `[0f, 0.35f, 0.70f, 1.0f]`.
- **Other Navbars**: `height = (barStyle == bare ? navbarH + 90 : navbarH + 4 + musicBarH/2 + 8).dp`, `[transparent, #000000@0.95]`, stops `[0f, barStyle == bare ? 0.50f : 0.61f]`.

### 3.2 Five Navbars Exact Specs (`bar_styles.dart`, `*_navbar.dart`)
| Style | Height (Norm / Compact) | Padding (`L, T, R, B + navInset`) | Geometry, Colors, Typography |
| --- | --- | --- | --- |
| **`premium`** | `76 / 52.dp` | `20, 22 (6), 20, 10 (4)` | Transparent, 4 tabs (`Home, Search, Songs, Library`), SVG `20.s (17.dp)` / `17.s (14.45.dp)`, gap `6 (3).dp`, label `14.ts (11.9.sp)` / `12.ts (10.2.sp)` `w500`. Active `#FFFFFFFF`, inactive `#FF666666`. |
| **`classic`** | `90 / 66.dp` | `16, 2, 16, 16 (8)` | 3 tabs (`Home, Songs, Library`), `6.s (5.1.dp)` pill gaps; outer ends `36/12.dp` radii, center `12.dp`; selected tab isolated in pill (`flex 3`, icon `19.s` -> `1.05x` scale, label `17.ts (14.45.sp)` `w700` `ls: 0.2`, color `primary`); unselected pair shares `flex 6` (`#FFFFFF @ 0.40`). |
| **`capsule`** | `92 / 76.dp` (pill `60 / 52.dp`) | `28, 14 (8), 28, 18 (10)` | Pill `r: 28.dp`, shadow `#000000@0.80 (blur 30, y=10)`, fill `#990A0A0A` (blur) / `#FF0A0A0A`, border `white@0.07 (1.dp)`, inner pad `6.dp`. Active tab `#FF1F1F1F` (`r: 24.dp`, `flex 22` vs `10`, `350ms`) reveals `15.sp w600` label beside `20.dp` SVG (`#FFFFFFFF` vs `#FF6B6B6B`). |
| **`minimal`** | `82 / 60.dp` | `24, 14 (6), 24, 20 (6)` | Top hairline `white@0.06 (1.dp)`, fill `blur ? #73000000 : transparent`. 4 icon-only tabs (`23.dp` SVG, `#FFFFFFFF` vs `#FF5C5C5C`), `8.dp` below: `16 x 3.dp` white pill (`r: 2.dp`) under active tab. |
| **`dock`** | `107 / 78.dp` (pill `70 / 54.dp`) | `21, 19 (10), 21, 18 (14)` | Pill `r: pillH/2 (35 / 27.dp)`, fill `#CC181819` (blur) / `#FF181818`, horizontal pad `14.5.dp`. Sliding `#FFD9D9D9 @ 0.15` highlight (`h: 51 / 40.dp`, `320ms`), 4 icon-only tabs (`22 / 19.dp`, `#FFFFFFFF` vs `white@0.30`). |

### 3.3 Four MusicBar Styles Exact Specs (`mini_player_content.dart`, `fluid_player_motion.dart`)
- Shared: `miniHeight = 66.dp` (`56.dp` compact non-fluid), `miniMargin = 15.dp`, `artSize = 47.dp` (`40.dp` compact), `artLeft = 11.dp`, `artTop = 9.5.dp` (`8.dp`), title `16.ts (13.6.sp) w600 #FFFFFFFF`, artist `13.ts (11.05.sp) white@0.65`, icons `17.s (14.45.dp)`.
- **`pill`**: `r: 33.dp`, circular art (`47.dp`), `1.dp` vertical divider (`white@0.15`, `v: 14.dp`), `104.dp` (`96.dp`) control box; frosted `#0DFFFFFF` (`sigma 3`) / dark `#80262626` (`#40262626`), border `white@0.05 (1.2.dp)`.
- **`sections`**: 3 glass pieces (`6.dp` gaps, border `white@0.06`): info pill (`TL/BL: 32.dp, TR/BR: 12.dp`), Play piece (`60.dp` wide, `r: 12.dp`, fill `white@0.12` or `#FF2B2B2B`, icon `18.s`), Next piece (`56.dp` wide, `TL/BL: 12.dp, TR/BR: 32.dp`, icon `17.s`).
- **`artglow`**: `r: 32.dp`, border `white@0.07`, no blur; `LinearGradient` `[c1, c2, #FF181818]` stops `[0, 0.70, 1.0]` (`c1 = HSL(raw, L=0.15)`, `c2 = HSL(raw, L=0.11, S*0.7)`) + background `white@0.06` progress sweep.
- **`bare`**: No capsule; `56.dp` row (`48.dp` compact), `8.dp`-rounded `46.dp` art, `44.dp` Play/Next tap targets (`20.s`), `4.dp` below: `2.dp` white progress bar over `white@0.12` track.

---

## 4. Exact Now Playing Design Specs (All 14 Styles)

### 4.1 Group A — 6 Figma-Frame Layouts (`402 x 874` canvas, `styled_player_layout.dart`)
- **Background cascade**: `cardBlackBackground` (`#000000`) → `cardAccentBackground` radial/solid → `ArtBlurBackground` → default `_FigmaBackground` (`#000000` + `BlurredBackgroundArt(sigma: 50, zoom: 1.04)` + `black@0.18..0.35` + diagonal `LinearGradient(#40B8916B -> #002184C6)`).
- **Right Control Column (`cx = 352*sx`, `60*s x 60*s` hitboxes)**:
  - `arc` / `disc`: chevron `401.5`, star `336`, prev `271.5`, play `205.5`, next `140.5`, queue `74` (`fromBottom(d) = (d - 34)*s + bottomInset`).
  - `card` / `capsule`: chevron `336`, prev `271.5`, play `205.5`, next `140.5`, queue `74` (no star button).
  - `asymmetric`: chevron `512`, star `336`, prev `271.5`, play `205.5`, next `140.5`, queue `74`.
  - `fullbleed`: chevron `472.5`, star `407`, prev `345.5`, play `279.5`, next `214.5`, queue `74`.
- **`_BigTitle` (`left: 30*sx, w: 260*s`)**: `'Stack Sans Text'` `w700 42*s` (shrinks to `24*s`), artist `25*s white@0.30` + quality badge. **`_LyricsBlock` (`left: 29*sx, w: 257*sx, h: 251*s`)**: `'Stack Sans Text' w700 30*s`. **`_ExtrasMenu`**: `#000000@0.80` backdrop + 6 circles (`34*s`, `#FF262626`) at `[50, 99, 148, 197, 246, 295]*s`.
- **Artwork & Seek Geometry**:
  - **`arc`**: Art `415.885*sx x 421*s` at `top: 0`, bottom radius `artW/2`, shadow `(0, 40*s) blur 35*s`. Arc seek (`top: 340*s, h: 130*s`): center `(198.5, 296.5)`, radii `(204.25, 150.25)`, `130.7° -> 45.4°`, stroke `6.5*s`.
  - **`disc`**: Circle `296*s` at `top: 62*s`, rim `white@0.14`. Arc seek (`top: 250*s, h: 170*s`): center `(201, 210)`, `r: 168`, `140° -> 40°`.
  - **`card`**: `346.735*sx x 351*s` at `top: 68*s`, `r: 5*s`, linear seek `top: 457*s, h: 8`.
  - **`capsule`**: `342*s * artScale` at `top: 62*s`, `r: 102*s`, rim `white@0.12`, linear seek `top: 434*s, h: 12`.
  - **`asymmetric`**: Top-left bleed `316*sx x 412*s`, `BR: 40*s`, rim `white@0.10`, linear seek `top: 434*s, h: 8`.
  - **`fullbleed`**: `w x 486*s`, `ShaderMask` `[#FFF, #FFF, #B8FFF, transparent]` at `[0, 0.34, 0.68, 1]`, linear seek `bottom: fromBottom(142)-20*s`.

### 4.2 Group B — Studio Family (`studio`, `vista`, `immersive`, `402 x 874` canvas)
- **`studio`**: `346.735*s x 351*s` (`r: 5*s`), `'Stack Sans Headline' 18*s w700` centered title row (`y=452`), seek (`y=529, 8*s -> 13*s`), transport (`y=631`, icons `31.41/35*s`), native volume (`y=736`), 3-part bottom pill (`y=791, h: 41*s`, widths `[48, 43, 48]*s`, `3*s` gaps).
- **`vista`**: `_VistaBackground` (crop `(0.219, 0.662, 0.783, 0.894)`, blur `30`, highlights/shadows `-0.6`), square art `top: 90` (`0.92x` paused scale, no shadow), left-aligned `23*s / 18*s` title, unified `141*s x 41*s` bottom pill (`y=783`).
- **`immersive`**: Top-pinned `436.5*s` `ImmersiveHeroArt` (`fadeHeight: 194.5*s`), quality badge `(29, 63)` `h: 18.5*s`, Studio 3-part bottom pill at `y=783`.

### 4.3 Group C — 4 Material 3 Expressive Layouts (`390 x 844` canvas)
- **`m3wavy`**: Shaped art (`334*s * artScale`), `'Stack Sans Text' 34*s w800` title, `M3WavySeekRow` (`amp 4*s, stroke 6*s`), `72*s` skip circles + `128*s x 88*s` morphing Play (`r: 28*s / 44*s`), 4 x `48*s` utility buttons.
- **`m3scallop`**: Top-bleed `410*s * artScale` 7-scallop bottom wave (`0.92..1.0`), `42*s w800` title, `M3GappedSeekRow (18*s bar, 40*s thumb)`, flex `10:17:10` segmented Prev/Play/Next (`h: 80*s`, `4*s` gaps).
- **`m3clover`**: `CounterSpinningCloverArt` (`292*s * artScale`), centered `32*s w800` title, `M3GappedSeekRow (12*s bar)`, unified `h: 84*s, r: 42*s` transport dock containing `shuffle + prev + play (92*s) + next + repeat`.
- **`m3burst`**: Top quality badge pill (`h: 32*s`), `290*s * artScale` `BurstArtShape` + 3-cell `60*s` `AudioSpecStrip`, `28*s w800` title, `M3WavySeekRow`, `104*s` 12-point `SpinningBurstPlayButton` (14s rotation).

### 4.4 Group D — `classic` (`411.43 x 891.43` reference)
- Top bar `48x48` Close + `Now Playing` / `QualityBadge` + More/SleepTimer -> Square `GestureArtwork` (`pad h: 20*k, r: 12`, shadow `black@0.40 blur 16 y=10`) -> Title `24 bold` / Artist `16 white@0.60` + `FavoriteButtonWithGlow` -> `ExpressiveSlider` (`pad h: 28`) -> `80.dp` Transport Row (`L 40 / R 12` caps, `12.dp` Play square, `6.dp` gaps) -> `56.dp` `SegmentedUtilityRow` (`6.dp` gaps).

---

## 5. Exact Lyrics (12 Styles), Home, Songs, Library, Search, Equalizer & Welcome Specs

### 5.1 All 12 `LyricsScreenStyle` Visual Matrix (`lyrics_screen_style.dart`, `lyrics_styled_chrome.dart`)
| Style | Background | Typography (Family / Weight / Size / Height / Align) | Signature Line & Chrome Spec |
| --- | --- | --- | --- |
| **`classic`** | Player-synced | `Space Grotesk / w700 / 25 / 1.22 / L` | `56.s x 44.s` header pills + `56.s` art (`playerStyle` radius) + `80.dp` transport |
| **`arc`** | Player-synced | `Space Grotesk / w700 / 24 / 1.22 / L` | Same header + `LyricsArcControls` curved seek |
| **`spatial`** | Player-synced | `Space Grotesk / w700 / 28 / 1.22 / L` | Inactive blur `1.6`, centered frosted pill header (`34.s` circle art) & frosted `44.s` circle bottom pill |
| **`vinyl`** | Radial `#241A14 -> #0D0A08 -> #050403` | `Playfair Display / w500 / 23 / 1.24 / L` (`#F1D9AE`) | `50.s` spinning vinyl thumb (9s), `2.dp` `#D9B97F` slim bar |
| **`editorial`** | `#0F0F0C` | `Playfair Display / w500 / 23 / 1.24 / L` | `2.dp` accent left border on active line, uppercase `LYRICS` masthead, `1.5.dp` bar + `PREV / PLAY / NEXT` text |
| **`karaoke`** | `#000` + top (`0.38`) & bottom (`0.12`) accent radials | `Space Grotesk / w700 / 28 / 1.22 / C` | Inactive scale `0.84`, active glow `blur 30`, `'LINE X OF Y'` pulsing pill, `72.s` ring around `56.s` Play |
| **`poster`** | Player-synced | `Space Grotesk / w700 / 22 / 1.22 / L` | `310.s` hero art w/ `'NOW SINGING'` + `32` title + `62.s` accent Play circle |
| **`oled`** | `#000000` | `Space Grotesk / w500 / 23 / 1.24 / L` (`#FFFFFF`) | `0.18` inactive alpha, minimal split title/artist row, `2.dp` bar |
| **`m3`** | `lerp(#0D0D0D, accent, 0.10) -> #0A0A0A` | `Space Grotesk / w700 / 24 / 1.22 / L` | Active line in `accent@0.14` card (`r: 24`), `40.s` art pill + `52.s` squircle menu + `60.s` squircle Play |
| **`timeline`** | `#080808` + `44px` `white@0.035` grid | `Space Grotesk / w500 / 20 / 1.24 / L` | `46px` `'JetBrains Mono' 11` timestamp column, `'CUE // TITLE'` + `#EF4444` dot, `'[PLAY]'` square `3.dp` bar |
| **`zen`** | `#000` + 8s breathing `380x380` `accent@0.30` orb | `Space Grotesk / w700 / 30 (26) / 1.20 / C` | Shows only `[cur-1, cur, cur+1]`, 16 clickable progress dots (`24x6` active), `50.s` `-remaining` Play pill |
| **`bigtype`** | `lerp(#080808, accent, 0.10)` | `Space Grotesk / w800 / 42 (38) / 1.02 / L` (`-0.04em`) | Shows only `[cur, cur+1]` w/ `1px` divider, `40` line counter, solid `accent` bottom sheet (`r: 28`) + black `62.s` Play |

### 5.2 Key Tab, Equalizer & Welcome Exact Measurements
- **Home (`home_hero.dart`, `home_sections.dart`, `genre_card.dart`)**: Hero height `topPad + 361`, bottom `ShaderMask` `[0, 0.45, 0.70, 0.86, 0.95]`, `HomeTopBar` `42x42` `#33000000` buttons, Mix `-30°` `7x8` `81x81` tiles (`92` pitch, `r: 4`), Hero title `'Stack Sans Text' 34 bold`, Play pill `h: 49 minW: 114 #FFE9E9E9` (`#FF1D1D1D` ink), Picks pager `224h x 312w` (`42x42` art), Artists `108h` (`60x60` circles), Albums `190h` (`128x128 r: 4`), GenreCard `172 x 127.4` (`r: 24`, diagonal `HSL(h,0.7,0.35)->HSL(h+45,0.8,0.18)`, tilted `60x60` corner art), Recent pills `36` radius (`24x24` art).
- **Songs (`android_songs_tab.dart`, `song_tile.dart`)**: `LargeTabHeader` (`22 w700 white@0.50` / `32 w700 white`), `48x48` blurred shuffle FAB (`r: 48`, `right: 40`), `SongTile` `52x52` art (`r: 4`), `16 w500` title / `14 white@0.50` sub, `0.97` press scale.
- **Library (`android_library_tab.dart`, `collection_hero.dart`)**: Panel `white@0.06` (`r: 16, pad: 8`), tile `white@0.11` (`r: 12, h: 87`), ghost count `76 w700 white@0.16`, art strip `44` (`28` step), `CollectionHero` `440h` (`36 bold` album / `56` artist GoogleFont).
- **Search (`search_header.dart`, `search_results.dart`)**: `58.dp` search pill (`white@0.055, r: 28`), `3x28` caret (`primary`), TopResult (`r: 12, pad: 14, 76x76` art `r: 15.2`, `19 w600`), ArtistBubble `80` circle, AlbumCard `124` square (`r: 24.8`).
- **Equalizer (`eq_layout.dart`, `equalizer_slider_track.dart`)**: `#000000` bg, `#101010` cards (`r: 24, pad: 16`), `48x48` back circle (`white@0.08`), `18 * 44 = 792w x 260h` EQ bands (`18x18` white thumb, `6w` active track), `#FFFFFF` active preset/segment chips (`r: 20 / 12`).
- **Welcome (`setup_kit.dart`, `welcome_screen.dart`)**: `#0A0A0A` bg, `#161615` card (`r: 16, pad: 11`), `#232323` row (`r: 10`), `#FFC0E200` accent check (`22.dp`) & `SetupDoneBadge` (`80.dp` circle inside `96.dp` dashed ring), `'Stack Sans Text' 40` title (`ls: -0.8`), `'DM Sans' 16 w500 #4D4D4D` body, `63.dp`-tall bottom action bar.
