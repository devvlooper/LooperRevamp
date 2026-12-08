# 07 — Database, 3-Source Library Scanner, MediaStore Write & Backup

> **Parity Status**: `Partial` (`LooperDatabase` v1 has 5 entities with many unused columns; `LibraryScanner.kt` has a bug rebuilding albums/artists BEFORE enrichment so `AlbumEntity.artPath` & `ArtistEntity.artPath` stay `null`, lacks SAF trees & iTunes/Deezer artwork fetchers & `MediaStoreWriteService`; `BackupManager.kt` omits settings/EQ presets/UI import/password prompts and has no M3U/playlist importer).

---

## 1. Source → Target File Mapping

| `looper_music` (Flutter) | `LooperKotlin` (Current) | `LooperKotlin` (Target) |
| --- | --- | --- |
| `lib/features/library/domain/models/models.dart` + `db_service.dart` | `data/db/Entities.kt`, `Daos.kt`, `LooperDatabase.kt` | Room v2 (`Entities.kt`, `Daos.kt`, `MIGRATION_1_2`), wire all unused columns + reactive queries |
| `lib/core/services/storage/local_json_store.dart` | *(None)* | `core/preferences/AppJsonStore.kt` (typed/raw JSON cache files in `filesDir/local_prefs/`) |
| `lib/features/library/domain/artist_names.dart` + `song_full_plays.dart` | Basic split in `LibraryScanner` | `data/scanner/ArtistNames.kt`, `SongFullPlays.kt` |
| `lib/features/library/data/scanner/*` + `saf_folder_service.dart` + `storage_access.dart` | `data/scanner/LibraryScanner.kt` (buggy order, no SAF) | `LibraryScanner.kt` (3-source merge + fixed 2-pass), `MediaStoreSource.kt`, `SafFolderService.kt`, `StorageAccess.kt`, `ArtworkLookup.kt` |
| `lib/features/library/data/services/*` (`artist_catalog.dart`, `artist_image_service.dart`, `artwork_downloader_service.dart`) | *(None)* | `data/scanner/ArtistCatalog.kt`, `ArtistImageService.kt`, `ArtworkDownloaderService.kt` |
| `lib/core/services/storage/media_store_write_service.dart` + `MainActivity.kt` | *(None)* | `data/scanner/MediaStoreWriteService.kt` (`jaudiotagger` write + `RecoverableSecurityException` + `createDeleteRequest`) |
| `lib/core/services/storage/import_export_service.dart` + `backup_crypto.dart` + `playlist_formats.dart` | `data/backup/BackupManager.kt` (no settings, no UI import) | Expand `BackupManager.kt` (full v3 incl. `AppSettings`, EQ presets, encrypted `AuthSession`) + `PlaylistFormats.kt` (11 formats) |

---

## 2. Database & JSON Store Contracts

### 2.1 Room Schema Upgrades (`Entities.kt`, `Daos.kt`, `LooperDatabase.kt`)
Wire ALL existing columns and add missing indices:
- **`SongEntity`**:
  - Wire `lastPositionMs` (save every `60s` & on track switch when `keepSongProgress` is on; reset to `0` if within `3s` of end), `hasCustomEqualizer`, `equalizerGains`, `lyricsOffsetMs` (mutable via Lyrics Editor), `needsEnrichment` (Pass-2 queue), `totalListenedMs` (strictly accumulated from `isPlaying == true` ticks).
  - Support remote virtual paths: `yt:<videoId>` and `src:<configId>:<trackId>`.
- **`AlbumEntity`**: Populate `artPath`, `artist`, `year` cleanly after Pass-2 enrichment (`rebuildAlbumsAndArtists` must run **after** enrichment or update incrementally!).
- **`ArtistEntity`**: Wire `artistImageUrl` (local cached Deezer portrait path) and `artistImageLocked` (prevents auto-overwrite after manual edit).
- **`PlaylistEntity`**: Wire `coverPath` and `lastPlayed`; support ordered `songPaths` containing local, `yt:`, and `src:` paths.
- **`PlayEventEntity`**: Prune oldest `500` rows automatically once count exceeds `20,000` (matching `listen_tracking.dart`).

### 2.2 `AppJsonStore.kt` (`filesDir/local_prefs/<key>.json`)
Replicate `LocalJsonStore` with in-memory `ConcurrentHashMap` cache + atomic `Dispatchers.IO` writes for non-Room preferences & caches:
- `excluded_folders`, `quality_reports`, `sources`, `online_visitor`, `ytm_sync_queue_v1`, `taste_profile_v2`, `online_taste`, `not_interested`, `rec_search_cache_v1`, `guest_resolver_cache_v2`, `online_account_*_v1`, `online_download_dirs`, `animated_artwork_*`, `yt_video_counterpart_v1`, `crossmix_settings_v1`, `crossmix_analysis_v2_*`, `audio_lab_settings_v1`, `custom_eq_presets`, `autoeq_*`, `bitperfect_blockers_backup_v1`, `support_sheet`, `remote_messages_v1`, `update_notified_version`.

---

## 3. 3-Source Library Scanner & Metadata Enrichment

### 3.1 Supported Formats & Storage Roots (`StorageAccess.kt`)
- **16 Supported Extensions**: `mp3, flac, wav, m4a, aac, ogg, opus, wma, alac, aiff, aif, wv, mpc, ape, dsf, dff`.
- **Roots**: When `MANAGE_EXTERNAL_STORAGE` is granted (`github` flavor), `wholeStorageRoots()` scans `/storage/emulated/0` + removable SD/USB volumes under `/storage` (excluding `self`, `emulated`). Otherwise uses user-selected folders + SAF persisted trees + 12 default roots.
- **Exclusions**: Respect `excluded_folders`, `/android/data/`, `/android/obb/`, `.cache`, `.nomedia`, dot-files, plus ringtones/notifications/alarms/WhatsApp/Telegram (`ptt-`/`aud-`) unless `includeSystemAndMessagingAudio == true`.

### 3.2 3-Source Discovery Merge
1. **Direct Filesystem Walk** (coroutine `Dispatchers.IO` directory walk).
2. **Android `MediaStore` Query** (15s cache, `MediaStore.Audio.Media.EXTERNAL_CONTENT_URI`, `GENRE` on API 30+, `IS_MUSIC != 0 OR IS_MUSIC IS NULL`).
3. **SAF Persisted Trees (`SafFolderService.kt`)**:
   - Launch `ActivityResultContracts.OpenDocumentTree`, call `takePersistableUriPermission(READ | WRITE)`.
   - Traverse persisted `DocumentsContract` tree URIs (`15s` cache), resolving `com.android.externalstorage.documents` IDs (`primary:...` -> `/storage/emulated/0/...`, `<volId>:...` -> `/storage/<volId>/...`).

### 3.3 Fixed Two-Pass Enrichment Pipeline
1. **Pass 1 (Fast Discovery)**: Insert/update `SongEntity` rows immediately with filename-parsed fallback metadata and `needsEnrichment = true` in batches of `25`.
2. **Pass 2 (Enrichment, Concurrency = 3, `EnrichmentIndicator` flow)**:
   - Tag reading via `jaudiotagger` + `MediaMetadataRetriever` fallback (148-entry ID3v1 genre table).
   - Embedded lyrics check: `Id3SyltReader` (MP3 `SYLT`/`SLT`) -> `jaudiotagger` `FieldKey.LYRICS` -> sidecar `.lrc`.
   - Artwork resolution cascade:
     1. Embedded picture (`jaudiotagger` / `MMR`) -> saved to `<filesDir>/album_art/<album>_<hash>.jpg`.
     2. `ArtworkLookup.findFolderArtwork` (`cover/folder/front/album/art.{jpg,png,jpeg,webp}` in track dir or parent disc dir).
     3. `ArtworkDownloaderService` (iTunes Search `100x100bb -> 600x600bb`) when `enableInternet && downloadArtwork`.
   - **CRITICAL FIX**: Rebuild/upsert `AlbumEntity` (including `artPath`, `artist`, `year`) and run `ArtistCatalog.sync()` (using **`ArtistNames`** smart strong/weak separator rules so `"Tyler, The Creator"` is never split!) **AFTER** enrichment updates each batch!
   - **Background Artist Portraits (`ArtistImageService.kt`)**: Fetch from `https://api.deezer.com/search/artist?q=...&limit=10`, filter out placeholder URLs `/artist//` & known placeholder byte sizes `{16802, 5922, 2603}`, cache to `<filesDir>/artist_images/<name>_<hash>.jpg`, throttled `2000ms` per artist, skipping `artistImageLocked == true`.

---

## 4. Android Scoped Storage Write, Rename & Delete (`MediaStoreWriteService.kt`)

Implement full Android 10–15 (`minSdk 29`+) scoped storage consent flows via `ActivityResultLauncher<IntentSenderRequest>` in `MainActivity`:
- **`writeMediaTags(song, title, artist, album, genre, year, lyrics, newArtworkPath?)`**:
  - Write via `jaudiotagger` (`FieldKey.{TITLE, ARTIST, ALBUM, GENRE, YEAR, LYRICS}` + optional `ArtworkFactory` cover) -> `MediaScannerConnection.scanFile`.
  - If `SecurityException` / `EACCES` (or `RecoverableSecurityException` on API 29, or `MediaStore.createWriteRequest` on API 30+), emit pending `IntentSender` to `MainActivity`, await user grant, and retry automatically.
- **`renameMediaFile(path, newFileName)`**: Direct rename or `MediaStore.Audio.Media.DISPLAY_NAME` update with write-request consent fallback + update Room `SongEntity.path` & `PlaylistEntity.songPaths`.
- **`deleteMediaFiles(paths)`**: Use `MediaStore.createDeleteRequest` (API 30+ batch consent sheet) or `RecoverableSecurityException` (API 29), remove from Room, and prune orphaned `AlbumEntity` / `ArtistEntity` rows.

---

## 5. Full Backup & 11-Format Playlist Importer

1. **`BackupManager.kt` (Version 3 Parity)**:
   - Export/Import: `favorites`, `playlists` (merging/preserving `yt:`/`src:` paths & `coverPath`), `playStats` (`playCount`, `totalListenedMs`, `lastPlayed`, `isFavorite`, `lyricsOffsetMs`), `custom_eq_presets`, `excludedFolders`, **full `AppSettingsState`**, and optional **password-encrypted `AuthSession`** (`PBKDF2-HMAC-SHA256` 310,000 iterations + 16-byte salt + `AES-256-GCM`).
   - UI Integration: File picker (`CreateDocument("application/json")` / `OpenDocument`) + optional password dialog in Settings -> Backup & Logs.
2. **`PlaylistFormats.kt` + `M3uSongMatcher`**:
   - Parse all 11 formats: `m3u`, `m3u8`, `pls`, `xspf`, `wpl`, `zpl`, `smil`, `smi`, `mpcpl`, `aimppl`, `aimppl4` (detecting UTF-16 BOM, UTF-8, Latin-1).
   - Match file paths/titles against local `SongEntity` library (ignoring raw `http://`/`https://` stream URLs) and create `PlaylistEntity` rows.

---

## 6. Step-by-Step Checklist
1. Create `AppJsonStore.kt`, `ArtistNames.kt`, and `SongFullPlays.kt`; upgrade `LooperDatabase` to v2 wiring all unused columns & event pruning.
2. Implement `StorageAccess.kt`, `SafFolderService.kt` (w/ `MainActivity` `OpenDocumentTree` launcher), and `ArtworkLookup.kt`.
3. Fix `LibraryScanner.kt` Pass-1/Pass-2 ordering so `AlbumEntity.artPath` & `ArtistEntity.artPath` populate immediately; add `ArtistCatalog`, `ArtworkDownloaderService`, and `ArtistImageService`.
4. Implement `MediaStoreWriteService.kt` with `RecoverableSecurityException` / `createWriteRequest` / `createDeleteRequest` consent flow in `MainActivity`.
5. Expand `BackupManager.kt` (full settings + EQ presets + encrypted `AuthSession` + SAF export/import) and create `PlaylistFormats.kt` (11 formats).

## 7. Verification Gate
- Initial library scan populates `AlbumEntity.artPath` and `ArtistEntity.artPath` (no missing album/artist covers).
- Adding a SAF folder persists across reboots and scans its audio files.
- Editing tags or batch-deleting songs triggers Android's system consent prompt cleanly on scoped storage and updates Room + UI immediately.
- Importing an `.m3u8`/`.pls`/`.xspf` file creates a playable playlist; exporting & re-importing encrypted JSON backup restores playlists, stats, settings, and EQ presets.
