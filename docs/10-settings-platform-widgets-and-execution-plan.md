# 10 — Complete Settings Hierarchy, Android Platform, Widgets & Master Execution Plan

> **Parity Status**: `Partial` (Only 12 of 31 DataStore settings have setters/UI; `SettingsScreen.kt` lacks category navigation, `SettingsSearch`, visibility gating, sliders, and pickers; 12 home widgets drop cold-start intents, lack `https://` artwork support, and leave `ACTION_SHUFFLE`/`ACTION_REPEAT` unbound; `InAppUpdater` is never invoked).

---

## 1. Source → Target File Mapping

| `looper_music` (Flutter) | `LooperKotlin` (Current) | `LooperKotlin` (Target) |
| --- | --- | --- |
| `lib/features/settings/presentation/screens/settings_view/*` + `settings_category_screen.dart` + `account_view.dart` | `ui/screens/SettingsScreen.kt` (flat 202-line list) | `ui/screens/settings/SettingsScreen.kt`, `SettingsCategoryScreen.kt`, `SettingsSearch.kt`, `AccountSettingsScreen.kt` |
| `lib/features/settings/domain/settings_visibility.dart` + `app_defaults.dart` + `settings_notifier.dart` | `data/settings/SettingsRepository.kt` (12/31 wired) | Expand `SettingsRepository.kt` (all 50+ keys/setters) + `SettingsVisibility.kt` + complete `AppDefaults.kt` |
| `lib/features/settings/presentation/widgets/*` (`tiles/*`, `*_sheet.dart`, `settings_previews.dart`, `style_sheet_controls.dart`, `settings_dialogs.dart`) | *(None)* | `ui/screens/settings/tiles/` + `ui/screens/settings/pickers/` (Theme, NowPlaying, Lyrics, Audio, Online, Library, Misc, About, Avatar, LyricsServices, ProgressBarStyle, QualityBadge, ArtworkVisualizer) |
| `android/app/src/main/kotlin/...` (`PlayerWidgetProvider.kt`, `QuickPlayActivity.kt`, `AudioFocusManager.kt`, `AudioOutputInfo.kt`, `LauncherIcons.kt`, `UpdateNotifier.kt`) + `github/InAppUpdater.kt` + `play/InAppUpdater.kt` | Same files in `LooperKotlin` (partially wired) | Fix cold-start widget queue + `https://` art + shuffle/repeat IDs; wire `InAppUpdater` (`ApkUpdateNotifier` + `ApkUpdateSheet`); add `SystemUiController.kt` + `OrientationPolicy.kt` + `ScreenAwake.kt` |

---

## 2. Complete Settings Hierarchy, Defaults & Visibility Rules

### 2.1 Root `SettingsView` (3 Groups, 9 Categories + `Account` + `SettingsSearch`)
Use `AppFonts.settingsTextStyle()` (`DM Sans`, `0` tracking, `0` weight delta) across all settings screens, with an inline live `SettingsSearch` filter bar indexing every category, tile title, and subtitle.

#### Group 1 — Appearance
1. **`theme` (`Player Interface`)**:
   - **App Icon**: `AppIconTile` -> bottom sheet with SVG previews for all 13 `LauncherIcons` aliases.
   - **Colors**: `AppBackgroundTile` (`Pure Black` / `Dark` / `Blur` / `Gradient`) -> (`Blur`): `AppBlurStyleTile`; (`Gradient`): `AnimateBackgroundGradientTile`; (`!= Blur`): `DynamicAccentColorTile` -> (`!dynamicAccentColor`): `AccentColorTile` + `CustomAccentColorTile` (HSV picker); (`enableDynamicTheming || keepBackgroundGradient`): `HomeDarknessSlider (0.35)`, `SongsDarknessSlider (0.72)`, `LibraryDarknessSlider (0.72)`; `AccentVibrancyTile (1.0)`.
   - **Music Bar**: `MusicBarStyleTile` (`pill`, `sections`, `artglow`, `bare`); (`showMusicBarBlur`): `MusicBarBlurCard` (`blurMusicBar` + `musicBarBlurIntensity`); (`(pill || sections) && musicBarShouldBlur`): `FrostedMusicBarTile`.
   - **Navbar**: `NavbarStyleTile` (`premium`, `classic`, `capsule`, `minimal`, `dock`); (`showNavbarBlur`): `NavbarBlurCard` (`blurNavbar` + `navbarBlurIntensity`).
   - **Blur & Backgrounds**: `DisableBlurTile` (if `enableDynamicTheming`) else `AlwaysBlurSheetsTile`; (`sheetShouldBlur`): `SheetBlurIntensitySlider (16.0)`; `PageHeaderBlurTile` -> `HeaderBlurIntensitySlider (24.0)`; `StatusBarBlurTile` -> `StatusBarBlurIntensitySlider (3.0)`.
   - **Display**: `HighRefreshRateTile` (`120Hz` frame-rate preference via `Window.preferredRefreshRate`), `GroupArtistByAlbumTile (true)`, `ShowAlbumNextToArtistTile (true)` -> `ShowAlbumInQuickPicksTile (true)`.
   - **Home Rows** *(collapsible)*: `ShowArtistsRowTile`, `ShowAlbumsRowTile`, `ShowGenresRowTile`, `ShowRecentRowTile`, `ShowPlaylistsRowTile`, `ReorderDashboardSectionsTile` (launches Home reorder mode).
   - **Fonts** *(collapsible)*: `UiScaleTile` / `LetterSpacingTile (-2%)`, `UseNewFontTile` -> `FontFamilySelectionTile` (`8` selectable families) + `FontWeightSelectionTile (-2..+2)`.
2. **`now_playing` (`Now Playing`)**:
   - `PlayerStyleTile`: Opens `PlayerStylePickerScreen` (13 user styles; `classic` + `vista/immersive/arc/card/disc/asymmetric/fullbleed/capsule/m3*`).
   - **Background**: Non-classic `PlayerBackgroundTile` (`Black` / `Blur` / `Accent`) + `EnablePlayerGradientTile` / `AnimatePlayerGradientTile` (when Accent); Classic `ImmersiveBackgroundTile`, `PlayerDynamicBackgroundTile`, `EnablePlayerGradientTile` -> `AnimatePlayerGradientTile`; `PlayerBlurStyleTile`; (`classic ambient glow || ArtBlurStyle.classic`): `PlayerBlurIntensitySlider (18.0)`; (`showMusicDarkness`): `MusicDarknessSlider (0.39)`.
   - **Animated Artworks** *(gated by `ENABLE_ONLINE_STREAMING && onlineEnabled`)*: `AnimatedArtworkModeTile` (`always` / `wifiOnly` / `never`) -> (`!= never`): `AnimatedArtworkSourceTile` (`apple` / `youtube` / `appleThenYoutube`), `AnimateAlbumCoverTile`, `AmbientGlowTile` (classic).
   - **Player Controls**: `cardAccentColors` -> `fullAccentColors`, `m3StyledIcons` (if `m3*`), `FluidPlayerTile` (`enableSlideGesture = true`), (`!isStudio`): `PlayerLyricLineTile` -> (`classic && playerLyricLine`): `PlayerLyricLineTransitionTile` (`cube`/`slide`/`fade`), `ShowQualityBadgeTile` -> `QualityBadgeSheet` (look, icon, colors, separator, shape, layout, bitmask fields), `ArtShapeSizeSlider` (`capsule` / `m3*`: `0.70..1.15`), `LikeCelebrationAnimationTile (true)`, `ShowRemainingTimeTile (false)`, `KeepScreenAwakeTile (true)`.
   - **Classic Layout** *(`classic` only)*: `SegmentedUtilityButtonsTile`, `ProgressBarStyleSheet`, `PlainTimestampsTile`, `ArtworkVisualizerSheet` (type, intensity, color mode, syncMs `0..600`).
3. **`lyrics` (`Lyrics`)**:
   - **Look**: `LyricsStyleTile` (12 styles -> `LyricsStylePickerScreen`), `ActiveLyricsCard` (`DynamicColorActiveLyricsTile` + `ActiveLyricsIntensityTile (0.7)` + `InactiveLyricsOpacityTile (0.35)` + live `ActiveLyricsPreview`), `LyricsTextPanelTile` (font scale, weight, italic, line spacing, text case, alignment), `LyricsLineGroupingTile`, `LyricsTranslationTile`, `LyricsRomanizationTile`.
   - **Background** *(hidden if `lyricsStyleHasOwnBackground`)*: `LyricsFollowPlayerBackgroundTile` (`!lyricsOwnBackground`); (`lyricsOwnBackground`): `LyricsBackgroundTile`, `AnimatePlayerGradientTile`, `LyricsBlurIntensitySlider (20.0)`, `LyricsDarknessSlider (0.35)`.
   - **Sources**: `LyricsServicesSheet` (enable/disable + drag-reorder all 21 providers), `SyncLyricsOfflineTile (autoLyricsFallback)`.

#### Group 2 — Audio & Sources
4. **`audio_playback` (`Playback & Audio`)**:
   - **Interruptions**: `ManageAudioFocusTile (true)` -> `ResumeAfterCallTile (true)`, `ResumeOnBluetoothConnectTile (false)`; `ResumeOnStartTile` (disabled if `!persistQueue`).
   - **Sound**: `EqualizerTile` (-> `EqualizerScreen`), `FadePlayPauseStopTile (true)` -> `FadeDurationSlider (150ms)`, `CrossfadeTile (false)` -> `CrossfadeDurationSlider (6.0s)`, `SmartTransitionsTile (true)`, `BeatMixingTile (true)`, `ExclusiveHardwareTile` (`BIT_PERFECT`).
   - **Queue**: `ShuffleTile`, `PersistQueueTile`, `SearchPlaysOnlySongTile`, `KeepSongProgressTile`.
5. **`online` (`Network & Internet`, `github` flavor / Sources)**:
   - Online master switch (`OnlineSettings.enabled`), `SourcesScreen` entry, `AccountManagementScreen` entry, Refresh home, `ContentRegions` picker (46 countries), `TasteProfilesScreen` entry, `preferLocal`, `qualityWifi` / `qualityMobile`, `preload` / `preloadOnMobile`, `InternetModeTile (enableInternet)`, `DownloadMissingArtworkTile`.
6. **`library` (`Music Management`)**:
   - `OnlineDownloadFolderTile` & `DownloadQualityTile`, `LibraryFoldersList`, `AddFolderTile` (SAF `OpenDocumentTree` + manual path dialog), `ExcludedFoldersTile`, `IncludeSystemAndMessagingAudioTile`, `ShowCachedSongsTile`, `RescanLibraryTile`, `ResetLibraryTile`, `ImportM3uPlaylistTile` (11 formats).

#### Group 3 — Misc, Info, Support & Account
7. **`playback` (`Misc`)**: `HapticFeedbackTile` + 3-step strength bar (`Low / Med / High`), `LanguageTile` (14 languages + system default via `AppCompatDelegate.setApplicationLocales`), `StopServiceTile (stopOnTaskRemoved)`, Storage (`ClearLyricsCacheTile`, `OnlineCache` clear/limit `5120 MB`, `AnimatedArtworkCache` clear/limit `300 MB`), Backup & Logs (`ExportBackupTile` + `ImportBackupTile` w/ password support, `ExportLogsTile`, `ClearLogsTile`).
8. **`about`**: `AboutHeroCard` (`assets/images/about/*`), `AboutMaintainersCard`, `AboutStarsCard` / `AboutStarstruckCard`, `AboutSocialsCard`, `AboutKofiCard`, `CheckForUpdatesTile` (`InAppUpdater`), `AboutLicensesPrivacyCard` (Privacy/Permissions/Internet + `LyricsCredits` + `OnlineCredits` + Open Source Licenses).
9. **`support_us`**: Opens `SupportUsSheet`.
10. **`account`** *(accessible from Home top-right profile avatar or Settings)*: Profile photo, `headerProfilePhoto` toggle, display name, `AvatarPickerSheet` (10 SVGs + `avatarDynamicColor`), `AccountManagementScreen`.

---

## 3. Android Platform, Widgets & Updaters Fixes

1. **`PlayerWidgetProvider.kt` (All 12 Layouts)**:
   - **Fix Cold-Start Action Drops**: Currently `MainActivity` receives widget intent before `PlaybackController.connectSession()` completes. Solution: dispatch widget actions (`ACTION_PLAY_PAUSE`, `ACTION_NEXT`, `ACTION_PREV`, `ACTION_SHUFFLE`, `ACTION_REPEAT`) directly to `LooperPlaybackService` via `MediaController` / `PendingIntent.getForegroundService(...)` or queue pending actions inside `PlaybackController` until `MediaController` connects.
   - **Fix `ACTION_SHUFFLE` & `ACTION_REPEAT` Bindings**: Wire `PendingIntent`s to shuffle/repeat button IDs in widget `RemoteViews` where present.
   - **Fix `https://` Artwork**: In `resolveArtFile()`, look up Coil's disk cache or download to `<cacheDir>/widget_art/<hash>.jpg` asynchronously and trigger `AppWidgetManager.updateAppWidget()` on completion.
2. **`InAppUpdater` & `UpdateService` (`github` & `play`)**:
   - Port `ApkUpdateNotifier` state machine (`IDLE`, `AVAILABLE`, `DOWNLOADING`, `VERIFYING`, `READY`, `INSTALLING`, `FAILED`, `UP_TO_DATE`), downloading arm64/universal APK from GitHub Releases (or `media/<edition>/` fallback), verifying SHA-256 digest, launching `github/InAppUpdater.installApk()` (`PackageInstaller` session), and displaying `ApkUpdateSheet` + `UpdateNotifier`.
   - On `play` flavor, trigger `play/InAppUpdater.checkAndStart()` (`AppUpdateManager` flexible update) and show restart snackbar when `InstallStatus.DOWNLOADED`.
3. **`SystemUiController.kt`, `OrientationPolicy.kt`, `ScreenAwake.kt`**:
   - **`OrientationPolicy`**: Lock phones (`smallestScreenWidthDp < 600`) to `SCREEN_ORIENTATION_PORTRAIT` unless expanded player `p >= 0.99f` or Lyrics screen is open; tablets (`>= 600dp`) rotate freely.
   - **`ScreenAwake`**: Reference-counted `FLAG_KEEP_SCREEN_ON` held by Now Playing & Lyrics when `settings.keepScreenAwake == true`.
   - **`SystemUiController`**: Ref-counted immersive bar hiding (`WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`) for Studio player 3s idle mode & Landscape lyrics.

---

## 4. Master Step-by-Step Execution Plan (Phase 0 → Phase 10)

Execute phases in dependency order so every phase compiles and runs cleanly on an Android device:

| Phase | Focus | Key Docs | Concrete Deliverables & Exit Criteria |
| --- | --- | --- | --- |
| **Phase 0** | **Foundation, Tokens, Fonts, SVG & Motion** | [01](01-design-system-motion-and-ux.md) | Expand `AppTokens`, `AppFonts` (12 families), `AppIcons`/`AppAssets` (Coil SVG + Lottie/GIF), HCT `ArtworkColorExtractor` (URL+file), `LooperOverscroll` (12%), `ListWave`, `ReorderLift`, `AppRoutes`, 12 `TouchHaptics` patterns. |
| **Phase 1** | **Database, Scanner, SAF, Tag Write & Backup** | [07](07-database-scanning-storage-and-backup.md) | `LooperDatabase` v2, `AppJsonStore`, `StorageAccess` + `SafFolderService`, fixed 2-pass `LibraryScanner` (Album/Artist covers populated!), `ArtistNames`, iTunes/Deezer art services, `MediaStoreWriteService` (edit/rename/batch delete), v3 encrypted `BackupManager` + 11 playlist importers. |
| **Phase 2** | **Core Shell, Welcome, 5 Navbars & Fluid MiniBar** | [02](02-navigation-shell-welcome-and-onboarding.md) | 6-step `WelcomeScreen` + `TasteSetupScreen` + `FirstScanStage` + `HomeReveal`, typed Navigation Compose graph, `RecedingPage`, `BlurredBackgroundArt`, all **5 Navbars**, all **4 MusicBar styles** + 120Hz `FluidPlayerMotion`. |
| **Phase 3** | **Home, Songs, Library, Search, Collection & Song Info** | [03](03-home-songs-library-and-search-tabs.md) | `HomeHero` (4 cards), 10 ordered sections + `HoldBloom` reorder, `Songs` (`FastScroller`, 9 sorts, multi-select), `LibraryPins`, Category grids + `FilterPill`, `CollectionDetailScreen` (`AlbumGroups`), `TypingTitle` Search, `SongInfoScreen` + `SpectrogramView`. |
| **Phase 4** | **Online InnerTube, MicroG Auth, Taste & Sources** | [08](08-online-innertube-sources-and-auth.md) | Full `InnerTube` + `OnlineApi` + `OnlineCache` (5120MB) + `OnlineDownloader`, `AccountAuth` + `MicrogAuth` + `WebLogin` + `AccountDataSync` + `SyncQueue`, `GuestTasteEngine` + `TasteProfileEngine` + `RecommendationEngine`, Online screens, all 6 `MusicSource`s + `SourceResolver` + `SourcesScreen`. |
| **Phase 5** | **Now Playing (14 Layouts), Shaders & Visualizers** | [04](04-now-playing-visualizers-and-shaders.md) | All **14 `PlayerLayoutStyle`s** (Portrait + Landscape), `GestureArtwork` + `PlayerStylePicker`, `LikeCelebrationSlot`, `SquigglySlider`, 5-blob + 4-octave AGSL shaders, ExoPlayer PCM `SpectrumProcessor` + `ArtworkVisualizer` (5 modes), `QualityDetailsSheet`. |
| **Phase 6** | **Lyrics Pipeline & Lyrics UI (12 Styles, Editor, Share)** | [05](05-lyrics-ui-editor-and-pipeline.md) | Wire `Id3SyltReader`, internet gate, user provider order, auto-upgrade; build all **12 `LyricsScreenStyle`s** (incl. real `Arc`), 60fps `WordSyncedLyricText`, `LyricsFollowMotion`, `LyricsShareCard` PNG export, `LyricsEditorSheet`, `LyricsMenuSheet`. |
| **Phase 7** | **48-Slot DSP, AutoEQ & Dual-Player Crossmix** | [06](06-equalizer-dsp-and-crossmix.md) | `LooperAudioProcessor` + 48-slot `EqualizerEngine` + persistence, `AutoEqRepository` speaker bypass & device profiles, `BitPerfectManager`, `InteractiveEqualizerGraph` (3 curves), `DspCard`, dual-ExoPlayer `TransitionDirector` + `CueAnalyzer` + `BeatTracker`. |
| **Phase 8** | **Animated Artwork, Analyze & All 11 Bottom Sheets** | [09](09-animated-artwork-analyze-and-sheets.md) | `AnimatedArtworkService` (Apple/Tidal/YT + `tfdt` rebase + loopback proxy) + `MotionArtworkHost`, full 9-section `AnalyzeScreen`, `AppBottomSheet` + `SheetDragHandle` chevron, `SongOptionsBottomSheet`, `QueueBottomSheet`, `EditSong/Album/Artist`, `AddToPlaylist`, `ApkUpdate`, `SupportUs`. |
| **Phase 9** | **Full Settings Hierarchy, Widgets & In-App Updates** | [10](10-settings-platform-widgets-and-execution-plan.md) | Complete `SettingsRepository` (50+ keys) + `SettingsVisibility` + `SettingsSearch` + all 9 categories & pickers, 12 home widgets fixes, `InAppUpdater` (`github`/`play`), `OrientationPolicy`, `ScreenAwake`, `SystemUiController`. |
| **Phase 10** | **Hardening, Localization, Flavor Parity & QA** | — | Wire `res/values*/strings.xml` (13 locales) into Compose UI removing hardcoded English, verify `assembleGithubDebug` & `assemblePlayRelease`, run Room migration & parser tests, and execute end-to-end ARTEMIS device verification across tabs, gestures, playback, online, widgets, and updates. |

---

## 5. Verification Gate (Final Sign-Off)
1. `./gradlew testGithubDebugUnitTest testPlayDebugUnitTest` passes 100%.
2. `./gradlew assembleGithubDebug assemblePlayRelease` builds both flavors cleanly with zero lint/ProGuard errors.
3. On-device / ARTEMIS verification confirms: 6-step onboarding, 5 navbars, 4 mini-bars + fluid drag, 14 player layouts, 12 lyrics styles + share/editor, 18-band EQ + Crossmix, local + SAF + online + external sources playback, 12 home widgets, and `github` APK update sheet.
