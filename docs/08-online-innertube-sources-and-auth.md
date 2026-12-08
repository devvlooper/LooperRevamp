# 08 — Online (InnerTube), Personalization, MicroG Auth & External Sources

> **Parity Status**: `Partial / Unwired` (`InnerTubeClient.kt` only wires `searchSongs`—leaving `fetchHomeShelves`, `fetchRadioQueue`, `setLike`, `verifyAccount` unused; `StreamResolver.downloadTrackAsM4a()` is unused; `MusicSources.kt` has Subsonic/Jellyfin/Addon/JioSaavn classes that are never instantiated or persisted; `MicrogAuth.kt` & `GoogleWebLoginActivity.kt` have no UI; Taste Engine, Recommendations, Account Sync, Sync Queue, OnlineCache, Monochrome, and Online Screens are missing).  
> **Flavor Gate**: Online streaming & MicroG auth are active ONLY in `github` flavor (`BuildConfig.ENABLE_ONLINE_STREAMING == true`); `play` flavor keeps local library + non-YouTube external sources disabled or strictly compliant.

---

## 1. Source → Target File Mapping

| `looper_music` (Flutter) | `LooperKotlin` (Current) | `LooperKotlin` (Target) |
| --- | --- | --- |
| `lib/features/online/data/innertube.dart` + `parsers.dart` + `online_api.dart` + `content_regions.dart` | `features/online/InnerTubeClient.kt` | Expand `InnerTubeClient.kt` + `OnlineParsers.kt` + `OnlineApi.kt` + `ContentRegions.kt` (46 regions) |
| `lib/features/online/data/stream_resolver.dart` + `online_cache.dart` + `online_playback.dart` + `online_downloader.dart` + `online_settings.dart` | `features/online/StreamResolver.kt` | `StreamResolver.kt` (video resolve + last-byte check), `OnlineCache.kt` (2MB chunked, 5120MB LRU, prefetch 3), `OnlinePlayback.kt`, `OnlineDownloader.kt`, `OnlineSettings.kt` |
| `lib/features/online/data/account_data_sync.dart` + `sync_queue.dart` + `ytm_activity.dart` | *(None)* | `features/online/AccountDataSync.kt`, `SyncQueue.kt`, `YtmActivity.kt` |
| `lib/features/online/data/offline_online_resolver.dart` + `guest_taste_engine.dart` + `guest_feed_service.dart` + `taste_profile_engine.dart` + `recommendation_engine.dart` + `not_interested_store.dart` + `song_traits.dart` | *(None)* | `features/online/OfflineOnlineResolver.kt`, `GuestTasteEngine.kt`, `GuestFeedService.kt`, `TasteProfileEngine.kt`, `RecommendationEngine.kt`, `NotInterestedStore.kt`, `SongTraits.kt` |
| `lib/features/online/presentation/*` (`online_collection_screen.dart`, `online_view_all_screen.dart`, `taste_profiles_screen.dart`, `online_widgets.dart`, `online_shelf_styles.dart`) | *(None)* | `ui/screens/online/OnlineCollectionScreen.kt`, `OnlineViewAllScreen.kt`, `TasteProfilesScreen.kt`, `OnlineShelfViews.kt` |
| `lib/features/microg/*` | `github/MicrogAuth.kt`, `GoogleWebLoginActivity.kt`, `SecretBox.kt` | `features/microg/AccountAuth.kt`, `AuthStore.kt`, `SapisidHasher.kt`, `ui/screens/online/AccountManagementScreen.kt` |
| `lib/features/sources/*` | `features/sources/MusicSources.kt` (unwired) | `MusicSource.kt`, `SourceConfig.kt`, `SourceRegistry.kt`, `SourceResolver.kt`, `TrackMatcher.kt`, `FlacProbe.kt`, `UrlPolicy.kt`, `SecretStore.kt`, `SourceCache.kt`, `MonochromeSource.kt`, `YouTubeSource.kt`, `ui/screens/online/SourcesScreen.kt` + `SourceEditorDialog.kt` |

---

## 2. InnerTube, Streaming, Caching & Downloading

### 2.1 `InnerTubeClient` + `OnlineParsers` + `OnlineApi`
- **Visitor Data**: Minted via `youtubei/v1/visitor_id`, cached 6h in `AppJsonStore("online_visitor")`; rotation capped at 4 swaps / 10 min.
- **Region & Rate Limit**: Normalize 11 restricted regions (`AF, CN, CU, ER, IR, KP, MM, SD, SS, SY, TM`) -> `US`; support 46 `ContentRegions`; retry `400 INVALID_ARGUMENT` once with `en/US`; honor `429 Retry-After` (`30..1800s`, default `300s`).
- **`OnlineParsers`**: Parse all YTM shelf renderers (`musicCarouselShelfRenderer`, `musicShelfRenderer`, `musicResponsiveListItemRenderer`, `musicTwoRowItemRenderer`, `musicPlaylistShelfRenderer`, `musicImmersiveHeaderRenderer`, `musicDetailHeaderRenderer`, `musicResponsiveHeaderRenderer`, `musicEditablePlaylistDetailHeaderRenderer`), distinguishing `CollectionKind.{ALBUM, ARTIST, PLAYLIST, CHART, MOOD}`, `musicVideoType` (`ATV`/`OMV`), `likeStatus`, `setVideoId`, continuations, and `moreSongsBrowseId`.
- **`OnlineApi` Endpoints**: `search` (songs/albums/artists/playlists filters), `get_search_suggestions`, `next` (radio `RDAMVM$id`, `videoCounterpart`, `details`), `browse` (`FEmusic_home`, `homeMore`, `listItems` up to 50 pages @ 800ms pacing), `account/account_menu`, `lyrics` (`MPLY...`).

### 2.2 `StreamResolver`, `OnlineCache` & `OnlineDownloader`
- **`StreamResolver`**:
  - 20s resolve budget, LRU-128 memory cache, client cascade (`VISIONOS` up to 3 attempts w/ visitor rotation + `Range: bytes=(len-1)-(len-1)` validation -> `ANDROID_VR` -> `IOS`).
  - Quality selection by network type (`wifi` vs `metered`): `LOW` (lowest bitrate), `NORMAL` (~128 kbps), `HIGH` (highest bitrate, `mp4Only` option).
  - Add `resolveVideo(videoId, maxHeight)` (480p metered / 720p unmetered progressive `video/mp4` `avc1`) for YouTube video artwork.
- **`OnlineCache`**:
  - Bounded 2 MiB ranged GETs into `<cacheDir>/online_audio/<videoId>.{m4a,webm}` via `.partial` atomic move, single-flight coalescing, 1 retry on 403, prefetch next **3** queue tracks, LRU eviction above 120% of `cacheLimitMB` (default **5120 MB**) protecting favorites and `playCount > 2`.
- **`OnlinePlayback`**:
  - `sourceFor(song)`: `OfflineOnlineResolver.localTwin(song)` (when `preferLocal`) -> `OnlineCache` -> `StreamResolver`.
  - **`persist()`**: Fix `LooperKotlin` bug (`SongEntity(id = 0)`) by persisting played `yt:`/`src:` rows into Room so online play counts, listen time, favorites, and playlist membership persist!
- **`OnlineDownloader`**:
  - Queue concurrency = 2. For `downloadQuality == HIGH`, tries `SourceResolver.downloadStream()` -> `SourceCache` first, else `OnlineCache.download(mp4Only = true)`.
  - Enriches metadata via `OnlineApi.details`, fetches & crops 16:9 `i.ytimg.com` covers to 1:1 PNG (or upsizes `googleusercontent` `=w1200-h1200-l90-rj`), writes tags + cover via `jaudiotagger`, saves to `/storage/emulated/0/Music/Looper` (or user download dir), inserts into Room, and triggers `MediaScannerConnection.scanFile`.

---

## 3. MicroG Auth, `SAPISIDHASH` & Account Sync

### 3.1 Auth Flow (`features/microg/`)
- **Flavor Split**: Keep `github/MicrogAuth.kt` (`app.revanced.android.gms`, `com.mgoogle.android.gms`, `com.google.android.gms` `AccountManager` with spoofed YTM SHA-1 `afb0fed5eeaebdd86f56a97742f4b6b33ef59875` & scope `weblogin:service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F`) and `play/MicrogAuth.kt` (`variant = "none"`).
- **`GoogleWebLoginActivity`**: Loads microG `startUrl` (or Google `ServiceLogin`), clears cookies, watches navigation to `music.youtube.com`, reads `CookieManager` cookies, extracts `SAPISID` / `__Secure-3PAPISID`.
- **`SapisidHasher` & `AuthStore`**: Computes `SAPISIDHASH <ts>_<sha1("$ts $sapisid https://music.youtube.com")>` for authenticated `InnerTube` calls. Seals `AuthSession` JSON with `SecretBox` (`AndroidKeyStore` AES-256-GCM) to `<filesDir>/account_session`.
- **UI**: Build `AccountManagementScreen` (MicroG/WebView sign-in, account switcher, `useAccount`, `privateSession` 6h auto-expiry, `sendHistoryToYouTube`, `sendDislikesToYouTube`, `SyncQueue` pending badge + manual flush).

### 3.2 `AccountDataSync` & `SyncQueue`
- **`AccountDataSync`**: Pulls `FEmusic_library_corpus_artists`, `FEmusic_liked_playlists`, `FEmusic_liked_albums`, `VLLM`/`FEmusic_liked_videos`, `FEmusic_history` (up to 30 pages each) into `AppJsonStore` + provides optimistic updates.
- **`SyncQueue`**: Persists pending mutations (`ytm_sync_queue_v1`, 7-day TTL, backoffs `[5s, 30s, 2m, 10m, 1h]`, collapses opposing ops, pauses on `401`, drops `400/403/404`) for: `like`/`dislike`/`removelike`, `subscribe`/`unsubscribe`, `savePlaylist`/`unsavePlaylist`, `playlistAdd`/`playlistRemove`, `feedback`, and `history` (`playbackTracking.videostatsPlaybackUrl`).

---

## 4. Personalization, Taste Engine & Online UI

1. **`OfflineOnlineResolver`**: Matches local tracks <-> `yt:` twins (persistent `guest_resolver_cache_v2`, max 500, 30d hit / 7d miss TTL, prioritizes `ATV > OMV`, Jaccard similarity `>= 0.6`, `<= 10s` duration delta).
2. **`GuestTasteEngine` & `GuestFeedService`**: 4-tier cold-start ladder (`0`: `OnlineApi.home`, `1`: 1 radio + 1 artist, `2`: quick picks + artist + genre, `3`: 6 personalized shelves) with 14d play decay, 90d favorite decay, skip penalty (`duration > 30s && listened < 30s`), and Unicode script detection.
3. **`TasteProfileEngine` (`taste_profile_v2`)**: Extracts `SongTraits` (`genre:`, `mood:`, `type:`, `lang:`), tracks `rising`, `dayPart`, and `fading` artists, forms up to 4 multi-taste clusters, and reserves **20% exploration holdback** in `rankCandidates()`.
4. **`RecommendationEngine` & `NotInterestedStore`**: Powers `queueContinuation`, `forYou`, `discover`, `buildMixShelves`, `rerank`, `playlistSuggestions` while honoring blocked `videoId`s / artists.
5. **Online UI Screens**:
   - `OnlineCollectionScreen`: Full album/artist/playlist/chart detail, pagination, YTM playlist editing, `playNext`/`addToQueue`, suggested songs, Download button.
   - `OnlineViewAllScreen`: Grid/list view-all for home shelves and `moreSongsBrowseId`.
   - `TasteProfilesScreen`: Displays active `TasteProfileSnapshot`, rising/fading/day-part artists, clusters, and traits.

---

## 5. External Music Sources (`features/sources/`)

Wire and complete the multi-source stack already stubbed in `MusicSources.kt`:
- **Unified `MusicSource` Contract & `SourceRegistry`**: Ordered list `[Monochrome (off), JioSaavn (off), YouTube (on)]` + user-added `Addon`, `Jellyfin`, `Subsonic` configs persisted in `AppJsonStore("sources")`. Credentials (`src_<id>`) stored via `SecretStore` (Android `SecretBox`).
- **`UrlPolicy`**: Reject dangerous schemes (`file`, `fd`, `lavf`, `data`, `javascript`); require HTTPS on public hosts while allowing HTTP on private LAN/loopback/Tailscale/`*.local`.
- **`TrackMatcher` & `FlacProbe`**: Version-marker guard (`live`, `acoustic`, `remix`, `slowed`, etc.) + score ranking; 10m-cached 64-byte Range probe verifying FLAC/WAV/AIFF/MP3 magic and rejecting HTML/DRM/encrypted MP4.
- **`SourceResolver`**:
  - `forYouTube(song, quality)`: Local twin -> `SourceCache` (`2048 MB` LRU) -> enabled sources beating YouTube iff lossless or `kbps > 256` (skipped on metered mobile cap) -> `OnlinePlayback` fallback. Caches after 15s (skipping Monochrome).
  - `forSource(song, quality)`: Local twin -> `SourceCache` -> pinned source -> cross-source failover.
- **Add Missing Providers**: `MonochromeSource` (`https://tracks.monochrome.st`, 2m cooldown on 429/503), `YouTubeSource` adapter, plus `AddonSource`, `JellyfinSource`, `SubsonicSource`, `JioSaavnSource` (DES-ECB `'38346591'` + CDN `_96`/`_160`/`_320` + MP4 `ftyp` check).
- **UI**: Build `SourcesScreen` (reorder priority, enable/disable, status pill, add source) and `SourceEditorDialog` (URL/auth/test-connection for Addon, Jellyfin, Subsonic).

---

## 6. Step-by-Step Checklist
1. Expand `InnerTubeClient.kt` + add `OnlineParsers.kt`, `OnlineApi.kt`, `ContentRegions.kt`, `OnlineCache.kt`, `OnlinePlayback.kt` (persisting `yt:`/`src:` rows to Room), and wire `OnlineDownloader.kt`.
2. Build `AccountAuth.kt`, `AuthStore.kt`, `SapisidHasher.kt`, `AccountDataSync.kt`, `SyncQueue.kt`, `YtmActivity.kt`, and `AccountManagementScreen.kt` (wired to `MicrogAuth` & `GoogleWebLoginActivity`).
3. Implement `OfflineOnlineResolver`, `SongTraits`, `GuestTasteEngine`, `GuestFeedService`, `TasteProfileEngine`, `RecommendationEngine`, and `NotInterestedStore`.
4. Build `OnlineCollectionScreen.kt`, `OnlineViewAllScreen.kt`, `TasteProfilesScreen.kt`, and `OnlineShelfViews.kt` (11 shelf archetypes).
5. Wire `MusicSources.kt` -> full `SourceRegistry`, `SourceResolver`, `TrackMatcher`, `FlacProbe`, `SecretStore`, `SourceCache`, `MonochromeSource`, `YouTubeSource`, `SourcesScreen.kt`, and `SourceEditorDialog.kt`.

## 7. Verification Gate
- On `github` flavor: Home loads personalized `OnlineShelfView`s; signing in via MicroG or WebView loads YTM Library playlists/likes/history; queuing YouTube radio extends continuously; downloading a track writes tagged `.m4a` into `Music/Looper` and adds it to Room.
- External sources (`Jellyfin`, `Subsonic`, `JioSaavn`, `Monochrome`, `Addon`) appear in Search, resolve streams seamlessly, and fail over on error.
- On `play` flavor: YouTube/MicroG streaming paths remain cleanly gated off.
