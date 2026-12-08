# 03 — Home, Songs, Library, Search Tabs, Collection Detail & Song Info

> **Parity Status**: `Partial` (`HomeScreen.kt`, `SongsScreen.kt`, `LibraryScreen.kt`, and `LooperApp.kt` Search have basic MVP layouts; missing `HomeHero`, `HoldBloom`, online shelves, `FastScroller`, multi-select, `LibraryPins`, Category grids/filters, `CollectionDetailView`, `SongInfoScreen`, and `SpectrogramView`).

---

## 1. Source → Target File Mapping

| `looper_music` (Flutter) | `LooperKotlin` (Current) | `LooperKotlin` (Target) |
| --- | --- | --- |
| `lib/ui/android/tabs/home/*` (`android_home_tab.dart`, `home_hero.dart`, `home_sections.dart`, `hold_bloom.dart`, `home_reorder.dart`) | `ui/screens/HomeScreen.kt` | `ui/screens/home/HomeScreen.kt`, `HomeHero.kt`, `HomeSections.kt`, `HoldBloom.kt`, `HomeReorder.kt` |
| `lib/ui/android/tabs/songs/android_songs_tab.dart` + `lib/features/library/presentation/widgets/songs/*` + `fast_scroller.dart` | `ui/screens/SongsScreen.kt`, `ui/components/SongRow.kt` | `ui/screens/songs/SongsScreen.kt`, `ui/components/SongRow.kt`, `FastScroller.kt`, `EnrichmentIndicator.kt` |
| `lib/ui/android/tabs/library/*` + `smart_views.dart` + `playlist_view.dart` + `large_tab_header.dart` | `ui/screens/LibraryScreen.kt` (no-op pills) | `ui/screens/library/LibraryScreen.kt`, `LibraryPins.kt`, `AlbumsGrid.kt`, `ArtistsGrid.kt`, `GenresGrid.kt`, `FoldersList.kt`, `SmartViews.kt`, `PlaylistsScreen.kt` |
| `lib/ui/widgets/collection_detail/*` | *(None)* | `ui/screens/library/CollectionDetailScreen.kt`, `CollectionHero.kt`, `CollectionPinnedBar.kt`, `AlbumGroups.kt` |
| `lib/ui/android/tabs/search/*` + `search_view.dart` + `source_search_sliver.dart` | Inline box in `LooperApp.kt:243-294` | `ui/screens/search/SearchScreen.kt`, `TypingTitle.kt`, `SearchIdle.kt`, `SearchResults.kt` |
| `lib/ui/android/song_info/*` + `lib/ui/android/widgets/audio_analysis/*` | *(None)* | `ui/screens/songinfo/SongInfoScreen.kt`, `AudioAnalysisCard.kt`, `SpectrogramView.kt`, `playback/analyze/SpectrogramEngine.kt` |

---

## 2. Home Tab (`ui/screens/home/`)

### 2.1 `HomeTopBar`
- Pinned floating top bar (`tuckDistance = 120.dp`, translates up `20.dp` on scroll, fades in quantized blur + frost tint or black scrim).
- Left: default `▶▶` circle (`HomeIcons.logo()`) or `SelectedAvatar` (toggles `logo_full.svg` offline vs `logo_full_music.svg` online).
- Right: Search icon button (shown **only** when `navbarStyle == CLASSIC`), Profile/Account avatar button (`headerProfilePhoto` or default profile SVG -> navigates to `Account` / `Settings`).

### 2.2 `HomeHero` (`height = statusBar + 361.dp`)
- Pull-down overscroll stretches the hero artwork upward (`Overscroll` delta); bottom edge fades seamlessly via vertical `ShaderMask` (`stops: [0f, 0.45f, 0.70f, 0.86f, 0.95f]`).
- **4-Card Infinite `HorizontalPager`** (auto-advances every `12s` while visible and resumed; drifts & blurs background up to `26f` sigma):
  1. **Today Mix**: Tilted (`-30°`) `7x8` album-cover grid wall (`MixBackground`, individual tiles tappable; falls back to `40f` blurred cover if `< 6` unique covers) + `Play` pill button.
  2. **Artist Pick**: Top-5 most-played artist's portrait + `Play` pill (queues artist's songs).
  3. **Weekly Mix**: Top 30 songs played in the last 7 days; cycles cover each rotation.
  4. **Surprise Me!**: Sharp cover + interactive `_DiceButton` (`750ms` `overshoot` 360° spin + `1.18f` hop) that shuffles the library starting with the featured song and rotates to a new cover.

### 2.3 Configurable `homeSectionOrder` (10 Sections)
Render strictly in `settings.homeSectionOrder` (default: `['quick_picks', 'online_feed', 'online_artists', 'online_more', 'playlists', 'songs', 'albums', 'artists', 'genres', 'recent']`) respecting visibility flags (`showHomeArtists`, `showHomeAlbums`, `showHomeGenres`, `showHomeRecent`, `showHomePlaylists`):
- **`quick_picks`**: `HomeSectionHeader("Picks / For You")` + Play button + horizontal snapping pager (`CardSnapPhysics`, `312.dp` column width) of 4-row `_PickRow` stacks (optionally displaying album next to artist via `showAlbumInQuickPicks`).
- **`online_feed` / `online_artists` / `online_more`**: YouTube Music shelves rendered with 11 `OnlineShelfView` archetypes (`heroSpotlight`, `multiRowTracks`, `genreGrid`, `artistCircles`, `speedDial` 3x3 pager, `videoCards`, `discoverCards`, `featuredRelease`, `playlistPreview`, `mixCards`, `standardCards`), `OnlineMoodChipsSliver`, `OnlineArtistsSliver`, offline status banner, linear progress bar, personalize CTA, and infinite continuation loader.
- **`playlists`**: Horizontal playlist cards (`PlaylistArtwork` 2x2 collage).
- **`artists`**: Circular artist cards + `HomeRowArrows` (`← →` horizontal paging).
- **`albums`**: Square album cards -> opens `CollectionDetailScreen(ALBUM)`.
- **`genres`**: `172.dp`-wide `GenreCard`s (deterministic HSL gradient from `genre.hashCode` + tilted `60.dp` cover corner).
- **`songs`**: Up to 10 `SongRow`s + `View All` CTA (-> Songs tab).
- **`recent`**: `RecentSongPills` — 2-row horizontal staggered pills (`36.dp` radius, `24.dp` artwork).
- **Looper Analyze Entry Card**: Make the bottom `Looper Analyze` card clickable -> navigates to `AnalyzeScreen`.
- **Pull-to-Refresh (`AppRefreshIndicator`)**: Triggers `onlineHome.load(force = true)` (15s timeout) + `libraryScanner.scanDeviceLibrary()`, minimum `350ms` spinner.

### 2.4 `HoldBloom` (4s Long-Press Reorder) & `HomeReorder`
- Pressing and holding still anywhere on Home for `4s`:
  - At `1s`: draws 3s clockwise `HoldDrop` ring around touch point + scales page gently to `0.988f`.
  - Ticks haptics at `2s`, `3s`.
  - At `4s`: fires `TouchHaptics.success()`, plays `1100ms` bloom splash + 4 expanding water ripples + jelly settle, and enters **Reorder Mode**.
- Reorder Mode swaps header for `Cancel` / `Done` bar and body for `ReorderableList` of `_HomeReorderCard`s (`MochyCardRow` with up to 4 overlapping `40.dp` thumbnails + drag grip + `ReorderLift` + accent border). Tapping `Done` persists `homeSectionOrder`.

---

## 3. Songs Tab (`ui/screens/songs/`)

- **Header**: `LargeTabHeader(eyebrow = "ALL SONGS", title = "Songs")` (`32.dp`/`22.dp` bold Stack Sans, Search button in Classic navbar mode, `42.dp` circular Profile button) + `TabHeaderFade` (`40.dp` top gradient when scrolled).
- **Floating Shuffle FAB**: `48x48.dp` blurred `PremiumSection` (`shuffle_home.svg`) sliding/fading out when scroll offset `> 50.dp` (`300ms`).
- **List Header**: `N Songs`, centered `EnrichmentIndicator` (Pass 2 metadata/art progress pill with `LooperLoader` + rolling count + bottom progress hairline), and Sort round icon button (`Icons.Rounded.FilterList` -> `SortMenuSheet` with Asc/Desc toggle + **9 `SongSortStrategy` modes**: `dateAdded`, `title`, `artist`, `album`, `duration`, `year`, `playCount`, `lastPlayed`, `fullPlays`). Fix `MainViewModel.kt:96-101` so `sortAscending` actually reverses ALL 9 sort modes!
- **`FastScroller`**: Appears when list spans `>= 3` viewports; auto-hides after `1400ms`; draggable edge thumb (`5.dp -> 8.dp` accent when dragging) + `56.dp` `_LabelBubble` showing letter/year/playCount + `TouchHaptics.tick()` on label changes.
- **`SongRow` Full Parity**:
  - `BouncyTap` (`0.97f` press scale), optional `collectionIndex` (`QueueToggle` track number), `52.dp` artwork (`4.dp` radius), `SongPlaybackOverlay` (`18%` black dim + `playing.gif` when playing vs 4 static bars when paused), selection `checkCircle2` overlay.
  - Tappable artist name (opens `pickSongArtist` -> `CollectionDetailScreen(ARTIST)` or `OnlineArtistByName`).
  - Uncached online track state when offline (`0.45f` alpha + `cloudOff` icon).
  - Optional `lyricSnippet` quote box, `SongFavoriteButton`, and `⋮` button (`SongOptionsBottomSheet`).
- **Multi-Select Mode**: Long-press any `SongRow` swaps header for selection bar (`Close`, count, `Select All`, `Favorite`, `Add to Playlist`, `Share`, `Delete` via `MediaStoreWriteService.deleteFilesBatch` + confirmation dialog).

---

## 4. Library Tab, Categories & Collection Detail (`ui/screens/library/`)

### 4.1 Library Hub (`LibraryScreen.kt`)
- `LargeTabHeader` + `TabHeaderFade` + `AppRefreshIndicator`:
  1. **Pinned Shortcuts (`LibraryPins.kt`)**: Panel (`white 6%`, `16.dp` radius) rendering user-pinned shortcuts (`downloads`, `favorites`, `playlist:<id>`). Long-press or bottom `"Customize Library"` row opens `_CustomizeLibrarySheet` (toggle pins + `ReorderLift` drag order).
  2. **Recently Played Strip**: Header with `recent.svg` + horizontal `50.dp`-tall `_RecentCard`s (`164.dp` wide, `34.dp` artwork, title/artist; merges local + `onlineAccountHistory`).
  3. **Category Grid**:
     - Group 1: `Favorites`, `Playlists`, `Artists` (circular art strip), `Albums`.
     - Group 2: `Folders`, `Genres`.
     - Each tile (`white 11%`, `12.dp` radius) shows oversized faint background SVG, giant `76.sp` count, and overlapping `_ArtStrip` of up to 4 covers.
  4. **Bottom Panel**: `Downloads` (when downloads exist and unpinned) + `Customize Library`.

### 4.2 Category Screens & `CategoryDetailWrapper`
- Shared `CategoryDetailWrapper`: collapsible `250.dp -> 66.dp` pastel-gradient hero with `200.dp` icon, stats (`N Songs · M Min`), inline search field, sort button, and `FilterPill` (`All / On Device / YouTube Music` deduplicating local vs online twins).
- **`AlbumsGrid`**: Responsive grid (`targetColumnWidth = 200.dp`) with Hero tags -> `CollectionDetailScreen(ALBUM)`.
- **`ArtistsGrid`**: Grid/List toggle, horizontal `Most Played` spotlight strip, 3-column ringed circular avatars (with cloud/music source badge) or grouped `_ArtistListRow` -> `CollectionDetailScreen(ARTIST)`.
- **`GenresGrid`**: 2-column `GenreCard` grid -> `CollectionDetailScreen(GENRE)`.
- **`FoldersList`**: Scanned + SAF folders list with song counts -> `CollectionDetailScreen(FOLDER)`.
- **`FavoritesView` / `RecentlyPlayedView` / `DownloadsView` (`SmartViews.kt`)**: Source `FilterPill`, `SongsList` with pagination bar; `DownloadsView` includes active `_DownloadProgressTile` queue & cancel/retry controls.
- **`PlaylistsScreen`**: `New Playlist` (Local or YouTube Music w/ Private/Unlisted/Public visibility) + `Import` (`PlaylistFormats` 11 formats), `FilterPill`, 2-column `PlaylistCard` grid (`PlaylistArtwork` 2x2 collage for `>= 4` songs, single cover `< 4`, or custom `coverPath`).

### 4.3 `CollectionDetailScreen.kt` (Album / Artist / Playlist / Folder / Genre)
- **`CollectionHero` (`440.dp` tall)**: Full-bleed cover/collage or `AnimatedArtworkWidget` (artist editorial banner / album square), Hero corner squaring, bottom-anchored title (`artistLogoStyle` for artists, `36.sp` Jost for others), metadata (`type • N songs • duration`), and `48.dp` action row:
  - `Play` (`HeroPillButton`), `Shuffle` (`HeroRoundButton`, highlights when `queueSourceKey` matches), `Sort` (`_CollectionSortSheet` with 9 options incl. `trackNumber`), `More` (`PlaylistOptions`: Rename, Change/Remove Cover, Link Animated Artwork, Pin/Unpin, Delete) / `Edit Album` / `Edit Artist`, `Online Discover`, and `Follow/Following` (on Artist pages, syncs via `SyncQueue`).
- **`CollectionPinnedBar`**: Fades in header backdrop (blur/scrim) + `42.dp` mini cover + title + animated `Follow` pill as hero scrolls out.
- **`AlbumGroups`**: When `artistGroupByAlbum == true` on an Artist page, groups tracks under `_AlbumGroupHeader` (`52.dp` art, album name, year + count, accent Play button) ordered by year.
- **Playlist Reordering**: Playlists in `defaultOrder` render `ReorderableList` with `ReorderLift` calling `PlaylistService.reorderSong`.
- **Footer**: `CollectionScrollToEnd` quick-scroll button + `_ExploreOnlineArtistCard` on Artist pages.

---

## 5. Search Tab (`ui/screens/search/`)

- **Header**: `LargeTabHeader` with animated typewriter `_TypingTitle` (cycles static prompts, time-of-day greeting, top artist/song, latest search, or matching library title; `95ms` type / `45ms` erase / `3800ms` hold + accent caret) + `58.dp` pill `TextField` (`300ms` debounce for local, `400ms` + 5m cache for online).
- **Idle State (`SearchIdle.kt`)**: Local `recentSearches` (max 10 in `AppJsonStore`) + `onlineAccountSearchRecents` (cloud icon + remove) inside `AnalyzeCard` chips + `Clear` pill.
- **Results (`SearchResults.kt`)**:
  - Scored local search (`songSearchScore`: exact=100, prefix=90, substring=80, lyrics=50, artist/album=30, local before remote).
  - `_KindChips` (`All`, `Songs`, `Artists`, `Albums`, `Playlists`, `Genres` with combined local+online counts).
  - `All` view: `_TopResultCard` (`76.dp` thumb, highlighted match, circular Play button, `LyricSnippet` `~40 chars before / ~60 chars after` when lyrics matched), preview lists (`SongRow` w/ highlighted title + lyric quote pill), horizontal `_ArtistBubble` (`80.dp` circle) & `_AlbumCard` (`124.dp` square) strips, playlists/genres previews.
  - `OnlineSearchSliver`: YouTube Music artists, songs (deduplicated against local `hideIds`), albums, playlists + infinite continuation.
  - `SourceSearchSliver`: Unified search across enabled external `MusicSource`s (Jellyfin, Subsonic, JioSaavn, Monochrome, Addons).
  - Multi-select on search results (`Add to Playlist` prefilled with query); single-song tap respects `searchPlaysOnlySong` vs `playOnlineWithRadio`.

---

## 6. Song Info & Audio Analysis (`ui/screens/songinfo/`)

- **`SongInfoScreen`**: Opened via `riseRoute` from `SongOptionsBottomSheet`:
  - Blurred artwork (`20f` sigma + `85%` black scrim) or surface, max width `700.dp` in landscape, `120.dp` hero cover (`20.dp` radius + primary glow).
  - 4 glass cards (`24.dp` radius):
    1. **Metadata Details** (Title, Artist, Album, Composer, Genre, Year, ISRC, Label, Copyright, Encoder — enriched by `AudioHeaderAnalyzer`).
    2. **File Information** (File Name, Format, Size, Date Added, Absolute Path).
    3. **Lyrics Preview** (First 5 plain lines + `Show More / Show Less`).
    4. **Acoustic Spectral Analysis (`AudioAnalysisCard`)**.
- **`AudioAnalysisCard` & `SpectrogramView`**:
  - Supports 17 formats (`.flac`, `.mp3`, `.m4a`, `.wav`, `.opus`, `.ogg`, `.wv`, `.ape`, `.tta`, `.aif`, etc.).
  - Caches analysis JSON (`cacheVersion = 4`, FNV-1a path hash + `fileSize` check) and `800x400` PNG in `<filesDir>/audio_analysis_cache/`.
  - `SpectrogramEngine`: Decodes PCM via `MediaExtractor` + `MediaCodec`, computes 300 slices × 8192-pt Hann-windowed radix-2 Cooley-Tukey FFT, estimates `spectralCutoffHz` (`-60 dB` below peak), peak dBFS, RMS dBFS, dynamic range, clipping samples, integrated LUFS, true peak dBTP, and per-channel stats.
  - `SpectrogramView`: Renders `800x400` `ImageBitmap` (`AspectRatio(2f)`) with 90 dB dynamic range mapped through 9-stop Spek thermal palette + sample rate & Nyquist footer labels.

---

## 7. Step-by-Step Checklist
1. Implement `HomeHero.kt`, `HomeSections.kt` (all 10 sections + Online shelves), `HoldBloom.kt`, and `HomeReorder.kt` in `ui/screens/home/`.
2. Upgrade `SongsScreen.kt` & `SongRow.kt`: fix all 9 sort modes, add `FastScroller.kt`, `EnrichmentIndicator.kt`, `SongPlaybackOverlay`, bouncy tap, and multi-select batch actions.
3. Implement `LibraryPins.kt`, `CategoryDetailWrapper`, all category grids/lists (`Albums`, `Artists`, `Genres`, `Folders`, `Playlists`, `Favorites`, `History`, `Downloads`), and `CollectionDetailScreen.kt` (with `AlbumGroups` & drag-reorder).
4. Upgrade `SearchScreen.kt` with `TypingTitle`, idle recents, scored local + `LyricSnippet`, `_KindChips`, `OnlineSearchSliver`, and `SourceSearchSliver`.
5. Implement `SongInfoScreen.kt`, `SpectrogramEngine.kt` (`MediaCodec` PCM decode + 8192-pt FFT), `AudioAnalysisCard.kt`, and `SpectrogramView.kt`.

## 8. Verification Gate
- Holding on Home for 4s triggers bloom ripple + reorder mode; new section order survives app restart.
- Songs FastScroller tracks smoothly across 5,000+ songs with haptic ticks; multi-select delete invokes Android 11+ `MediaStore.createDeleteRequest`.
- Tapping any Album, Artist, Playlist, Folder, or Genre opens `CollectionDetailScreen` with Hero transition, sorting, and playback.
- Search returns scored local tracks (with lyric snippets), online YTM results, and external source results.
- `SongInfoScreen` generates and caches a real FFT spectrogram PNG on device.
