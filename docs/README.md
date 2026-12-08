# LooperKotlin — Full Parity Architecture, UI/UX & Implementation Plan

> **Reference Source**: `/home/hiteshsuthar/projects/looper_music` (Android target — 461 non-generated Dart files under `lib/` + 16 native Android Kotlin/Java files under `android/app/src/`, `github` & `play` flavors)  
> **Target Project**: `/home/hiteshsuthar/projects/LooperKotlin` (Pure Kotlin + Jetpack Compose + Hilt + Room + DataStore + Media3 + OkHttp + AGSL, currently 59 `.kt` files / 12,064 lines)  
> **Scope**: 100% Android feature, UI, UX, motion, data-fetching, audio/DSP, and platform parity (iOS/macOS/Windows/Linux desktop branches excluded).

---

## 1. Documentation File Format Standard

Every chapter under `docs/` uses a uniform, scannable layout for fast lookup and task execution:

1. **Header Block**: Scope, parity status (`Implemented` / `Partial` / `Stub` / `Missing`), dependencies, and target Android flavor impact (`main`, `github`, `play`).
2. **Source → Target File Mapping**: Exact file paths in `looper_music` mapped to existing or new Kotlin files in `LooperKotlin`.
3. **UI & UX Specification**: Exact screen hierarchy, dimensions, typography, colors, icons, motion curves/springs, gesture thresholds, haptics, and all empty/loading/error/landscape states.
4. **Working Logic & Data Fetching Contracts**: Exact Room entities/DAOs, DataStore/JSON keys, API endpoints, caching TTLs, background threading, and playback/service interactions.
5. **Step-by-Step Implementation Checklist**: Ordered atomic tasks with concrete symbol names.
6. **Verification Gate**: Build, unit test, and device/ARTEMIS interaction checks.

---

## 2. Root Project Structure (`LooperKotlin`)

### 2.1 Current Root Layout
```text
LooperKotlin/
├── build.gradle.kts                     # Root Gradle config
├── settings.gradle.kts                  # :app module
├── gradle/libs.versions.toml            # Compose BOM 2025.02, Kotlin 2.1.10, Hilt 2.55, Room 2.6.1, Media3 1.5.1
├── docs/                                # <-- THIS DOCUMENTATION SUITE
└── app/
    ├── build.gradle.kts                 # Flavors: github (online=true), play (online=false); minSdk 29, targetSdk 35
    ├── schemas/                         # Room schema exports (v1.json)
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml      # Permissions, 12 widget receivers, 13 launcher activity-aliases, services
        │   ├── assets/
        │   │   ├── animations/          # loading.json, playing.gif (currently unused)
        │   │   ├── avatars/             # 10 SVGs/PNGs (currently unused)
        │   │   ├── fonts/               # 12 font families (partially loaded)
        │   │   ├── icons/               # ~97 SVGs/PNGs across android/app/launcher/library/player_styles/settings/social (unused)
        │   │   ├── images/              # 15 images incl. about/ (unused)
        │   │   └── shaders/             # Flutter .frag files (unused; AGSL live in LooperShaders.kt)
        │   ├── res/                     # 12 widget XMLs, strings.xml (1616 lines, mostly unused), 12 locales
        │   └── java/com/looper/music/   # 54 Kotlin files (see target reorganization below)
        ├── github/java/com/looper/music/platform/
        │   ├── InAppUpdater.kt          # PackageInstaller sideload (unwired)
        │   └── MicrogAuth.kt            # AccountManager weblogin token bridge (unwired)
        ├── play/java/com/looper/music/platform/
        │   ├── InAppUpdater.kt          # Play Core flexible update
        │   └── MicrogAuth.kt            # Stub ("none")
        └── test/java/com/looper/music/playback/
            └── LrcParserTest.kt
```

### 2.2 Target Modular Package Structure (Fast Management)
Keep the existing `com.looper.music` root and reorganize/expand features cleanly by domain so every screen, state holder, repository, and service is discoverable in one jump:

```text
app/src/main/java/com/looper/music/
├── LooperApplication.kt                 # @HiltAndroidApp
├── LooperTaskService.kt                 # Task-removed cleanup service
├── MainActivity.kt                      # Edge-to-edge, permissions, widget/QuickPlay intents, SAF/MediaStore result launchers
├── QuickPlayActivity.kt                 # Floating ACTION_VIEW audio player
├── PlayerWidgetProvider.kt              # + 11 alias classes for 12 RemoteViews widget layouts
│
├── core/
│   ├── defaults/AppDefaults.kt          # Complete defaults parity (theme, player, lyrics, audio, online, crossmix)
│   ├── motion/                          # NEW: LooperScrollPhysics, ListWave, ReorderLift, ScrollStage, AppRoutes, HoldBloom
│   ├── navigation/                      # NEW: NavRoutes, AppNavigationState, CollectionNavigation
│   ├── preferences/                     # NEW: AppJsonStore (LocalJsonStore equivalent for caches/non-Room prefs)
│   ├── services/                        # GithubUpdateChecker, UpdateService, ApkUpdateNotifier, SupportPrompt, OrientationPolicy
│   └── theme/                           # AppTokens, AppColors, AppFonts, AppIcons, AppAssets, LooperTheme, ArtworkColorExtractor
│
├── di/
│   └── AppModule.kt                     # Room, DataStore, OkHttp, Json, Media3, Repositories, Sources
│
├── data/
│   ├── backup/BackupManager.kt          # v3 JSON + BackupCrypto (PBKDF2 + AES-GCM) + PlaylistFormats (11 formats)
│   ├── db/                              # LooperDatabase (v2+), Entities, Daos, TypeConverters, FTS/queries
│   ├── scanner/                         # LibraryScanner (2-pass), MediaStoreSource, SafFolderService, ArtworkLookup,
│   │                                    # ArtistCatalog, ArtistImageService, ArtworkDownloaderService, MediaStoreWriteService
│   └── settings/SettingsRepository.kt   # Complete AppSettingsState + SettingsVisibility + SettingsSearchIndex
│
├── platform/
│   ├── AudioFocusManager.kt             # Becoming noisy + AudioDeviceCallback (BT resume)
│   ├── AudioOutputInfo.kt               # Device/codec/bit-perfect/Spatializer probe
│   ├── LauncherIcons.kt                 # 13 activity-aliases
│   ├── SecretBox.kt                     # AndroidKeyStore AES-256-GCM
│   ├── TouchHaptics.kt                  # Primitives + waveform haptics + HapticStrength
│   ├── SystemUiController.kt            # NEW: Edge-to-edge bar hiding + ref-counted fullscreen + WakeLock + SystemVolume
│   └── UpdateNotifier.kt                # Update notification channel
│
├── playback/
│   ├── LooperPlaybackService.kt         # Media3 MediaSessionService + dual-player TransitionDirector host + Visualizer attach
│   ├── PlaybackController.kt            # Queue, dynamic radio/local refill, listen tracking, route resume, sleep timer, widgets
│   ├── PlaybackActionDispatcher.kt      # Widget & notification action bridge
│   ├── analyze/AudioHeaderAnalyzer.kt   # Binary header inspector + FFT SpectrogramEngine
│   ├── crossmix/                        # NEW: CrossmixSettings, CueAnalyzer, BeatTracker, TransitionPlanner, TransitionDirector, VolumeFader
│   ├── dsp/                             # EqualizerEngine (48-slot + DynamicsProcessing + AudioProcessor), AutoEqRepository, BitPerfectManager, AudioNormalization
│   └── lyrics/                          # LyricsProviders (21), LyricsParsers (7), LyricsCache, LrcParser, TimedLyrics, MusicBrainzIsrc
│
├── features/
│   ├── analyze/                         # AnalyzeEngine (listening stats, listenScore, streaks, 7x4 heatmap, genres)
│   ├── artwork/                         # AnimatedArtworkService (Apple/Tidal/YT), YoutubeVideoProxy, MotionArtworkHost
│   ├── microg/                          # AccountAuth, AuthStore, SapisidHasher, GoogleWebLoginActivity
│   ├── online/                          # InnerTubeClient, Parsers, StreamResolver, OnlineCache, OnlineApi, OnlineDownloader,
│   │                                    # AccountDataSync, SyncQueue, YtmActivity, OfflineOnlineResolver, GuestTasteEngine,
│   │                                    # GuestFeedService, TasteProfileEngine, RecommendationEngine, NotInterestedStore, SongTraits
│   └── sources/                         # MusicSource, SourceRegistry, SourceResolver, TrackMatcher, FlacProbe, UrlPolicy,
│                                        # SecretStore, SourceCache, AddonSource, JellyfinSource, SubsonicSource, JioSaavnSource, MonochromeSource, YouTubeSource
│
└── ui/
    ├── LooperApp.kt                     # Root host, RecedingPage, SheetBackdrop, NavHost, Welcome gate, FluidMusicBar overlay
    ├── MainViewModel.kt                 # Facade or split feature ViewModels (HomeVM, LibraryVM, PlayerVM, LyricsVM, EqVM, OnlineVM, SettingsVM)
    ├── welcome/                         # NEW: WelcomeScreen (6 steps), SetupKit, FirstScanStage, SetupExitTransition, TasteSetupScreen
    ├── shell/                           # NEW: 5 Navbars (Premium, Classic, Capsule, Minimal, Dock), FluidPlayerMotion, MiniPlayerContent (4 styles), BlurredBackgroundArt
    ├── components/                      # SongRow (bouncy tap, playback overlay, multi-select, lyric snippet), LargeTabHeader, FastScroller,
    │                                    # AppRefreshIndicator, FilterPill, SelectedAvatar, RecentSongPills, GenreCard, EnrichmentIndicator
    ├── shaders/LooperShaders.kt         # AGSL shaders (5-blob player_gradient + 4-octave ambient_noise)
    ├── player/                          # All 14 PlayerLayoutStyles (Portrait + Landscape), ExpressiveShapes, GestureArtwork, PlayerStylePicker,
    │                                    # FavoriteButton + LikeCelebration, SegmentedUtilityRow, ExtrasMenu, SquigglySlider, ArtworkVisualizer,
    │                                    # QualityBadge + QualityDetailsSheet, NowPlayingSongSheet, SleepTimerClock
    ├── lyrics/                          # All 12 LyricsScreenStyles, LyricsStyledChrome, AdvancedLyricRenderer, WordSyncedLyricText,
    │                                    # LyricsFollowMotion, LyricsSelectionToolbar, LyricsShareCard, LyricsEditorSheet, LyricsMenuSheet
    ├── equalizer/                       # InteractiveEqualizerGraph (3-curve), EqualizerSliderTrack, PresetChips, DspCard, HeadphoneCorrectionCard, CustomFilterInput, AudioCapabilitiesSheet
    ├── screens/
    │   ├── home/                        # HomeScreen, HomeHero (4 cards), HomeSections, HoldBloom, HomeReorder
    │   ├── songs/                       # SongsScreen, SortMenuSheet, MultiSelectBar
    │   ├── library/                     # LibraryScreen, LibraryPins, AlbumsGrid, ArtistsGrid, GenresGrid, FoldersList, SmartViews, PlaylistView, CollectionDetailScreen
    │   ├── search/                      # SearchScreen, TypingTitle, SearchIdle, SearchResults, OnlineSearchSliver, SourceSearchSliver
    │   ├── online/                      # OnlineCollectionScreen, OnlineViewAllScreen, TasteProfilesScreen, AccountManagementScreen, SourcesScreen
    │   ├── songinfo/                    # SongInfoScreen, AudioAnalysisCard, SpectrogramView
    │   ├── analyze/                     # AnalyzeScreen + 8 chart/card components
    │   └── settings/                    # SettingsScreen, SettingsCategoryScreen, SettingsSearch, all tile/picker/dialog components
    └── sheets/                          # AppBottomSheet, SheetDragHandle, SongOptionsBottomSheet, QueueBottomSheet, SongDetailsBottomSheet,
                                         # AddToPlaylistSheet, EditSong/Album/ArtistSheets, ApkUpdateSheet, SupportUsSheet
```

---

## 3. Documentation Chapters & Master Gap Matrix

> **Fast Root Code & Visual Design Lookup**: Start with **[00-root-code-design-reference.md](00-root-code-design-reference.md)** for the complete root path mapping (`looper_music` ↔ `LooperKotlin`) plus 100% exact numeric measurements, hex colors, gradients, typography, and layout specs for every screen and style.

| Doc | File | Current `LooperKotlin` Baseline | Target Full Parity Scope |
| --- | --- | --- | --- |
| **00** | [00-root-code-design-reference.md](00-root-code-design-reference.md) | Root source paths + partial Compose UI | Complete root file locator (`lib/`, `android/`, `assets/`, `shaders/`) + 100% exact dp/hex/gradient/typography specs for all navbars, mini-bars, 14 players, 12 lyrics, tabs, EQ, and welcome |
| **01** | [01-design-system-motion-and-ux.md](01-design-system-motion-and-ux.md) | `AppTokens.kt`, `AppFonts.kt` (partial weights), `LooperTheme.kt` (no vibrancy UI, local-only art extract), `TouchHaptics.kt` | Full tokens, 12 fonts + variable headline + `-2%` tracking, SVG `AppIcons`, `AppAssets` Lottie/GIF, HCT vibrancy, 12% rubber-band overscroll, `ListWave`, `ReorderLift`, `ScrollStage`, `drillRoute`/`riseRoute`, `SheetBackdropBlur` |
| **02** | [02-navigation-shell-welcome-and-onboarding.md](02-navigation-shell-welcome-and-onboarding.md) | 1-screen audio prompt, manual `SubRoute` enum, 1 M3 `NavigationBar` (3 tabs), static `MiniPlayerBar` | 6-step `WelcomeScreen` + `TasteSetupScreen` + `HomeReveal`, typed back-stack + predictive back, **5 Navbar styles**, **4 MusicBar styles** + 120Hz `FluidPlayerMotion` + horizontal swipe skip + `RecedingPage` |
| **03** | [03-home-songs-library-and-search-tabs.md](03-home-songs-library-and-search-tabs.md) | Basic `HomeScreen`, `SongsScreen`, `LibraryScreen` (no-op pills), basic `Search` | `HomeHero` 4-card carousel, 10 ordered sections + Online shelves, 4s `HoldBloom` reorder, `FastScroller`, 9-mode sort, multi-select batch actions, `LibraryPins`, Category grids + `FilterPill`, full `CollectionDetail`, `TypingTitle` Search, `SongInfoScreen` + FFT `SpectrogramView` |
| **04** | [04-now-playing-visualizers-and-shaders.md](04-now-playing-visualizers-and-shaders.md) | 4 consolidated layouts for 14 enum styles, 3-blob AGSL, no gestures, no visualizer, non-interactive `QualityPill` | Distinct Portrait & Landscape for all **14 `PlayerLayoutStyle`s**, `GestureArtwork` + `PlayerStylePicker`, `LikeCelebrationSlot`, `Studio` volume/auto-hide, `SquigglySlider` + `ProgressBarStyle`, 5-blob + 4-octave AGSL shaders, `ArtworkVisualizer` (5 modes), `QualityDetailsSheet` |
| **05** | [05-lyrics-ui-editor-and-pipeline.md](05-lyrics-ui-editor-and-pipeline.md) | `StyledLyricsScreen` (Arc unimplemented, no plain lyrics), 21 providers + 7 parsers (`Id3SyltReader` unwired), no editor/share | All **12 `LyricsScreenStyle`s** + styled chrome, 60fps word-wipe & glow + duet + translation/romanization + plain text, `LyricsFollowMotion`, multi-line selection + PNG `LyricsShareCard`, `LyricsEditorSheet`, `LyricsMenuSheet`, `Id3SyltReader` + `MusicBrainzIsrc` + provider customization |
| **06** | [06-equalizer-dsp-and-crossmix.md](06-equalizer-dsp-and-crossmix.md) | `EqualizerEngine` (18-band + 1-band MBC + Limiter; slots 19–45 ignored; in-memory only), basic `EqualizerScreen`, zero Crossmix | Full 48-slot DSP + `AudioProcessor` effects + DataStore/per-song persistence, `AutoEqService` speaker bypass & device profiles, `BitPerfectManager`, `InteractiveEqualizerGraph` (3 curves + snap), `DspCard`, `CustomFilterInput`, full dual-player `Crossmix` (`CueAnalyzer`, `BeatTracker`, `TransitionDirector`) |
| **07** | [07-database-scanning-storage-and-backup.md](07-database-scanning-storage-and-backup.md) | Room v1 (unused columns), `LibraryScanner` (Album/Artist `artPath` null bug, no SAF), unencrypted export-only `BackupManager` | Room v2 + FTS/reactive queries, `AppJsonStore`, 3-source scanner (FS + MediaStore + SAF), fixed 2-pass art enrichment + iTunes/Deezer fetchers, `MediaStoreWriteService` tag editing/rename/batch delete w/ `RecoverableSecurityException`, full v3 encrypted backup + 11 playlist importers |
| **08** | [08-online-innertube-sources-and-auth.md](08-online-innertube-sources-and-auth.md) | `InnerTubeClient` (`searchSongs` only), `StreamResolver` (download unused), unwired `MusicSources`, unwired `MicrogAuth`/`WebLogin` | Full `InnerTube` + `OnlineApi` + `OnlineCache` (5120 MB) + `OnlineDownloader`, `AccountDataSync` + `SyncQueue` + `MicrogAuth`/`WebLogin`, `GuestTasteEngine` + `TasteProfileEngine` + `RecommendationEngine`, Online screens, all 6 `MusicSource`s + `SourceResolver` + `SourcesScreen` |
| **09** | [09-animated-artwork-analyze-and-sheets.md](09-animated-artwork-analyze-and-sheets.md) | Unused `AnimatedArtworkService`, partial `AnalyzeScreen`, basic queue sheet & sleep dialog | `AnimatedArtworkService` (Apple/Tidal/YT + `tfdt` MP4 rebase + Media3 video host), full `AnalyzeScreen` (9 sections, 2-col layout), all 11+ modal/draggable bottom sheets (`SongOptionsBottomSheet`, `QueueBottomSheet`, `EditSong/Album/Artist`, `AddToPlaylist`, `ApkUpdateSheet`, `SupportUsSheet`) |
| **10** | [10-settings-platform-widgets-and-execution-plan.md](10-settings-platform-widgets-and-execution-plan.md) | 12 of 31 DataStore settings wired, basic `SettingsScreen`, 12 widgets (cold-start & `https://` art bugs), unwired `InAppUpdater` | All 9 Settings categories + `SettingsVisibility` + `SettingsSearch` + all pickers/sliders, `AudioFocusManager` BT resume, `AudioOutputInfo` sheet, fixed 12 widgets + `QuickPlayActivity`, wired `InAppUpdater` (`github`/`play`), **Phase 0–10 Execution Plan** |
