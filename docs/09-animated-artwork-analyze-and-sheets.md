# 09 — Animated Artwork, Looper Analyze & All Modal Bottom Sheets

> **Parity Status**: `Partial` (`AnimatedArtworkService.kt` [286 lines] is written but never injected or rendered; `AnalyzeScreen.kt` omits `topAlbums`, `topGenres`, `busiestDay`, 2-column tablet layout, and share/hero interactions; most bottom sheets—`SongOptionsBottomSheet`, `AddToPlaylistSheet`, `EditSongSheet`, `EditAlbumSheet`, `EditArtistSheet`, `ApkUpdateSheet`, `SupportUsSheet`, and draggable `QueueBottomSheet`—are missing).

---

## 1. Source → Target File Mapping

| `looper_music` (Flutter) | `LooperKotlin` (Current) | `LooperKotlin` (Target) |
| --- | --- | --- |
| `lib/features/artwork/*` + `lib/core/services/apple_web_token.dart` | `features/artwork/AnimatedArtworkService.kt` (unused) | Inject `AnimatedArtworkService.kt` + `AppleWebToken.kt`, add `YoutubeVideoArtwork.kt` + `YoutubeVideoProxy.kt` + `MotionArtworkHost.kt` + `AnimatedArtworkWidget.kt` |
| `lib/features/analyze/presentation/*` (`looper_analyze_view.dart` + 11 widgets) | `ui/screens/AnalyzeScreen.kt` (partial) | `ui/screens/analyze/AnalyzeScreen.kt` + all 9 cards/charts + `StaggeredReveal` + 2-column responsive layout |
| `lib/ui/widgets/sheets/app_bottom_sheet.dart` + `sheet_backdrop.dart` + `sheet_drag_handle.dart` | Raw `ModalBottomSheet` | `ui/sheets/AppBottomSheet.kt` (blur + `RecedingPage` progress + `SheetDragHandle` chevron bend) |
| `lib/ui/widgets/sheets/song_options_bottom_sheet.dart` | *(None)* | `ui/sheets/SongOptionsBottomSheet.kt` (two-stop sheet, quick grid, artwork badge, full actions, split Edit/Delete) |
| `lib/ui/android/widgets/queue_bottom_sheet.dart` | Basic list in `NowPlayingScreen.kt` | `ui/sheets/QueueBottomSheet.kt` (Next Up + Related tabs, dice glide shuffle, drag reorder, swipe dismiss) |
| `lib/ui/android/widgets/song_details_bottom_sheet.dart` + `sort_menu_sheet.dart` + `add_to_playlist_sheet.dart` | *(None)* | `ui/sheets/SongDetailsBottomSheet.kt`, `SortMenuSheet.kt`, `AddToPlaylistSheet.kt` |
| `lib/ui/widgets/sheets/edit_*_sheet.dart` (4 files) | *(None)* | `ui/sheets/EditSongSheet.kt`, `EditAlbumSheet.kt`, `EditArtistSheet.kt`, `EditSheetCommon.kt` |
| `lib/ui/widgets/sheets/apk_update_sheet.dart` + `support_us_sheet.dart` | *(None)* | `ui/sheets/ApkUpdateSheet.kt`, `SupportUsSheet.kt`, `RemoteMessageSheet.kt` |

---

## 2. Animated Artwork & Video Proxy (`features/artwork/` & `ui/components/`)

1. **Wire `AnimatedArtworkService` into Hilt (`AppModule.kt`)**:
   - Ensure full parity with `looper_music`: `AppleWebToken` scraping (`music.apple.com/us/browse` -> `/assets/index*.js` JWT), Apple Catalog API (`types=albums|songs`, `extend=editorialVideo`), Apple Web scrape fallback, **Tidal fallback** (`api.tidal.com/v1/search`), **Artist editorial banner** (`/artists/$id?extend=editorialVideo,editorialArtwork,artistBio`), `MediaMatch.strictMatch` (`±4s`, version-marker guard), HLS -> seamless MP4 `tfdt` timeline rebase (`rebaseTimeline()`), 300 MB LRU cache (`animated_artwork_index_v2`), settings (`mode: always/wifiOnly/never`, `source: apple/youtube/appleThenYoutube`, `immersiveBackground`, `animateAlbumCover`, `ambientGlow`).
2. **`YoutubeVideoArtwork` + `YoutubeVideoProxy`**:
   - Resolves 480p metered / 720p unmetered MP4 via `StreamResolver.resolveVideo()`; skips UGC; resolves `OnlineApi.videoCounterpart()` for square/ATV tracks (30d cache); serves local loopback proxy (`ServerSocket(0)` on `127.0.0.1`) converting ExoPlayer open-ended `Range` headers into 2 MiB bounded `googlevideo` GETs.
3. **`MotionArtworkHost` & `AnimatedArtworkWidget`**:
   - Reference-counted lightweight looping `ExoPlayer` + `TextureView`/`AndroidView` (10s dispose grace period, seamless texture handoff across MiniBar <-> NowPlaying <-> CollectionHero), `VideoResyncGate` (2s..16s exponential backoff to sync `ytv:` video within `±400ms` of audio), and automatic `2.39:1` letterbox zoom crop.

---

## 3. Full `AnalyzeScreen` (`ui/screens/analyze/`)

Upgrade `AnalyzeScreen.kt` + `AnalyzeEngine.kt`:
- **Responsive Layout**: 1 column `< 720.dp`, 2 columns `>= 720.dp`, with `StaggeredReveal` (`60ms` stagger).
- **All 9 Sections**:
  1. **`AnalyzeHeroCard`**: #1 ranked song (`listenScore = totalListenedMs / durationMs + untrackedPlays * 0.5`) with large artwork, plays/hours badge, and Play button queuing `topSongs`.
  2. **`AnalyzeOverview`**: Bento card with count-up animations for `totalListenedMs`, `totalPlays`, `streak.current`, and `streak.longest` (note: current streak stays alive if today OR yesterday has a play).
  3. **`AnalyzeHighlights`**: 2x2 (or 4-up) cards for **Peak Time** (`peakSlot`), **Busiest Day** (`busiestDay` — missing in current Kotlin), **Top Genre** (`topGenreName`), and **Library Explored %** (`uniqueLocalPlayed / totalSongsInLibrary` progress bar).
  4. **`AnalyzeTopSongsSection`**: Ranked list with **`10` / `20` pill toggle**, gold/silver/bronze rank colors for #1–#3, and animated proportional share gradient fill behind each row.
  5. **`AnalyzeTopArtistsSection`**: Horizontal carousel of circular portraits with `CircularProgressIndicator` share ring and rank badge -> opens Artist collection.
  6. **`AnalyzeTrendChart`**: Custom `Canvas` 30-day bar chart highlighting peak day & today at full opacity + dashed daily-average line.
  7. **`AnalyzeGenreDonut`**: Animated custom `Canvas` arc ring (`3°` gaps, round caps, 6-color `GenreStat.palette` + `"Other"`) with center `%` + top genre label and progress-bar legend (**missing in current Kotlin**).
  8. **`AnalyzeTopAlbumsSection`**: Horizontal carousel of `140.dp` album cards with rank chip and play count (**missing in current Kotlin**).
  9. **`AnalyzeActivityHeatmap`**: `7x4` weekday × day-part (`Morning 05–11`, `Afternoon 12–16`, `Evening 17–20`, `Night 21–04`) grid where cell alpha scales `0.12 + 0.75 * intensity` and peak cell gets a white border.

---

## 4. Complete Bottom Sheets Catalog (`ui/sheets/`)

### 4.1 Shared Sheet Chrome (`AppBottomSheet.kt` + `SheetDragHandle.kt`)
- **`AppBottomSheet`**: Modal container updating `SheetBackdrop` progress `t` (driving `RecedingPage` `1 - 0.08*t` scale), supporting `sheetShouldBlur` (`16f` sigma, skipped/baked during open/close animations).
- **`SheetDragHandle`**: `85.dp x 7.dp` pill bending smoothly into a `±14°` chevron while dragged downward.

### 4.2 All 11 Domain Bottom Sheets
1. **`SongOptionsBottomSheet`**:
   - Two-stop draggable sheet (60% / content-fit resting height) with `61.dp` top scroll fade under pinned drag handle.
   - Track header with `InfoCircleButton` (-> `SongDetailsBottomSheet`).
   - Top quick-action grid: `Add to Playlists`, `Download` / `Play Next` (via local twin check), `Equalizer`.
   - `_ArtworkCard`: shows cover source (`YouTube Music`, `iTunes`, `Embedded`, `Folder`) + animated artwork source.
   - Full-width rows: `Play next`, `Add to queue`, `Add/Remove Favorites`, `Sleep Timer`, `Share`, optional `Player Style`, `Remove from playlist`, `Technical Info & Frequency` (-> `SongInfoScreen`), online-only `Not Interested` / `Remove from YouTube History` / `Block Artist` (with Undo snackbar).
   - Bottom split CTA: `Edit Song Info` (`flex 234`) + `Delete` (`flex 115`, soft pink-red border).
2. **`QueueBottomSheet`**:
   - `0.78` screen height with segmented tab pill: **`Next Up (count)`** vs **`Related`**.
   - `AnimatedDiceButton`: shuffles upcoming queue with smooth gliding item-translation animation (or invalidates `RelatedSongs`).
   - Pinned Now Playing card with Play/Pause; `ReorderableList` (`ReorderLift` + grip handle) + horizontal swipe-to-remove; `Related` tab lists recommended tracks with `QueueAddIcon`.
3. **`SongDetailsBottomSheet`**: Compact info sheet (`title`, `artist`, `album`, duration, play count, localized `lastPlayed`, file `path`).
4. **`AddToPlaylistSheet`**: Multi-playlist checklist showing membership badges + inline `"New Playlist"` creator (supports prefilling from search/multi-select).
5. **`EditSongSheet`**: `0.93` height (`0.5..0.97`), keyboard-aware padding, camera cover picker (`ActivityResultContracts.PickVisualMedia`), `Remove Artwork`, inputs for Title/Artist/Album/Year/Genre/Multi-line Lyrics (preserves word-sync metadata unless user edited lyrics text), read-only filename card, writes via `MediaStoreWriteService`.
6. **`EditAlbumSheet`**: Edits Album Name / Artist / Year (cascades to all album songs), custom cover picker, and `"Reset Artwork to Default"` (re-extracts embedded cover).
7. **`EditArtistSheet`**: Picks local portrait, removes portrait, or runs `"Fetch Online"` (`ArtistImageService.refetchArtistImage`).
8. **`SortMenuSheet`**: Reusable sheet for Songs (`9` options), Albums, Artists, Genres, and Collections (`trackNumber` incl.) + Ascending/Descending toggle.
9. **`ApkUpdateSheet`** (`github` flavor): Current vs release version, parsed Markdown changelog, SHA-256 details dialog, live download progress bar / verifying / installing / categorized error display (`network`, `checksum`, `storage`, `install`), `"Install / Download / Cancel / Retry"` CTA, `"Open in browser"`, `"No thanks"`.
10. **`SupportUsSheet` & `RemoteMessageSheet`**: Timed prompts (`SupportPrompt`: days 3/5/7 + `media/support.json`; `RemoteMessagePrompt`: `media/messages.json` filtered by `seenIds`, UTC dates, `minVersion`).
11. **`SleepTimerSheetContent`**: Presets + `"End of current song"` / N songs + custom duration + cancel (paired with `SleepTimerClock`).

---

## 5. Step-by-Step Checklist
1. Inject `AnimatedArtworkService`, add `YoutubeVideoArtwork` + loopback `YoutubeVideoProxy`, and build `MotionArtworkHost` + `AnimatedArtworkWidget`.
2. Complete `AnalyzeScreen.kt` with all 9 sections (`Hero`, `Overview`, `Highlights` w/ `busiestDay`, `TopSongs` 10/20, `TopArtists`, `TrendChart`, `GenreDonut`, `TopAlbums`, `ActivityHeatmap`), `StaggeredReveal`, and tablet 2-column layout.
3. Implement `AppBottomSheet` + `SheetDragHandle` + `RecedingPage` coordination.
4. Build all 11 bottom sheets (`SongOptions`, `Queue`, `SongDetails`, `AddToPlaylist`, `EditSong/Album/Artist`, `SortMenu`, `ApkUpdate`, `SupportUs/RemoteMessage`, `SleepTimer`).

## 6. Verification Gate
- Animated covers loop smoothly on Now Playing & Album/Artist detail without hitching or leaking `ExoPlayer` instances.
- `AnalyzeScreen` renders `GenreDonut`, `TopAlbums`, `busiestDay`, and switches 10/20 songs cleanly.
- Every action in `SongOptionsBottomSheet` (Next, Queue, Favorite, Playlist, Edit, Info, Delete) executes end-to-end; `QueueBottomSheet` drag-reorders and swipes to remove tracks smoothly.
