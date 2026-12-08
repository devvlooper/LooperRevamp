# 05 — Lyrics UI (12 Styles, Word-Sync, Editor, Share) & 21-Provider Pipeline

> **Parity Status**: `Partial` (Backend `LyricsProviders.kt` [21 providers] and `LyricsParsers.kt` [7 parsers] are largely ported, though `Id3SyltReader` is never called, `enableInternet == false` isn't gated, and `LyricsProviderOrder` isn't user-configurable. On the UI side, `LyricsLayouts.kt` lacks `Arc` layout, plain/unsynced text display, user font respect, word-wipe shader, `LyricsFollowMotion`, multi-line selection, PNG `LyricsShareCard`, `LyricsEditorSheet`, `LyricsSearch`, and `LyricsMenuSheet`).

---

## 1. Source → Target File Mapping

| `looper_music` (Flutter) | `LooperKotlin` (Current) | `LooperKotlin` (Target) |
| --- | --- | --- |
| `lib/ui/android/player/lyrics/android_lyrics_screen.dart` + `lyrics_screen_style.dart` + `lyrics_styled_chrome.dart` + `lyrics_style_picker.dart` | `ui/lyrics/LyricsLayouts.kt` (`Arc` stubbed, no chrome/picker) | `ui/lyrics/AndroidLyricsScreen.kt`, `LyricsScreenStyle.kt` (all 12 styles + landscape), `LyricsStyledChrome.kt`, `LyricsStylePickerScreen.kt` |
| `lib/features/playback/presentation/widgets/lyrics/*` (`advanced_lyric_renderer.dart`, `word_synced_lyric_text.dart`, `pulsing_instrumental_icon.dart`, `lyrics_follow_motion.dart`, `lyrics_size_control.dart`, `lyrics_skeleton.dart`) | Basic `WordHighlightedText` | `ui/lyrics/AdvancedLyricRenderer.kt`, `WordSyncedLyricText.kt` (60fps + wipe shader + glow), `PulsingInstrumentalIcon.kt`, `LyricsFollowMotion.kt`, `LyricsSkeleton.kt` |
| `lib/ui/android/player/lyrics/widgets/*` + `lib/ui/widgets/player/lyrics_share_card.dart` | *(None)* | `ui/lyrics/LyricsSelectionToolbar.kt`, `LyricsShareSheet.kt`, `LyricsShareCard.kt`, `LyricsMenuSheet.kt`, `LyricsGesturesTutorialSheet.kt` |
| `lib/features/playback/presentation/widgets/lyrics_editor/*` | *(None)* | `ui/lyrics/editor/LyricsEditorSheet.kt` (offset nudge, tap-to-stamp, line edit, LRC export) |
| `lib/features/playback/presentation/providers/lyrics/*` | Basic `PlaybackUiState.lyrics` | `ui/lyrics/LyricsState.kt` (translation, romanization, search query, selection, clearWrong, manual search) |
| `lib/features/playback/data/lyrics_fetcher.dart` + `lyrics_service.dart` + `lyrics_cache.dart` + `lyrics_formats/*` + `lyrics_providers/*` | `playback/lyrics/*` (`LyricsProviders.kt`, `LyricsParsers.kt`, `LyricsCache.kt`, `LrcParser.kt`, `TimedLyrics.kt`) | Wire `Id3SyltReader`, add `LyricsFetcher` internet gate + user provider order/disabled list + auto-upgrade + `clearWrong` + manual provider search |

---

## 2. Lyrics UI & Screen Styles (`ui/lyrics/`)

### 2.1 All 12 `LyricsScreenStyle`s & Chrome
Support all 12 styles (`CLASSIC`, `ARC`, `SPATIAL`, `VINYL`, `EDITORIAL`, `KARAOKE`, `POSTER`, `OLED`, `M3`, `TIMELINE`, `ZEN`, `BIGTYPE`) with full landscape mode (`LyricsLandscapeLayout { LEFT_CONTROLS, RIGHT_CONTROLS, LYRICS_ONLY }`; `isSideLandscape` is `false` for `EDITORIAL`, `OLED`, `TIMELINE`, `ZEN`):
- **Fix `LooperKotlin` gaps**:
  - Implement true **`ARC`** layout (`LyricsArcControls` curved seek/transport + radial art accent).
  - Respect user's selected `AppFonts` family (apply `Playfair Display` / `JetBrains Mono` / `Space Grotesk` only as deliberate style accents in `EDITORIAL` / `TIMELINE` / `POSTER`, honoring `lyricsFontScale`, `lyricsWeightOverride`, `lyricsItalic`, `lyricsLineSpacing`, `lyricsTextCase`, `lyricsAlignment`).
  - Render **plain/unsynced lyrics** cleanly (scrollable centered/aligned lines when `isSynced == false` instead of `"No synced lyrics available"`).
  - Add **`LyricsStyledChrome.kt`**: custom top/bottom bars, vinyl disc spinner, poster cover backdrop, editorial metadata masthead, M3 expressive transport pills, and timeline rail.
  - Add **`LyricsStylePickerScreen.kt`**: interactive live preview carousel for all 12 styles.

### 2.2 `LyricsSkeleton`, `AdvancedLyricRenderer` & `WordSyncedLyricText`
- **`LyricsSkeleton`**: Shimmering placeholder bars matched to exact user lyrics typography & `top: 60.dp, horizontal: 24.dp` insets so loading -> loaded transition never jumps.
- **`AdvancedLyricRenderer`**:
  - Distance-based opacity (`inactiveLyricsOpacity`, default `0.35f`) and subtle blur on far lines (`disableBlur` aware).
  - **Duet Alignment**: `[v:2]` / `isOppositeSide` lines align opposite side (`End` vs `Start`).
  - **Translations & Romanization**: Render secondary `translation` / `romanization` sub-lines beneath primary lyric when `showLyricsTranslation` / `showLyricsRomanization` enabled.
  - **`PulsingInstrumentalIcon`**: Animated 3-dot / music note pulse during interlude lines (`isInstrumentalText`).
  - **Tap-to-Seek**: Tapping any synced line seeks immediately and snaps `LyricsFollowMotion` back to active tracking.
- **`WordSyncedLyricText` (60fps Word & Char Wipe)**:
  - Drive an interpolated position `Ticker` (`withFrameNanos` / `Choreographer`, extrapolating up to `400ms` between `PlaybackController` position ticks, snapping on seeks `> 250ms`).
  - **Char Wipe Mode (`lyricsSyncStyle == "char"`)**: Paint text with horizontal `LinearGradient` shader (`feather = (fontSize * 0.5f / wordWidth).coerceIn(0.03f, 0.45f)`) sweeping across syllables.
  - **Word Mode (`lyricsSyncStyle == "word"`)**: Whole-word highlight with `-2.dp * fontScale` vertical lift, `sin(π * fraction)` swell, and active glow (`blurRadius = fontSize * 0.4f`, `450ms` fade).
  - **Background Vocals**: Parenthetical `(...)` / `[bg:...]` cues render at `0.62x` scale.
  - **RTL Support**: Auto-detect RTL scripts (Arabic/Hebrew) and reverse sweep direction.

### 2.3 `LyricsFollowMotion`
- Auto-scrolls active line toward viewport upper-third (`470ms`, staggered `34ms` wave up to `maxSteps = 6`).
- Detects user drag (`NestedScrollConnection` / `LazyListState.isScrollInProgress`), pauses auto-scroll (`_browsing = true`) showing a subtle `"Resume sync"` pill, and resumes automatically after idle timeout or tap-to-seek.

### 2.4 Selection, Sharing, Editor, Search & Menu Sheets
1. **`LyricsSelectionToolbar` + `LyricsShareSheet` + `LyricsShareCard`**:
   - Long-press or tap `"Select Lines"` to enter multi-line selection (`LyricsSelectionToolbar`: Copy text, Select consecutive lines, Clear, **Share Card**).
   - `LyricsShareCard`: Renders selected lyric lines + track artwork + title/artist + `"Looper Music"` watermark on selectable gradient/dark/cover card styles; exports bitmap (`Picture` / `drawWithCache` -> `Bitmap.createBitmap`) to PNG via `FileProvider` `ACTION_SEND` or saves to Gallery (`MediaStore.Images`).
2. **`LyricsEditorSheet` (`ui/lyrics/editor/LyricsEditorSheet.kt`)**:
   - **Timing Offset Mode**: `-100ms / -50ms / +50ms / +100ms` nudge buttons + live preview + persists `SongEntity.lyricsOffsetMs` to Room.
   - **Tap-to-Stamp Mode**: Play track and tap `"Stamp Next Line"` to assign current timestamp to each plain lyric line in real time.
   - **Raw LRC Editor + Export**: Multi-line text editor saving `[picked:user]` LRC to `LyricsCache` + `SongEntity.lyrics`, plus export `.lrc` file via SAF / Share intent.
3. **`AndroidLyricsMenuSheet` + `LyricsSizeControl` + `LyricsGesturesTutorialSheet`**:
   - `LyricsSizeControl`: `A- / 100% / A+` (`LyricsScale.min..max`).
   - Controls: Sync style (`line` / `word` / `char`), Translation toggle, Romanization toggle, Style Picker shortcut, Manual Lyrics Search (pick from all 21 providers or search query override), Mark Wrong / Clear Cache (`LyricsCache.clearWrong`), Open Editor, Share Lines, Gesture Tips.
4. **In-Lyrics Search (`LyricsSearch`)**: Filter/jump to matching lines inside long tracks.

---

## 3. Lyrics Pipeline Fixes & Enhancements (`playback/lyrics/`)

1. **Wire `Id3SyltReader`**: In `LibraryScanner` / `LyricsFetcher`, check `Id3SyltReader` for MP3 binary `SYLT`/`SLT` frames before falling back to `jaudiotagger` `FieldKey.LYRICS` (`MetadataService.getEmbeddedLyrics`). Prefix `[source:embedded]\n`.
2. **Sidecar Priority**: Check `<trackDir>/<baseName>.lrc` / `.txt` and `<trackDir>/lyrics/` / `Lyrics/` before any network calls.
3. **Gate Online Fetch**: Respect `settings.enableInternet` AND `settings.autoLyricsFallback` before calling remote providers.
4. **User Provider Order & Disabled List**: Read `settings.lyricsProviderOrder` (21 providers) and `settings.lyricsProvidersOff` in `LyricsFetcher` instead of hardcoding default order.
5. **Background Upgrade**: When cached lyrics are plain/line (`syncLevel <= 2`) and `!tagged([picked:user] or [source:custom_file])`, trigger silent background upgrade waves on replay to see if a word/syllable provider now has higher-tier lyrics.
6. **Manual Provider Picker & `clearWrong`**: Expose per-provider `by_provider/<provider>.lrc` results in a `"Switch Lyrics Source"` sheet so users can audition `AMLL`, `BETTERLYRICS`, `MUSIXMATCH`, `KUGOU`, `LRCLIB`, `PAXSENIX`, etc. individually.

---

## 4. Step-by-Step Checklist
1. Wire `Id3SyltReader`, sidecar `.lrc/.txt`, `enableInternet` gate, `lyricsProviderOrder`, `lyricsProvidersOff`, background upgrade, and `clearWrong` into `LyricsFetcher` & `PlaybackController`.
2. Implement `LyricsScreenStyle` (all 12 styles incl. real `Arc`), `LyricsStyledChrome.kt`, and `LyricsStylePickerScreen.kt`.
3. Implement `AdvancedLyricRenderer.kt`, 60fps `WordSyncedLyricText.kt` (char wipe shader + word glow + RTL + background vocals), `PulsingInstrumentalIcon.kt`, `LyricsSkeleton.kt`, and `LyricsFollowMotion.kt`.
4. Implement `LyricsSelectionToolbar.kt`, `LyricsShareSheet.kt`, `LyricsShareCard.kt` (PNG export/share), `LyricsEditorSheet.kt`, `AndroidLyricsMenuSheet.kt`, and in-lyrics search.

## 5. Verification Gate
- Word-synced lyrics (TTML/KRC/Richsync/LRC `<mm:ss.xx>`) sweep smoothly at 60/120Hz; plain lyrics render cleanly when unsynced.
- Selecting 1–6 lyric lines generates and shares a crisp PNG `LyricsShareCard`.
- Nudging lyrics offset or stamping timestamps updates playback sync immediately and persists across restarts.
- Disabling a provider or reordering providers in Settings reflects in `LyricsFetcher` wave order.
