"""Chapter definitions for gen_docs.py: titles, scope text, porting rules,
which Dart files go where, and where each old docs section moved."""

P = "app/src/main/java/com/looper/music"

GLOBAL_RULES = """\
**Global constraints (apply to every doc):**

- Reference app: `/home/hiteshsuthar/projects/looper_music` (Flutter, Android target only; desktop/iOS branches such as `Platform.isWindows`, `desktopUiScale` *on desktop*, `defaultDesktopHomeSectionOrder` are out of scope; their Android counterparts are in scope).
- Target app: `/home/hiteshsuthar/projects/LooperKotlin`: Kotlin 2.1, Jetpack Compose (BOM 2025.02) + Material3, Hilt, Room, DataStore, Media3, OkHttp, kotlinx-serialization, Coil 3 (+svg), Lottie, Palette, jaudiotagger; `minSdk 29`, `targetSdk 35`, `applicationId com.looper.kotlin.music`, flavors `github` (online on) and `play` (online off).
- **Values are copied, never estimated.** Every number, color, duration, curve, string and default in these docs comes from the Dart line cited next to it. If a doc and the Dart source disagree, the Dart source wins; then fix `docs/tools/chapters.py` and regenerate.
- Android `.s` / `.ts` scale: `value.s = value * 0.85` (dp), `value.ts = value * 0.85` (sp), `value.sp = value * 0.7` (`lib/core/utils/ui_utils.dart`). Define these once in `core/theme` and use them wherever the Dart code uses `.s`/`.ts`/`.sp`.
- One Dart public widget → one `@Composable` with the same name (drop a leading `Android`); one Riverpod notifier → one `@HiltViewModel` or a `@Singleton` repository; one Isar collection → one Room entity; `LocalJsonStore` key → `AppJsonStore` key with the same name.
- Every persisted setting keeps the Dart field name as its DataStore key, so backups and migrations line up.
- Strings go to `res/values*/strings.xml`; never hard-code user-visible English except where the Dart code does (e.g. style names drawn into artwork).
"""

CHAPTERS = [
    dict(num=0, slug="index-and-how-to-use", title="Index & how to use this doc set", kt=P, extra="section_counts", intro="""
This doc set is the full plan for porting **looper_music** (Flutter) into **LooperKotlin** (native Kotlin + Compose), leaving nothing out. Docs `02`–`30` each cover one area of the app and list **every Dart file** in that area. For each file they give every declaration, enum value, string, effect (blur, gradient, shadow, shader), motion value (duration, curve, spring), haptic, route or sheet, URL, storage key and design value (color, spacing, radius, type, size), each with its line number. Docs `31`–`33` are cross-cutting indexes of the same data. `01` is the ordered execution plan and `34` is the acceptance gate.

**How to work from it**

1. Pick the next task in [01-execution-plan.md](01-execution-plan.md). It names the docs it covers.
2. Open each named doc and work file by file through section 5 (*File-by-file inventory*). Port the declarations, then go through every effect, motion, haptic and design-value line and reproduce it exactly.
3. Tick the three checkboxes under each file only once you have compared it on a device against the Flutter build.
4. Run `python3 docs/tools/gen_docs.py`. The **Kotlin** columns update (`❌ missing` → `✅`). The task is done when its docs show no ❌ left, except for rows marked out of scope.
5. Pass the gate in [34-verification-qa-and-acceptance.md](34-verification-qa-and-acceptance.md).

**Figma references:** `docs/Now_Playing_screen/`, `docs/Lyrics_screen/`, `docs/Music_bar/` hold the SVG design frames the Dart layouts were built from; use them for the side-by-side checks.

**Legend:** `✅ path` means the declaration exists in Kotlin under the same name. `≈ path` means it exists under a near name (an `Android` prefix or `Widget` suffix dropped), so check it is really the same thing. `❌ missing` means it still has to be written. `— private` means a Dart private helper; fold it into the composable that owns it. A ✅ only means the name exists, not that the port matches; the checkboxes and doc 34 cover that.

**Regenerate:** `python3 docs/tools/gen_docs.py [/path/to/looper_music]`. The script aborts if any Dart file, legacy doc section or pubspec dependency has no home, which is how the set stays complete.

""" + GLOBAL_RULES),

    dict(num=1, slug="execution-plan", title="Execution plan (phases, tasks, gates)", kt=P, intro="""
> **For agentic workers:** REQUIRED SUB-SKILL: use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to carry out this plan task by task. Steps use checkboxes (`- [ ]`) for tracking.

**Goal:** LooperKotlin becomes a feature-, pixel-, motion- and data-identical native port of looper_music for Android.

**Architecture:** single `:app` module, packages by domain (`core/`, `data/`, `playback/`, `features/`, `platform/`, `ui/`). Repositories and engines are Hilt singletons; screens are Compose with feature ViewModels exposing `StateFlow`; playback lives in a Media3 `MediaSessionService`.

**Tech stack:** see the global constraints below and the dependency mapping in [02](02-architecture-build-and-dependencies.md).

**Spec:** docs `02`–`33` (generated from the source, so the source is the spec).

**Build/test command (every task):**
`JAVA_HOME=/opt/android-studio/jbr ./gradlew testGithubDebugUnitTest testPlayDebugUnitTest assembleGithubDebug assemblePlayDebug -Pksp.incremental=false --console=plain` → `BUILD SUCCESSFUL`.

**Definition of done for every task:**
- [ ] Every file section in the task's docs ported, with all three checkboxes ticked.
- [ ] `python3 docs/tools/gen_docs.py` shows no ❌ in the task's docs (or a written reason next to the row).
- [ ] Unit tests listed in the task pass; the build command above passes for both flavors.
- [ ] Side-by-side device check (doc 34 §2) for every screen in the task.
- [ ] One commit per task: `feat(<area>): port <docs NN-MM> to parity`.

## Phases & tasks

### Phase 0 — Foundations (blocks everything)
- [ ] **T0.1 Build & dependencies** ([02](02-architecture-build-and-dependencies.md)): mirror the flavors, SDK levels, manifest permissions and every dependency in the mapping table. Test: both flavors assemble.
- [ ] **T0.2 Design system** ([03](03-design-system-theme-colors-fonts.md)): `AppTokens`, `AppColors`, all 12 font families + weights, `.s/.ts/.sp`, `AppIcons` (SVG via Coil), artwork color extraction, HCT vibrancy, UI scale steps. Test: `ArtworkColorsTest` (same input bitmap → same ARGB as Dart), `UiScaleStepsTest`.
- [ ] **T0.3 Motion & haptics** ([04](04-motion-scroll-physics-and-haptics.md)): `FlutterCurves.kt` table, rubber-band overscroll, list wave, reorder lift, scroll stage, drill/rise routes, `TouchHaptics` with every named effect. Test: `RubberBandTest` (12% resistance values), curve control-point table test.
- [ ] **T0.4 Settings model** ([26](26-settings-model-defaults-and-visibility.md)): every `AppSettings` field as a DataStore key with the Dart default, `AppDefaults` complete, `SettingsVisibility`, `HomeOrder`, `ProgressBarStyle`, `QualityBadgeStyle`, `ArtworkVisualizerStyle`. Test: `SettingsDefaultsTest` asserts every default equals the table value.
- [ ] **T0.5 Database & storage** ([18](18-database-models-storage-and-backup.md)): Room entities for Song/Album/Artist/PlayEvent/Playlist with every field, migrations, `AppJsonStore`, backup v3 + crypto, import/export. Test: round-trip backup with password; wrong password throws `BackupPasswordException`.

### Phase 1 — Library data & playback core
- [ ] **T1.1 Scanner, artwork, metadata writes** ([19](19-library-scanning-artwork-and-metadata.md)). Test: scanner fixture folder → expected song/album/artist counts; artPath set for albums and artists.
- [ ] **T1.2 Playback engine & queue** ([15](15-playback-engine-queue-and-audio-services.md)): service, notifier logic, listen tracking, maintenance, audio focus, normalization, metadata, quality check. Test: queue ops (shuffle/repeat/move/remove) unit tests; resume position restore.
- [ ] **T1.3 EQ & DSP engine** ([16](16-equalizer-dsp-and-audio-lab.md), engine half). Test: preset → band gains table; per-song persistence.
- [ ] **T1.4 Crossmix** ([17](17-crossmix-transitions.md)). Test: `TransitionPlanner` cue points for fixture PCM; fader curve values.
- [ ] **T1.5 Lyrics pipeline** ([14](14-lyrics-providers-formats-and-pipeline.md)): all providers in the default order, all format parsers, cache, search, selection. Test: one parser test per format with the Dart test fixtures where they exist.

### Phase 2 — Shell & first run
- [ ] **T2.1 Shell, navigation, 5 navbars, 4 music bars, fluid player motion** ([06](06-shell-navigation-navbars-and-music-bar.md)).
- [ ] **T2.2 Common widgets** ([05](05-common-widgets-and-building-blocks.md)).
- [ ] **T2.3 Welcome / onboarding / taste setup** ([07](07-welcome-onboarding-and-first-scan.md)).

### Phase 3 — Tabs & collections
- [ ] **T3.1 Home** ([08](08-home-tab.md)) · **T3.2 Songs** ([09](09-songs-tab.md)) · **T3.3 Library, categories, collection detail, playlists, queue view** ([10](10-library-tab-collections-and-playlists.md)) · **T3.4 Search** ([11](11-search-tab.md)).

### Phase 4 — Player experience
- [ ] **T4.1 Now Playing: all player styles, backgrounds, shaders, visualizers, progress bars, quality badge** ([12](12-now-playing-player.md)).
- [ ] **T4.2 Lyrics UI: all styles, chrome, editor, share card** ([13](13-lyrics-screen-styles-editor-and-share.md)).
- [ ] **T4.3 Equalizer UI** ([16](16-equalizer-dsp-and-audio-lab.md), UI half).
- [ ] **T4.4 Sheets & dialogs** ([25](25-bottom-sheets-dialogs-and-shared-android-widgets.md)).
- [ ] **T4.5 Song info, audio analysis, animated artwork** ([23](23-song-info-audio-analysis-and-animated-artwork.md)).

### Phase 5 — Online (github flavor)
- [ ] **T5.1 InnerTube, feeds, taste, online screens** ([20](20-online-youtube-music.md)) · **T5.2 microG / Google auth** ([21](21-microg-google-account-auth.md)) · **T5.3 External sources** ([22](22-external-sources.md)). Test: parser tests against saved InnerTube JSON responses; `play` flavor has no network calls into these features.

### Phase 6 — Insights, settings, platform
- [ ] **T6.1 Analyze dashboard** ([24](24-analyze-listening-insights.md)).
- [ ] **T6.2 Settings UI: every category, tile, picker, preview, search** ([27](27-settings-screens-tiles-and-search.md)).
- [ ] **T6.3 Platform: widgets, QuickPlay, launcher icons, updates, system UI, wake lock, refresh rate** ([28](28-android-platform-native-widgets-and-updates.md)).
- [ ] **T6.4 Assets & localization** ([29](29-assets-fonts-icons-and-shaders.md), [30](30-localization-all-strings.md)): every asset copied, every string in all 14 locales.

### Phase 7 — Cross-cutting sweeps & release
- [ ] **T7.1 Effects sweep** ([31](31-index-blur-glass-gradients-shadows-shaders.md)): walk the index and confirm every line on device.
- [ ] **T7.2 Motion & haptics sweep** ([32](32-index-motion-durations-curves-springs-haptics.md)).
- [ ] **T7.3 Network, storage & channel sweep** ([33](33-index-network-storage-keys-and-channels.md)).
- [ ] **T7.4 Acceptance** ([34](34-verification-qa-and-acceptance.md)): full gate on a real device, both flavors; update `docs/HANDOVER.md`.

**Order rules:** Phase 0 before anything else. Inside a phase, tasks can run in parallel unless one consumes another's interface (T1.2 before T1.3/T1.4; T2.1 before Phase 3/4 screens). Every ViewModel reads settings only through `SettingsRepository` from T0.4.

## Review focus (most likely to bite a user, with no direct test above)
1. **Upgrading old data:** a field that was null or NaN in Isar must read back as the documented default (see the notes column in doc 26). Test: `SettingsDefaultsTest.missingKeysReturnDefaults`.
2. **Blur off / low-end devices:** with the disable-blur setting on, or below API 31, every blur in doc 31 must fall back to its non-blur fill color, never to a transparent hole. Test: a screenshot test per navbar/music-bar style with blur on and off.
3. **Process death mid-song:** queue, index and position must restore (`lastQueueSongIds`, `lastQueueIndex`, `lastPositionMs`). Test in T1.2.
4. **`play` flavor:** online, microG and update-sideload code must not be reachable. Test: a flavor unit test asserting `BuildConfig.ONLINE == false` hides the online tiles in doc 27.
5. **Locale & RTL (Arabic):** every screen stays laid out correctly in `ar`. Covered by doc 34 §3 run in Arabic.
""" + "\n" + GLOBAL_RULES),

    dict(num=2, slug="architecture-build-and-dependencies", title="Architecture, build, dependencies & app bootstrap", kt=P, extra="section_deps", intro="""
Covers the app's entry point (`main.dart`), utilities (`core/utils`), app-wide services (logging, crash reporting, memory) and the map from every pubspec dependency to its Kotlin replacement. `main.dart` boot order (DB open → settings load → theme → orientation/refresh-rate → runApp) becomes `LooperApplication.onCreate` plus `MainActivity.onCreate` in the same order.
""", rules=["Riverpod providers → Hilt `@Provides` in `di/AppModule.kt`; keep provider names as function names so they are easy to grep.",
            "`appambit_sdk_flutter` crash/analytics: only port it if the user wants telemetry; otherwise keep `ActivityLog` local logging (doc row says which).",
            "`core/utils/activity_log.dart` → `core/services/ActivityLog.kt`; it is exported by the Backup & Logs settings tile, so the file format must match."]),

    dict(num=3, slug="design-system-theme-colors-fonts", title="Design system: theme, colors, fonts, scale", kt=f"{P}/core/theme", extra="section_tokens", intro="""
Tokens, the color palette, OLED vs warm-dark surfaces, dynamic artwork colors and vibrancy, accent colors, the 12 font families with letter spacing and weight offset, UI scale steps, and responsive helpers.
""", rules=["Font weight offset and letter spacing settings apply app-wide **except** where the Dart code locks them (settings use DM Sans, no offset; home display uses Stack Sans Text).",
            "Artwork colors must come out identical: port `artwork_colors.dart` math exactly (do not swap in Palette defaults); Palette may only supply the raw swatches the Dart code reads."]),

    dict(num=4, slug="motion-scroll-physics-and-haptics", title="Motion system, scroll physics & haptics", kt=f"{P}/core/motion", intro="""
Rubber-band overscroll, momentum scroll, list wave, reorder lift, scroll stage, route transitions, and the haptics service and haptic snackbar.
""", rules=["All overscroll in the app goes through one `LooperOverscrollEffect`; never mix it with the default stretch.",
            "Haptic calls fire on the same gesture phase as in Dart (down vs up vs threshold crossing)."]),

    dict(num=5, slug="common-widgets-and-building-blocks", title="Common widgets & building blocks", kt=f"{P}/ui/components", intro="""
Shared widgets used across screens: artwork image loading, loaders and skeletons, refresh indicator, fast scroller, filter pill, scrolling text, highlighted text, favorite button, playback overlay, queue toggles, avatars and so on.
""", rules=["`optimized_image` / `cover_resize_image` → Coil `AsyncImage` with the same decode size cap and the same placeholder/error widgets.",
            "`desktop_ui_scale` / `player_scale` keep their Android branches only."]),

    dict(num=6, slug="shell-navigation-navbars-and-music-bar", title="Shell, navigation, 5 navbars, 4 music bars & fluid player", kt=f"{P}/ui/shell", intro="""
The main screen shell, back-stack and collection navigation, player expand/collapse state, all navbar styles, all music-bar styles, the 120 Hz fluid player motion, the blurred background art, smooth blur and the bottom scrim.
"""),
    dict(num=7, slug="welcome-onboarding-and-first-scan", title="Welcome, onboarding, taste setup & first scan", kt=f"{P}/ui/welcome", intro="""
First-run flow: welcome steps, permission prompts, community step, taste setup (online), first scan stage, exit transition into home, and the setup kit design.
"""),
    dict(num=8, slug="home-tab", title="Home tab", kt=f"{P}/ui/screens/home", intro="""
Home hero cards, top bar, ordered sections (`defaultHomeSectionOrder`), hold-to-bloom reorder, genre cards, recent pills, home design kit, and the online shelves shown on Home.
"""),
    dict(num=9, slug="songs-tab", title="Songs tab", kt=f"{P}/ui/screens/songs", intro="""
Songs list, song tile, sort sheet, large tab header, shuffle button and multi-select.
"""),
    dict(num=10, slug="library-tab-collections-and-playlists", title="Library tab, categories, collection detail, playlists & queue view", kt=f"{P}/ui/screens/library", intro="""
Library hub with pins, the albums/artists/genres/folders/playlists category screens, smart views, collection detail (album/artist/playlist/folder/genre), library grids, playlist view, queue view and the library providers.
"""),
    dict(num=11, slug="search-tab", title="Search tab", kt=f"{P}/ui/screens/search", intro="""
Search header with typing title, idle state (recent searches), local, online and source result slivers, result widgets and actions.
"""),
    dict(num=12, slug="now-playing-player", title="Now Playing: every player style, background, shader, visualizer & control", kt=f"{P}/ui/player", intro="""
The expanded player: every `PlayerLayoutStyle` in portrait and landscape, backgrounds (art blur, gradient shader, fluid ambient noise, immersive), gesture artwork, style picker, favorite and like celebration, segmented utility row, progress bars (squiggly, premium), quality badge and details sheet, artwork visualizer, spectrum, and the animated play/pause icon.
""", rules=["Shaders: port both `.frag` files to AGSL line for line (source in doc 29); below API 33 use the Dart fallback gradient where one exists, else a static linear gradient of the same colors.",
            "Every layout keeps its design canvas and scale factor (402×874, 390×844, 411.43×891.43): compute `s` exactly as Dart does."]),
    dict(num=13, slug="lyrics-screen-styles-editor-and-share", title="Lyrics screen: all styles, chrome, rendering, editor & share card", kt=f"{P}/ui/lyrics", intro="""
Lyrics screen and every `LyricsScreenStyle`, styled chrome, style picker, advanced lyric line rendering (word wipe, glow, blur of inactive lines, duet, translation, romanization), follow motion, selection and share card, lyrics editor sheets, and the gesture tutorial.
"""),
    dict(num=14, slug="lyrics-providers-formats-and-pipeline", title="Lyrics providers, formats & pipeline", kt=f"{P}/playback/lyrics", intro="""
Every lyrics provider in `defaultLyricsProviderOrder`, every format parser, the fetcher/service/cache, LRC parser, lyric models, and the lyrics, search and selection notifiers.
""", rules=["Provider order, timeouts and the misses cache (`online_lyrics_misses_cleaned_v1`, `lyrics_all_on_v1`) must match; every provider is in doc 33's URL table."]),
    dict(num=15, slug="playback-engine-queue-and-audio-services", title="Playback engine, queue & audio services", kt=f"{P}/playback", intro="""
Audio service (mpv → Media3 ExoPlayer), player setup, playback notifier/state, listen tracking, maintenance, online hooks, related songs, audio focus, normalization, metadata, quality check, device audio info, audio analyzer, volume fader.
""", rules=["mpv-specific options with no ExoPlayer equivalent: implement the audible behavior (gapless, ReplayGain, pitch/speed) with Media3 `AudioProcessor`s; note any true gap in the file's row."]),
    dict(num=16, slug="equalizer-dsp-and-audio-lab", title="Equalizer, DSP engine, AutoEQ, bit-perfect & audio lab", kt=f"{P}/ui/equalizer", intro="""
Equalizer screen and all its parts (interactive graph, curve math and painter, slider track, preset chips, DSP card, headphone correction, custom filter input, capabilities sheet, mode dialog), the equalizer notifier/state, the `audio_dsp` slot array, AutoEQ, bit-perfect manager and normalization settings.
"""),
    dict(num=17, slug="crossmix-transitions", title="Crossmix transitions", kt=f"{P}/playback/crossmix", intro="""
Crossmix models, cue analysis, beat tracking, transition planning and the transition director driving two players.
"""),
    dict(num=18, slug="database-models-storage-and-backup", title="Database models, local storage, backup & import/export", kt=f"{P}/data/db", extra="section_db_model", intro="""
Isar models → Room, the DB service, `LocalJsonStore` → `AppJsonStore`, backup crypto, import/export of backups and playlists, and the library domain helpers.
"""),
    dict(num=19, slug="library-scanning-artwork-and-metadata", title="Library scanning, artwork & metadata writing", kt=f"{P}/data/scanner", intro="""
File-system, MediaStore and SAF scanning, enrichment passes, artist catalog/names, artist images, artwork download, MediaStore writes (tag edit, rename, delete) and storage access.
"""),
    dict(num=20, slug="online-youtube-music", title="Online: YouTube Music (InnerTube), feeds, taste & online screens", kt=f"{P}/features/online", intro="""
InnerTube client and parsers, streams, cache, downloader, account sync, guest feed and taste engines, recommendations, not-interested store, online settings tiles, collection/view-all/taste-profile screens and shelf styles. `github` flavor only.
"""),
    dict(num=21, slug="microg-google-account-auth", title="microG / Google account auth", kt=f"{P}/features/microg", intro="""
Account auth, auth store, SAPISID hashing, web login screen and account screens.
"""),
    dict(num=22, slug="external-sources", title="External music sources", kt=f"{P}/features/sources", intro="""
Source registry and resolver, track matcher, secret store, source cache, and each source (addon, Jellyfin, Subsonic, JioSaavn, Monochrome, YouTube) plus the sources UI.
"""),
    dict(num=23, slug="song-info-audio-analysis-and-animated-artwork", title="Song info, audio analysis & animated artwork", kt=f"{P}/ui/screens/songinfo", intro="""
Song info screen, the audio analysis engine/widget/info card, spectrogram, and animated artwork (Apple/Tidal/YouTube motion covers, Apple web token, video proxy).
"""),
    dict(num=24, slug="analyze-listening-insights", title="Analyze: listening insights dashboard", kt=f"{P}/ui/screens/analyze", intro="""
Analyze engine (scores, streaks, heatmap, genres) and every dashboard widget.
"""),
    dict(num=25, slug="bottom-sheets-dialogs-and-shared-android-widgets", title="Bottom sheets, dialogs & shared Android widgets", kt=f"{P}/ui/sheets", intro="""
App bottom sheet chrome (backdrop blur, drag handle), every sheet (song options, add to playlist, edit song/album/artist, sort menu, sleep timer, APK update, support us, queue, song details) and the shared Android widgets (premium section, empty/loading views, skeletons, enrichment indicator, dice button).
""", rules=["Sheet backdrop blur follows the 'always blur sheets' and sheet blur intensity settings (doc 26)."]),
    dict(num=26, slug="settings-model-defaults-and-visibility", title="Settings model: every field, default & visibility rule", kt=f"{P}/data/settings", extra="section_settings_model", intro="""
Every persisted setting with its type, its default (resolved through `AppDefaults`) and its notes, plus all `AppDefaults` constants, the settings notifier (every setter) and the settings domain helpers.
"""),
    dict(num=27, slug="settings-screens-tiles-and-search", title="Settings UI: categories, every tile, pickers, previews & search", kt=f"{P}/ui/screens/settings", extra="section_settings_ui", intro="""
Settings root view, category screen, account view, settings search, every tile widget, every picker sheet (avatar, artwork visualizer, lyrics services, progress bar style, quality badge), dialogs, previews and shared tile widgets.
"""),
    dict(num=28, slug="android-platform-native-widgets-and-updates", title="Android platform: native code, home-screen widgets, QuickPlay, updates & system UI", kt=f"{P}/platform", extra="section_native", intro="""
Native Kotlin from `android/app/src` (MainActivity, QuickPlayActivity, widgets, launcher icons, haptics, secret box, audio focus/info, update notifier, flavor-specific microG/in-app update), every manifest component and resource, and the Dart services for updates, screen awake, orientation, system navigation bar and the support prompt.
"""),
    dict(num=29, slug="assets-fonts-icons-and-shaders", title="Assets, fonts, icons & shaders", kt="app/src/main/assets", extra="section_assets", intro="""
Every asset file with where it is used, every font declaration, and the full source of both fragment shaders.
"""),
    dict(num=30, slug="localization-all-strings", title="Localization: every string in every locale", kt="app/src/main/res", extra="section_l10n", intro="""
All 14 locales and every English key with its usage count.
"""),
    dict(num=31, slug="index-blur-glass-gradients-shadows-shaders", title="Index: every blur, glass, gradient, shadow & shader", kt=P, extra="section_effects", intro="""
Cross-cutting index of every visual effect in the app, grouped by file, with the doc that owns it.
"""),
    dict(num=32, slug="index-motion-durations-curves-springs-haptics", title="Index: every duration, curve, spring, tween & haptic", kt=P, extra="section_motion", intro="""
Cross-cutting index of every motion value and haptic call.
"""),
    dict(num=33, slug="index-network-storage-keys-and-channels", title="Index: network endpoints, storage keys & platform channels", kt=P, extra="section_network", intro="""
Every URL the app talks to, every local JSON store key, and every Flutter platform channel with the methods it calls.
"""),
    dict(num=34, slug="verification-qa-and-acceptance", title="Verification, QA & acceptance gate", kt=P, intro="""
## 1. Automated gate (every task)
- [ ] `JAVA_HOME=/opt/android-studio/jbr ./gradlew testGithubDebugUnitTest testPlayDebugUnitTest assembleGithubDebug assemblePlayDebug -Pksp.incremental=false --console=plain` → `BUILD SUCCESSFUL`.
- [ ] `python3 docs/tools/gen_docs.py` runs clean, and the task's docs show no unexplained ❌.
- [ ] `adb -s <serial> install -r app/build/outputs/apk/github/debug/app-github-debug.apk` succeeds.

## 2. Side-by-side device check (every screen)
Install the Flutter build (`looper_music`, `flutter build apk --flavor github`) and the Kotlin build on the same device with the same music folder.
- [ ] Same screen, same state, screenshots at the same moment: layout, colors, blur and type match. Use the doc's design-value lines for any doubt.
- [ ] Screen-record the same gesture on both (open player, swipe music bar, reorder home, scroll past an edge, open sheet): durations and curves match the doc 32 lines.
- [ ] Every haptic in the screen's file sections fires on the same gesture phase.
- [ ] Repeat with these settings toggled: blur off, OLED theme off, dynamic theming off, each navbar style, each music-bar style, each player style, each lyrics style.

## 3. Device scenarios (run on a real device; ARTEMIS can drive them)
- [ ] Fresh install → welcome → permissions → first scan → home reveal.
- [ ] Play a song, background the app, lock the screen; notification and lock-screen controls work; kill the process; reopen and the queue and position are restored.
- [ ] Bluetooth/headphones unplug pauses; reconnect resumes when the setting is on.
- [ ] Every home-screen widget size updates on track change and after a cold start.
- [ ] Backup with a password → clear data → restore → settings, playlists and play counts identical.
- [ ] Equalizer preset and per-song EQ survive a restart; crossmix transition audible between two tracks.
- [ ] Lyrics: synced, word-synced, plain, editor save, share card PNG.
- [ ] `github` flavor: online search, sign-in, sync and update check. `play` flavor: no online UI anywhere.
- [ ] Run the app in Arabic (RTL) and Hindi; no clipped or overlapping text.

## 4. Release sign-off
- [ ] All tasks in doc 01 ticked. [ ] HANDOVER.md updated with date, commit and device used. [ ] Both flavors' release APKs built and installed.
"""),
]

# (path prefix relative to looper_music, chapter). Longest prefix wins; a
# prefix ending in "/" matches a directory, otherwise it must equal the file.
FILE_RULES = [
    ("lib/main.dart", 2), ("lib/core/utils/", 2), ("lib/core/providers/providers.dart", 2),
    ("lib/core/services/appambit_reporter.dart", 2), ("lib/core/services/memory_manager.dart", 2),
    ("lib/generated/", 29), ("lib/core/utils/l10n.dart", 30),
    ("lib/core/theme/", 3), ("lib/core/utils/artwork_colors.dart", 3), ("lib/core/utils/ui_utils.dart", 3),
    ("lib/core/utils/responsive.dart", 3), ("lib/core/utils/ui_scale_steps.dart", 3),
    ("lib/core/motion/", 4), ("lib/core/services/haptics/", 4), ("lib/core/utils/motion.dart", 4),
    ("lib/ui/widgets/common/", 5),
    ("lib/ui/android/shell/", 6), ("lib/core/providers/", 6), ("lib/core/utils/music_bar_motion_log.dart", 6),
    ("lib/ui/home_screen/", 6),
    ("lib/ui/welcome/", 7), ("lib/ui/widgets/common/setup_kit.dart", 7), ("lib/ui/widgets/common/setup_logo_shapes.dart", 7),
    ("lib/ui/widgets/common/first_scan_stage.dart", 7), ("lib/features/online/presentation/taste_setup_screen.dart", 7),
    ("lib/ui/android/tabs/home/", 8), ("lib/ui/widgets/common/home_design_kit.dart", 8),
    ("lib/ui/android/widgets/genre_card.dart", 8), ("lib/ui/android/widgets/recent_song_pills.dart", 8),
    ("lib/ui/android/tabs/songs/", 9), ("lib/features/library/presentation/widgets/songs/", 9),
    ("lib/ui/android/widgets/large_tab_header.dart", 9),
    ("lib/ui/android/tabs/library/", 10), ("lib/features/library/presentation/", 10), ("lib/features/playlists/", 10),
    ("lib/ui/widgets/collection_detail/", 10),
    ("lib/ui/android/tabs/search/", 11), ("lib/features/search/", 11), ("lib/features/sources/presentation/source_search_sliver.dart", 11),
    ("lib/ui/android/player/expanded/", 12), ("lib/ui/widgets/player/", 12),
    ("lib/ui/android/player/lyrics/", 13), ("lib/features/playback/presentation/widgets/", 13),
    ("lib/features/playback/presentation/screens/", 13), ("lib/ui/widgets/player/lyrics_share_card.dart", 13),
    ("lib/features/playback/data/lyrics_providers/", 14), ("lib/features/playback/data/lyrics_formats/", 14),
    ("lib/features/playback/presentation/providers/lyrics/", 14), ("lib/features/playback/data/lyrics_fetcher.dart", 14),
    ("lib/features/playback/data/lyrics_service.dart", 14), ("lib/features/playback/data/lyrics_cache.dart", 14),
    ("lib/features/playback/data/lrc_parser.dart", 14), ("lib/features/playback/domain/lyric_models.dart", 14),
    ("lib/features/playback/", 15), ("lib/core/services/audio/", 15),
    ("lib/ui/android/player/equalizer/", 16), ("lib/features/playback/presentation/providers/equalizer/", 16),
    ("lib/core/services/audio/audio_dsp.dart", 16), ("lib/core/services/audio/bit_perfect_manager.dart", 16),
    ("lib/features/playback/data/auto_eq_service.dart", 16),
    ("lib/features/playback/data/crossmix/", 17), ("lib/features/playback/domain/crossmix_models.dart", 17),
    ("lib/core/services/audio/transition_director.dart", 17),
    ("lib/features/library/domain/", 18), ("lib/core/services/storage/", 18),
    ("lib/features/library/data/", 19), ("lib/core/services/storage/media_store_write_service.dart", 19),
    ("lib/core/services/storage/storage_access.dart", 19),
    ("lib/features/online/", 20),
    ("lib/features/microg/", 21),
    ("lib/features/sources/", 22),
    ("lib/features/artwork/", 23), ("lib/ui/android/song_info/", 23), ("lib/ui/android/widgets/audio_analysis/", 23),
    ("lib/core/services/apple_web_token.dart", 23),
    ("lib/features/analyze/", 24),
    ("lib/ui/widgets/sheets/", 25), ("lib/ui/android/widgets/", 25),
    ("lib/features/settings/domain/", 26), ("lib/features/settings/data/", 27),
    ("lib/features/settings/presentation/providers/", 26),
    ("lib/features/settings/presentation/", 27), ("lib/core/services/support_prompt.dart", 27),
    ("lib/core/services/update/", 28), ("lib/core/services/screen_awake.dart", 28),
    ("lib/core/services/orientation_policy.dart", 28), ("lib/core/services/system_navigation_bar.dart", 28),
]

# Old docs section id ("<file tag>:<section>") -> new chapter. None = superseded by
# generated content. A dict splits a bullet list by its bold label.
LEGACY_MAP = {
    "README:1": None, "README:2": 2, "README:3": None, "HANDOVER:1": None, "HANDOVER:2": None,
    "00:1": 2, "00:2": 3, "00:3": 6, "00:4": 12, "00:5": None, "00:5.1": 13,
    "00:5.2": {"Home": 8, "Songs": 9, "Library": 10, "Search": 11, "Equalizer": 16, "Welcome": 7},
    "01:1": 3, "01:2": 3, "01:3": 3, "01:4": 4, "01:4.3": 31, "01:5": 1, "01:6": 34,
    "02:1": 6, "02:2": 7, "02:3": 6, "02:4": 6, "02:5": 6, "02:6": 1, "02:7": 34,
    "03:1": 8, "03:2": 8, "03:3": 9, "03:4": 10, "03:5": 11, "03:6": 23, "03:7": 1, "03:8": 34,
    "04:1": 12, "04:2": 12, "04:3": 12, "04:4": 12, "04:5": 12, "04:6": 1, "04:7": 34,
    "05:1": 13, "05:2": 13, "05:3": 14, "05:4": 1, "05:5": 34,
    "06:1": 16, "06:2": 16, "06:3": 16, "06:4": 17, "06:5": 1, "06:6": 34,
    "07:1": 18, "07:2": 18, "07:3": 19, "07:4": 19, "07:5": 18, "07:6": 1, "07:7": 34,
    "08:1": 20, "08:2": 20, "08:3": 21, "08:3.2": 20, "08:4": 20, "08:5": 22, "08:6": 1, "08:7": 34,
    "09:1": 23, "09:2": 23, "09:3": 24, "09:4": 25, "09:5": 1, "09:6": 34,
    "10:1": 27, "10:2": 27, "10:3": 28, "10:4": 1, "10:5": 34,
}

DEP_MAP = {
    "flutter": "Jetpack Compose + Material3 (BOM 2025.02)",
    "cupertino_icons": "Not needed (Android only)",
    "lucide_icons_flutter": "Import the used Lucide icons as vector drawables or SVG assets (`AppIcons`); keep identical glyphs",
    "animations": "Compose `AnimatedContent` / shared-axis & fade-through transitions written in `core/motion/AppRoutes.kt`",
    "google_fonts": "Bundled TTFs in `res/font` / assets (no runtime download), see doc 29",
    "adaptive_palette": "`androidx.palette` swatches + the ported `artwork_colors` math (doc 03)",
    "material_color_utilities": "Port HCT/Scheme from `com.google.android.material:material-color-utilities` or the MCU Java source",
    "flutter_riverpod": "Hilt + ViewModel + `StateFlow`",
    "riverpod_annotation": "Hilt annotations",
    "mpv_audio_kit": "Media3 ExoPlayer + `MediaSessionService` + custom `AudioProcessor`s (doc 15/16)",
    "isar_community": "Room (doc 18)",
    "isar_community_flutter_libs": "Room (doc 18)",
    "flutter_localizations": "Android resources `values-*` (doc 30)",
    "intl": "`java.text` / `android.icu` formatters; ICU plurals via `plurals.xml`",
    "flutter_svg": "Coil 3 + `coil-svg`",
    "lottie": "`lottie-compose`",
    "url_launcher": "`Intent.ACTION_VIEW` / Custom Tabs",
    "path_provider": "`Context.filesDir` / `cacheDir` / `getExternalFilesDir`",
    "path": "`java.io.File` / `kotlin.io.path`",
    "permission_handler": "`ActivityResultContracts.RequestPermission(s)`",
    "file_picker": "SAF `OpenDocument` / `OpenDocumentTree` / `CreateDocument`",
    "http": "OkHttp",
    "xml": "`XmlPullParser`",
    "cached_network_image": "Coil 3 with disk cache",
    "flutter_cache_manager": "OkHttp `Cache` + Coil disk cache; online audio cache = `OnlineCache` (doc 20)",
    "share_plus": "`Intent.ACTION_SEND` + `FileProvider`",
    "wakelock_plus": "`FLAG_KEEP_SCREEN_ON` (`ScreenAwake`, doc 28)",
    "flutter_hsvcolor_picker": "Custom Compose HSV picker matching the Dart layout (doc 27 `CustomAccentColorTile`)",
    "flutter_displaymode": "`Window.attributes.preferredDisplayModeId` (highest refresh rate, doc 28)",
    "package_info_plus": "`BuildConfig.VERSION_NAME` / `PackageManager`",
    "home_widget": "Native `AppWidgetProvider` + RemoteViews (doc 28)",
    "metadata_god": "jaudiotagger (read/write tags) + `MediaMetadataRetriever`",
    "appambit_sdk_flutter": "Optional: AppAmbit Android SDK, or drop and keep local `ActivityLog`",
    "gal": "`MediaStore.Images` insert (save share card to gallery)",
    "haptic_feedback": "`TouchHaptics` (`VibrationEffect.Composition` primitives)",
    "vibration": "`Vibrator` / `VibratorManager`",
    "skeletonizer": "Custom shimmer `Modifier` (`ui/components/AppSkeleton.kt`)",
    "crypto": "`java.security.MessageDigest` (SHA-1/256, MD5)",
    "webview_flutter": "`android.webkit.WebView` (Google web login, doc 21)",
    "video_player": "Media3 ExoPlayer video + `PlayerSurface` (animated artwork, doc 23)",
    "cryptography": "`javax.crypto` PBKDF2 + AES-GCM (backup crypto, doc 18) / AndroidKeyStore",
}
