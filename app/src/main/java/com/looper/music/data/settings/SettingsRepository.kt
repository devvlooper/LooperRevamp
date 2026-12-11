package com.looper.music.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.looper.music.core.defaults.AlbumSortOption
import com.looper.music.core.defaults.AnimatedArtworkMode
import com.looper.music.core.defaults.AnimatedArtworkSource
import com.looper.music.core.defaults.AppBackgroundMode
import com.looper.music.core.defaults.AppBlurStyle
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.defaults.ArtistSortOption
import com.looper.music.core.defaults.ArtworkVisualizerColorMode
import com.looper.music.core.defaults.ArtworkVisualizerConfig
import com.looper.music.core.defaults.ArtworkVisualizerIntensity
import com.looper.music.core.defaults.ArtworkVisualizerType
import com.looper.music.core.defaults.CollectionSortOption
import com.looper.music.core.defaults.GenreSortOption
import com.looper.music.core.defaults.LibrarySortOption
import com.looper.music.core.defaults.LyricLineTransition
import com.looper.music.core.defaults.LyricsAlignment
import com.looper.music.core.defaults.LyricsBgKind
import com.looper.music.core.defaults.LyricsStyle
import com.looper.music.core.defaults.LyricsSyncStyle
import com.looper.music.core.defaults.LyricsTextCase
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.defaults.OnlineQuality
import com.looper.music.core.defaults.PlayerBackgroundMode
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.core.defaults.ProgressBarStyle
import com.looper.music.core.defaults.ProgressThumbStyle
import com.looper.music.core.defaults.QualityBadgeColors
import com.looper.music.core.defaults.QualityBadgeConfig
import com.looper.music.core.defaults.QualityBadgeField
import com.looper.music.core.defaults.QualityBadgeIcon
import com.looper.music.core.defaults.QualityBadgeLayout
import com.looper.music.core.defaults.QualityBadgeLook
import com.looper.music.core.defaults.QualityBadgeSeparator
import com.looper.music.core.defaults.QualityBadgeShape
import com.looper.music.core.defaults.RepeatMode
import com.looper.music.core.defaults.SongSortOption
import com.looper.music.core.defaults.SourceQuality
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "looper_settings")

typealias AppSettings = AppSettingsState

object AppAccent
object SheetBlur

data class AppSettingsState(
    val id: Long = 0L,
    // --- Core Theme & Colors (existing fields kept first with exact names & defaults) ---
    val darkTheme: Boolean = AppDefaults.DARK_THEME,
    val enableDynamicTheming: Boolean = AppDefaults.ENABLE_DYNAMIC_THEMING,
    val dynamicAccentColor: Boolean = AppDefaults.DYNAMIC_ACCENT_COLOR,
    val saveDynamicColor: Boolean = AppDefaults.SAVE_DYNAMIC_COLOR,
    val accentColor: Int = AppDefaults.ACCENT_COLOR,
    val accentVibrancy: Float = AppDefaults.DEFAULT_ACCENT_VIBRANCY,
    val customFontFamily: String = AppDefaults.CUSTOM_FONT_FAMILY,
    val playerStyle: PlayerStyle = PlayerStyle.fromId(AppDefaults.PLAYER_STYLE),
    val lyricsStyle: LyricsStyle = LyricsStyle.fromId(AppDefaults.LYRICS_STYLE),
    val enablePlayerGradient: Boolean = AppDefaults.ENABLE_PLAYER_GRADIENT,
    val animatePlayerGradient: Boolean = AppDefaults.ANIMATE_PLAYER_GRADIENT,
    val playerLyricLine: Boolean = AppDefaults.PLAYER_LYRIC_LINE,
    val showQualityBadge: Boolean = true,
    val showAlbumNextToArtist: Boolean = true,
    val shuffle: Boolean = AppDefaults.SHUFFLE,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val volume: Float = AppDefaults.VOLUME,
    val lastPlayedSongId: Long? = null,
    val lastPositionMs: Long = 0L,
    val stopOnTaskRemoved: Boolean = AppDefaults.STOP_ON_TASK_REMOVED,
    val persistQueue: Boolean = AppDefaults.PERSIST_QUEUE,
    val keepSongProgress: Boolean = AppDefaults.KEEP_SONG_PROGRESS,
    val resumeOnBluetoothConnect: Boolean = AppDefaults.RESUME_ON_BLUETOOTH_CONNECT,
    val resumeOnStart: Boolean = AppDefaults.RESUME_ON_START,
    val disableHaptics: Boolean = false,
    val hapticStrength: Int = 0,
    val equalizerEnabled: Boolean = false,
    val enableInternet: Boolean = AppDefaults.ENABLE_INTERNET,
    val songSortOption: SongSortOption = SongSortOption.TitleAZ,
    val sortAscending: Boolean = AppDefaults.DEFAULT_SORT_ASCENDING,
    val keepScreenAwake: Boolean = AppDefaults.KEEP_SCREEN_AWAKE,

    // --- Appearance / Background / Blur / Darkness ---
    val keepBackgroundGradient: Boolean = AppDefaults.KEEP_BACKGROUND_GRADIENT,
    val animateBackgroundGradient: Boolean = AppDefaults.ANIMATE_BACKGROUND_GRADIENT,
    val appBlurStylePref: String? = null,
    val playerBlurStylePref: String? = null,
    val disableBlur: Boolean = AppDefaults.DISABLE_BLUR,
    val alwaysBlurSheets: Boolean = AppDefaults.ALWAYS_BLUR_SHEETS,
    val sheetBlurIntensity: Float = AppDefaults.SHEET_BLUR_INTENSITY,
    val pageHeaderBlur: Boolean = AppDefaults.PAGE_HEADER_BLUR,
    val pageHeaderBlurPref: Boolean? = null,
    val headerBlurIntensity: Float = AppDefaults.HEADER_BLUR_INTENSITY,
    val statusBarBlur: Boolean = AppDefaults.STATUS_BAR_BLUR,
    val statusBarBlurIntensity: Float = AppDefaults.STATUS_BAR_BLUR_INTENSITY,
    val homeDarkness: Float = AppDefaults.HOME_DARKNESS,
    val songsDarkness: Float = AppDefaults.SONGS_DARKNESS,
    val libraryDarkness: Float = AppDefaults.LIBRARY_DARKNESS,
    val musicDarkness: Float = AppDefaults.MUSIC_DARKNESS,
    val lyricsDarkness: Float = AppDefaults.LYRICS_DARKNESS,
    val desktopBackgroundDarkness: Float = AppDefaults.DEFAULT_DESKTOP_BACKGROUND_DARKNESS,
    val playerBlurIntensity: Float = AppDefaults.PLAYER_BLUR_INTENSITY,
    val lyricsBlurIntensity: Float = AppDefaults.LYRICS_BLUR_INTENSITY,
    val customBackgroundImagePath: String? = null,
    val bgBrightness: Float = AppDefaults.BG_BRIGHTNESS,
    val bgOpacity: Float = AppDefaults.BG_OPACITY,

    // --- Music Bar & Navbar ---
    val musicBarStyle: MusicBarStyle = MusicBarStyle.Pill,
    val musicBarStylePref: String? = null,
    val blurMusicBar: Boolean = AppDefaults.BLUR_MUSIC_BAR,
    val musicBarBlurIntensity: Float = AppDefaults.MUSIC_BAR_BLUR_INTENSITY,
    val frostedMusicBar: Boolean = AppDefaults.FROSTED_MUSIC_BAR,
    val frostedMusicBarPref: Boolean? = null,
    val pillMusicBar: Boolean = AppDefaults.PILL_MUSIC_BAR,
    val pillMusicBarPref: Boolean? = null,
    val navbarStyle: NavbarStyle = NavbarStyle.Premium,
    val navbarStylePref: String? = null,
    val blurNavbar: Boolean = AppDefaults.BLUR_NAVBAR,
    val navbarBlurIntensity: Float = AppDefaults.NAVBAR_BLUR_INTENSITY,
    val classicNavbar: Boolean = AppDefaults.CLASSIC_NAVBAR,

    // --- Display & Home Rows ---
    val forceHighRefreshRate: Boolean = AppDefaults.FORCE_HIGH_REFRESH_RATE,
    val artistGroupByAlbum: Boolean = AppDefaults.ARTIST_GROUP_BY_ALBUM,
    val showAlbumInQuickPicks: Boolean = AppDefaults.SHOW_ALBUM_IN_QUICK_PICKS,
    val showCachedSongs: Boolean = AppDefaults.SHOW_CACHED_SONGS,
    val showHomeArtists: Boolean = AppDefaults.SHOW_HOME_ARTISTS,
    val showHomeAlbums: Boolean = AppDefaults.SHOW_HOME_ALBUMS,
    val showHomeGenres: Boolean = AppDefaults.SHOW_HOME_GENRES,
    val showHomeRecent: Boolean = AppDefaults.SHOW_HOME_RECENT,
    val showHomePlaylists: Boolean = AppDefaults.SHOW_HOME_PLAYLISTS,
    val homeSectionOrder: List<String> = AppDefaults.defaultHomeSectionOrder,
    val libraryPins: List<String> = emptyList(),

    // --- Fonts & Typography ---
    val uiScale: Float = AppDefaults.UI_SCALE,
    val desktopUiScale: Float = AppDefaults.DESKTOP_UI_SCALE,
    val letterSpacingPercent: Float = AppDefaults.LETTER_SPACING_PERCENT,
    val useNewFont: Boolean = AppDefaults.USE_NEW_FONT,
    val customFontWeight: Int = AppDefaults.CUSTOM_FONT_WEIGHT,
    val customFontWeightDelta: Int = AppDefaults.CUSTOM_FONT_WEIGHT_DELTA,
    val useNewFontLyrics: Boolean = AppDefaults.USE_NEW_FONT_LYRICS,
    val customFontFamilyLyrics: String? = AppDefaults.CUSTOM_FONT_FAMILY_LYRICS,
    val customFontWeightLyrics: String = AppDefaults.CUSTOM_FONT_WEIGHT_LYRICS,
    val lyricsFontScale: Float = AppDefaults.LYRICS_FONT_SCALE,
    val lyricsWeightOverride: Int = AppDefaults.LYRICS_WEIGHT_OVERRIDE,
    val lyricsItalic: Boolean = AppDefaults.LYRICS_ITALIC,
    val lyricsLineSpacing: Float = AppDefaults.LYRICS_LINE_SPACING,
    val lyricsTextCase: LyricsTextCase = LyricsTextCase.Auto,
    val lyricsAlignment: LyricsAlignment = LyricsAlignment.Auto,
    val customFontWeightLyricsDelta: Int = AppDefaults.CUSTOM_FONT_WEIGHT_LYRICS_DELTA,
    val activeLyricsFontWeightDelta: Int = AppDefaults.ACTIVE_LYRICS_FONT_WEIGHT_DELTA,

    // --- Now Playing & Visuals ---
    val immersiveBackground: Boolean = AppDefaults.ANIMATED_ARTWORK_IMMERSIVE_BACKGROUND,
    val playerDynamicBackground: Boolean = AppDefaults.PLAYER_DYNAMIC_BACKGROUND,
    val playerStyleBlur: Boolean = AppDefaults.PLAYER_STYLE_BLUR,
    val playerStyleAccent: Boolean = AppDefaults.PLAYER_STYLE_ACCENT,
    val cardBlackBackground: Boolean = AppDefaults.CARD_BLACK_BACKGROUND,
    val cardAccentBackground: Boolean = AppDefaults.CARD_ACCENT_BACKGROUND,
    val cardAccentColors: Boolean = AppDefaults.CARD_ACCENT_COLORS,
    val fullAccentColors: Boolean = AppDefaults.FULL_ACCENT_COLORS,
    val m3StyledIcons: Boolean = AppDefaults.M3_STYLED_ICONS,
    val enableSlideGesture: Boolean = AppDefaults.ENABLE_SLIDE_GESTURE,
    val playerLyricLineTransition: LyricLineTransition = LyricLineTransition.Cube,
    val playerArtScale: Float = AppDefaults.PLAYER_ART_SCALE,
    val likeCelebrationAnimation: Boolean = AppDefaults.LIKE_CELEBRATION_ANIMATION,
    val showRemainingTime: Boolean = AppDefaults.SHOW_REMAINING_TIME,
    val segmentedUtilityButtons: Boolean = AppDefaults.SEGMENTED_UTILITY_BUTTONS,
    val disableAnimatedDuration: Boolean = AppDefaults.DISABLE_ANIMATED_DURATION,

    // --- Quality Badge ---
    val qualityBadgeLook: Int = AppDefaults.QUALITY_BADGE_LOOK,
    val qualityBadgeIcon: Int = AppDefaults.QUALITY_BADGE_ICON,
    val qualityBadgeColors: Int = AppDefaults.QUALITY_BADGE_COLORS,
    val qualityBadgeSeparator: Int = AppDefaults.QUALITY_BADGE_SEPARATOR,
    val qualityBadgeShape: Int = AppDefaults.QUALITY_BADGE_SHAPE,
    val qualityBadgeLayout: Int = AppDefaults.QUALITY_BADGE_LAYOUT,
    val qualityBadgeFields: Int = AppDefaults.QUALITY_BADGE_FIELDS,

    // --- Progress Bar Style ---
    val disableSquiggle: Boolean = AppDefaults.DISABLE_SQUIGGLE,
    val progressBarThickness: Float = AppDefaults.PROGRESS_BAR_THICKNESS,
    val progressWaveHeight: Float = AppDefaults.PROGRESS_WAVE_HEIGHT,
    val progressWaveLength: Float = AppDefaults.PROGRESS_WAVE_LENGTH,
    val progressWaveSpeed: Float = AppDefaults.PROGRESS_WAVE_SPEED,
    val progressThumbStyle: Int = AppDefaults.PROGRESS_THUMB_STYLE,
    val progressThumbWidth: Float = AppDefaults.PROGRESS_THUMB_WIDTH,
    val progressThumbHeight: Float = AppDefaults.PROGRESS_THUMB_HEIGHT,
    val progressThumbGap: Float = AppDefaults.PROGRESS_THUMB_GAP,
    val progressInactiveOpacity: Float = AppDefaults.PROGRESS_INACTIVE_OPACITY,
    val progressWaveFromStart: Boolean = AppDefaults.PROGRESS_WAVE_FROM_START,
    val progressFreezeWhenPaused: Boolean = AppDefaults.PROGRESS_FREEZE_WHEN_PAUSED,
    val progressGrowThumbOnDrag: Boolean = AppDefaults.PROGRESS_GROW_THUMB_ON_DRAG,

    // --- Artwork Visualizer ---
    val artworkVisualizerType: Int = AppDefaults.ARTWORK_VISUALIZER_TYPE,
    val artworkVisualizerIntensity: Int = AppDefaults.ARTWORK_VISUALIZER_INTENSITY,
    val artworkVisualizerColors: Int = AppDefaults.ARTWORK_VISUALIZER_COLORS,
    val artworkVisualizerSyncMs: Int = AppDefaults.ARTWORK_VISUALIZER_SYNC_MS,

    // --- Animated Artworks ---
    val animatedArtworkMode: AnimatedArtworkMode = AnimatedArtworkMode.Always,
    val animatedArtworkSource: AnimatedArtworkSource = AnimatedArtworkSource.AppleThenYoutube,
    val animateAlbumCover: Boolean = AppDefaults.ANIMATED_ARTWORK_ANIMATE_ALBUM_COVER,
    val animateAlbumCoverByStyleJson: String = "{}",
    val ambientGlow: Boolean = AppDefaults.ANIMATED_ARTWORK_AMBIENT_GLOW,
    val animatedArtworkCacheLimitMb: Int = AppDefaults.ANIMATED_ARTWORK_CACHE_LIMIT_MB,

    // --- Lyrics ---
    val lyricsSyncStyle: LyricsSyncStyle = LyricsSyncStyle.fromId(AppDefaults.LYRICS_SYNC_STYLE),
    val dynamicLyrics: Boolean = AppDefaults.DYNAMIC_LYRICS,
    val dynamicColorActiveLyrics: Boolean = AppDefaults.DYNAMIC_COLOR_ACTIVE_LYRICS,
    val activeLyricsIntensity: Float = AppDefaults.ACTIVE_LYRICS_INTENSITY,
    val inactiveLyricsOpacity: Float = AppDefaults.DEFAULT_INACTIVE_LYRICS_OPACITY,
    val lyricsNoLineGrouping: Boolean = AppDefaults.LYRICS_NO_LINE_GROUPING,
    val showLyricsTranslation: Boolean = AppDefaults.SHOW_LYRICS_TRANSLATION,
    val showLyricsRomanization: Boolean = AppDefaults.SHOW_LYRICS_ROMANIZATION,
    val lyricsOwnBackground: Boolean = AppDefaults.LYRICS_OWN_BACKGROUND,
    val enableLyricsGradient: Boolean = AppDefaults.ENABLE_LYRICS_GRADIENT,
    val ambientColorBackground: Boolean = AppDefaults.AMBIENT_COLOR_BACKGROUND,
    val blurredArtworkForLyrics: Boolean = AppDefaults.BLURRED_ARTWORK_FOR_LYRICS,
    val lyricsProvider: String = AppDefaults.DEFAULT_LYRICS_PROVIDER,
    val lyricsProviderOrder: List<String> = AppDefaults.defaultLyricsProviderOrder,
    val lyricsProvidersOff: List<String> = emptyList(),
    val autoLyricsFallback: Boolean = AppDefaults.AUTO_LYRICS_FALLBACK,
    val lyricsOffsetMs: Int = AppDefaults.DEFAULT_LYRICS_OFFSET_MS,
    val lyricsGestureTutorialSeen: Boolean = AppDefaults.LYRICS_GESTURE_TUTORIAL_SEEN,

    // --- Playback, Audio Focus, DSP & Crossmix ---
    val lastQueueSongIds: List<Long> = emptyList(),
    val lastQueueIndex: Int = -1,
    val audioFocus: Boolean = AppDefaults.AUDIO_FOCUS,
    val audioFocusRequestOnPlay: Boolean = AppDefaults.AUDIO_FOCUS_REQUEST_ON_PLAY,
    val audioFocusReleaseOnPause: Boolean = AppDefaults.AUDIO_FOCUS_RELEASE_ON_PAUSE,
    val audioFocusStopOnOtherSession: Boolean = AppDefaults.AUDIO_FOCUS_STOP_ON_OTHER_SESSION,
    val audioFocusRestartOnGain: Boolean = AppDefaults.AUDIO_FOCUS_RESTART_ON_GAIN,
    val resumeAfterCall: Boolean = AppDefaults.RESUME_AFTER_CALL,
    val pauseOnDuck: Boolean = AppDefaults.PAUSE_ON_DUCK,
    val permanentAudioFocusChange: Boolean = AppDefaults.PERMANENT_AUDIO_FOCUS_CHANGE,
    val searchPlaysOnlySong: Boolean = AppDefaults.SEARCH_PLAYS_ONLY_SONG,
    val fadePlayPauseStop: Boolean = AppDefaults.FADE_PLAY_PAUSE_STOP,
    val playPauseStopFadeMs: Int = AppDefaults.PLAY_PAUSE_STOP_FADE_MS,
    val crossfadeEnabled: Boolean = AppDefaults.CROSSFADE_ENABLED,
    val crossmixDurationSeconds: Float = AppDefaults.CROSSMIX_DURATION_SECONDS,
    val crossmixSmartTransitions: Boolean = AppDefaults.CROSSMIX_SMART_TRANSITIONS,
    val crossmixBeatMixing: Boolean = AppDefaults.CROSSMIX_BEAT_MIXING,
    val equalizerGlobalMode: Boolean = AppDefaults.EQUALIZER_GLOBAL_MODE,
    val firstTimeEqualizer: Boolean = AppDefaults.FIRST_TIME_EQUALIZER,
    val globalEqualizerGains: List<Double> = AppDefaults.createDefaultEqualizerGains(),
    val exclusiveHardwareMode: Boolean = AppDefaults.EXCLUSIVE_HARDWARE_MODE,
    val enableAudioCache: Boolean = AppDefaults.ENABLE_AUDIO_CACHE,
    val audioCacheSizeMb: Int = AppDefaults.AUDIO_CACHE_SIZE_MB,
    val audioCacheSecs: Int = AppDefaults.AUDIO_CACHE_SECS,
    val audioBackCacheSizeMb: Int = AppDefaults.AUDIO_BACK_CACHE_SIZE_MB,

    // --- Online, Network & External Sources ---
    val downloadArtwork: Boolean = AppDefaults.DOWNLOAD_ARTWORK,
    val onlineEnabled: Boolean = AppDefaults.ONLINE_ENABLED,
    val onlineDisclaimerAccepted: Boolean = AppDefaults.ONLINE_DISCLAIMER_ACCEPTED,
    val onlineQualityWifi: OnlineQuality = OnlineQuality.High,
    val onlineQualityMobile: OnlineQuality = OnlineQuality.Normal,
    val onlineCachePlayed: Boolean = AppDefaults.ONLINE_CACHE_PLAYED,
    val onlineCachePlayedOnMobile: Boolean = AppDefaults.ONLINE_CACHE_PLAYED_ON_MOBILE,
    val onlinePreload: Boolean = AppDefaults.ONLINE_PRELOAD,
    val onlinePreloadOnMobile: Boolean = AppDefaults.ONLINE_PRELOAD_ON_MOBILE,
    val onlineCacheLimitMb: Int = AppDefaults.ONLINE_CACHE_LIMIT_MB,
    val onlinePreferLocal: Boolean = AppDefaults.ONLINE_PREFER_LOCAL,
    val onlineDownloadDir: String? = null,
    val onlineDownloadQuality: OnlineQuality = OnlineQuality.High,
    val contentRegion: String? = null,
    val contentLanguage: String? = null,
    val useAccount: Boolean = AppDefaults.ONLINE_USE_ACCOUNT,
    val sendHistoryToYouTube: Boolean = AppDefaults.ONLINE_SEND_HISTORY_TO_YOUTUBE,
    val sendDislikesToYouTube: Boolean = AppDefaults.ONLINE_SEND_DISLIKES_TO_YOUTUBE,
    val privateSessionUntilMs: Long? = null,

    val sourceQualityWifi: SourceQuality = SourceQuality.Lossless,
    val sourceQualityMobile: SourceQuality = SourceQuality.High,
    val losslessOnlyOnLosslessOutputs: Boolean = AppDefaults.SOURCE_LOSSLESS_ONLY_ON_LOSSLESS_OUTPUTS,
    val substituteYoutube: Boolean = AppDefaults.SOURCE_SUBSTITUTE_YOUTUBE,
    val sourceDownloadQuality: SourceQuality = SourceQuality.Lossless,
    val sourceCacheLimitMb: Int = AppDefaults.SOURCE_CACHE_LIMIT_MB,
    val upgradeWhilePlaying: Boolean = AppDefaults.SOURCE_UPGRADE_WHILE_PLAYING,

    // --- Library, Folders & Sorting ---
    val libraryFolders: List<String> = emptyList(),
    val excludedFolders: List<String> = emptyList(),
    val safTreeUris: List<String> = emptyList(),
    val includeSystemAndMessagingAudio: Boolean = AppDefaults.INCLUDE_SYSTEM_AND_MESSAGING_AUDIO,
    val songSortStrategy: LibrarySortOption = LibrarySortOption.Title,
    val albumSortOption: AlbumSortOption = AlbumSortOption.NameAsc,
    val artistSortOption: ArtistSortOption = ArtistSortOption.NameAsc,
    val genreSortOption: GenreSortOption = GenreSortOption.NameAsc,
    val collectionSortOption: CollectionSortOption = CollectionSortOption.DefaultOrder,

    // --- Misc, Language, Account & Onboarding ---
    val language: String = AppDefaults.LANGUAGE,
    val userName: String = "",
    val userPhotoPath: String? = null,
    val showHeaderProfilePhoto: Boolean = AppDefaults.SHOW_HEADER_PROFILE_PHOTO,
    val selectedAvatarAsset: String = AppDefaults.SELECTED_AVATAR_ASSET,
    val avatarDynamicColor: Boolean = AppDefaults.AVATAR_DYNAMIC_COLOR,
    val welcomeCompleted: Boolean = false,
    val tasteSetupCompleted: Boolean = false,
    val firstScanCompleted: Boolean = false,
    val homeRedesignV1: Boolean = false,
    val settingsV2: Boolean = false,
    val settingsV3: Boolean = false,
    val showPerformanceOptimizer: Boolean = AppDefaults.SHOW_PERFORMANCE_OPTIMIZER,
    val lyricsProviderWordSyncMigrated: Boolean = false,
    val lyricsOffsetPerSongMigrated: Boolean = false,
    val lyricsOffsetEarlierMigrated: Boolean = false,
    val stackSansDefaultMigrated: Boolean = false,
    val activeLyricsIntensityDefaultMigrated: Boolean = false,
) {
    val artworkVisualizer: Int get() = artworkVisualizerType
    val sortStrategyIndex: Int get() = songSortStrategy.index
    val albumSortOptionIndex: Int get() = albumSortOption.ordinal
    val artistSortOptionIndex: Int get() = artistSortOption.ordinal
    val genreSortOptionIndex: Int get() = genreSortOption.ordinal
    val collectionSortOptionIndex: Int get() = collectionSortOption.ordinal
    val audioCacheSizeMB: Int get() = audioCacheSizeMb
    val audioBackCacheSizeMB: Int get() = audioBackCacheSizeMb
    val onlineCacheLimitMB: Int get() = onlineCacheLimitMb
    val animatedArtworkCacheLimitMB: Int get() = animatedArtworkCacheLimitMb

    val accentVibrancyValue: Float
        get() = if (accentVibrancy.isNaN() || accentVibrancy.isInfinite()) {
            AppDefaults.ACCENT_VIBRANCY_BOOST
        } else {
            accentVibrancy.coerceIn(0f, 1f)
        }
    val playerBackgroundMode: PlayerBackgroundMode
        get() = when {
            cardBlackBackground -> PlayerBackgroundMode.Black
            cardAccentBackground -> PlayerBackgroundMode.Accent
            else -> PlayerBackgroundMode.Blur
        }

    val progressBarStyle: ProgressBarStyle
        get() = ProgressBarStyle(
            wave = !disableSquiggle,
            thickness = progressBarThickness,
            waveHeight = progressWaveHeight,
            waveLength = progressWaveLength,
            waveSpeed = progressWaveSpeed,
            thumbStyle = ProgressThumbStyle.fromIndex(progressThumbStyle),
            thumbWidth = progressThumbWidth,
            thumbHeight = progressThumbHeight,
            thumbGap = progressThumbGap,
            inactiveOpacity = progressInactiveOpacity,
            waveFromStart = progressWaveFromStart,
            freezeWhenPaused = progressFreezeWhenPaused,
            growThumbOnDrag = progressGrowThumbOnDrag,
        ).clamped()

    val qualityBadgeConfig: QualityBadgeConfig
        get() = QualityBadgeConfig.fromIndices(
            look = qualityBadgeLook,
            icon = qualityBadgeIcon,
            colors = qualityBadgeColors,
            separator = qualityBadgeSeparator,
            shape = qualityBadgeShape,
            layout = qualityBadgeLayout,
            fields = qualityBadgeFields,
        )

    val artworkVisualizerConfig: ArtworkVisualizerConfig
        get() = ArtworkVisualizerConfig.fromIndices(
            type = artworkVisualizerType,
            intensity = artworkVisualizerIntensity,
            colorMode = artworkVisualizerColors,
            syncMs = artworkVisualizerSyncMs,
        )

    val isPrivateSessionActive: Boolean
        get() = privateSessionUntilMs != null && System.currentTimeMillis() < privateSessionUntilMs
}

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val settings: Flow<AppSettingsState> = context.settingsDataStore.data.map { prefs ->
        mapPrefsToState(prefs)
    }

    // =========================================================================
    // Existing Setters (100% preserved signatures)
    // =========================================================================
    suspend fun updateDarkTheme(enabled: Boolean) = edit { it[Keys.DARK_THEME] = enabled }

    suspend fun updateDynamicTheming(enabled: Boolean) = edit { prefs ->
        prefs[Keys.DYNAMIC_THEMING] = enabled
        if (!enabled) resetArtAccentIfNeeded(prefs)
    }

    suspend fun updateAccentColor(argb: Int) = edit { it[Keys.ACCENT_COLOR] = argb }

    suspend fun updateFontFamily(family: String) = edit { it[Keys.FONT_FAMILY] = family }

    suspend fun updatePlayerStyle(style: PlayerStyle) = edit { prefs ->
        prefs[Keys.PLAYER_STYLE] = style.id
        if (style == PlayerStyle.Immersive || style == PlayerStyle.Vista) {
            prefs[Keys.IMMERSIVE_BACKGROUND] = (style == PlayerStyle.Immersive)
        }
    }

    suspend fun updateLyricsStyle(style: LyricsStyle) = edit { it[Keys.LYRICS_STYLE] = style.id }

    suspend fun updateShuffle(enabled: Boolean) = edit { it[Keys.SHUFFLE] = enabled }

    suspend fun updateRepeatMode(mode: RepeatMode) = edit { it[Keys.REPEAT_MODE] = mode.value }

    suspend fun updateStopOnTaskRemoved(enabled: Boolean) = edit { it[Keys.STOP_ON_TASK_REMOVED] = enabled }

    suspend fun updateEnableInternet(enabled: Boolean) = edit { it[Keys.ENABLE_INTERNET] = enabled }

    suspend fun updateLastPlayback(songId: Long, positionMs: Long) = edit {
        it[Keys.LAST_SONG_ID] = songId
        it[Keys.LAST_POSITION_MS] = positionMs
    }

    suspend fun updateSongSort(option: SongSortOption, ascending: Boolean) = edit {
        it[Keys.SONG_SORT] = option.ordinal
        it[Keys.SONG_SORT_STRATEGY] = LibrarySortOption.fromSongSortOption(option).index
        it[Keys.SORT_ASC] = ascending
    }

    // =========================================================================
    // Theme, Colors, Blur & Darkness Setters
    // =========================================================================
    suspend fun updateAppBackground(mode: AppBackgroundMode) = edit { prefs ->
        val blur = mode == AppBackgroundMode.Blur
        val wasDynamic = prefs[Keys.DYNAMIC_THEMING] ?: AppDefaults.ENABLE_DYNAMIC_THEMING
        if (wasDynamic && !blur) resetArtAccentIfNeeded(prefs)
        prefs[Keys.DYNAMIC_THEMING] = blur
        prefs[Keys.KEEP_BACKGROUND_GRADIENT] = (mode == AppBackgroundMode.Gradient)
        if (mode == AppBackgroundMode.PureBlack) prefs[Keys.DARK_THEME] = true
        if (mode == AppBackgroundMode.Dark) prefs[Keys.DARK_THEME] = false
    }

    suspend fun updateDynamicAccentColor(enabled: Boolean) = edit { it[Keys.DYNAMIC_ACCENT] = enabled }
    suspend fun updateSaveDynamicColor(enabled: Boolean) = edit { it[Keys.SAVE_DYNAMIC_COLOR] = enabled }
    suspend fun updateAccentVibrancy(value: Float) = edit { it[Keys.ACCENT_VIBRANCY] = value.coerceIn(0f, 1f) }
    suspend fun updateKeepBackgroundGradient(enabled: Boolean) = edit { it[Keys.KEEP_BACKGROUND_GRADIENT] = enabled }

    suspend fun updateAnimateBackgroundGradient(enabled: Boolean) = edit { prefs ->
        prefs[Keys.ANIMATE_BACKGROUND_GRADIENT] = enabled
        if (enabled) prefs[Keys.DYNAMIC_ACCENT] = true
    }

    suspend fun updateAppBlurStyle(style: AppBlurStyle?) = edit { prefs ->
        if (style == null) prefs.remove(Keys.APP_BLUR_STYLE) else prefs[Keys.APP_BLUR_STYLE] = style.id
    }

    suspend fun updatePlayerBlurStyle(style: AppBlurStyle?) = edit { prefs ->
        if (style == null) prefs.remove(Keys.PLAYER_BLUR_STYLE) else prefs[Keys.PLAYER_BLUR_STYLE] = style.id
    }

    suspend fun updateDisableBlur(disabled: Boolean) = edit { it[Keys.DISABLE_BLUR] = disabled }
    suspend fun updateAlwaysBlurSheets(enabled: Boolean) = edit { it[Keys.ALWAYS_BLUR_SHEETS] = enabled }
    suspend fun updateSheetBlurIntensity(value: Float) = edit { it[Keys.SHEET_BLUR_INTENSITY] = value.coerceIn(0f, 32f) }
    suspend fun updatePageHeaderBlur(enabled: Boolean) = edit { it[Keys.PAGE_HEADER_BLUR] = enabled }
    suspend fun updateHeaderBlurIntensity(value: Float) = edit { it[Keys.HEADER_BLUR_INTENSITY] = value.coerceIn(0f, 40f) }
    suspend fun updateStatusBarBlur(enabled: Boolean) = edit { it[Keys.STATUS_BAR_BLUR] = enabled }
    suspend fun updateStatusBarBlurIntensity(value: Float) = edit { it[Keys.STATUS_BAR_BLUR_INTENSITY] = value.coerceIn(0f, 20f) }
    suspend fun updateHomeDarkness(value: Float) = edit { it[Keys.HOME_DARKNESS] = value.coerceIn(0f, 1f) }
    suspend fun updateSongsDarkness(value: Float) = edit { it[Keys.SONGS_DARKNESS] = value.coerceIn(0f, 1f) }
    suspend fun updateLibraryDarkness(value: Float) = edit { it[Keys.LIBRARY_DARKNESS] = value.coerceIn(0f, 1f) }
    suspend fun updateMusicDarkness(value: Float) = edit { it[Keys.MUSIC_DARKNESS] = value.coerceIn(0f, 1f) }
    suspend fun updateLyricsDarkness(value: Float) = edit { it[Keys.LYRICS_DARKNESS] = value.coerceIn(0f, 1f) }
    suspend fun updatePlayerBlurIntensity(value: Float) = edit { it[Keys.PLAYER_BLUR_INTENSITY] = value.coerceIn(0f, 40f) }
    suspend fun updateLyricsBlurIntensity(value: Float) = edit { it[Keys.LYRICS_BLUR_INTENSITY] = value.coerceIn(0f, 40f) }
    suspend fun updateCustomBackgroundImagePath(path: String?) = edit { prefs ->
        if (path == null) prefs.remove(Keys.CUSTOM_BG_IMAGE_PATH) else prefs[Keys.CUSTOM_BG_IMAGE_PATH] = path
    }
    suspend fun updateBgBrightness(value: Float) = edit { it[Keys.BG_BRIGHTNESS] = value.coerceIn(0f, 1f) }
    suspend fun updateBgOpacity(value: Float) = edit { it[Keys.BG_OPACITY] = value.coerceIn(0f, 1f) }

    // =========================================================================
    // Music Bar & Navbar Setters
    // =========================================================================
    suspend fun updateMusicBarStyle(style: MusicBarStyle) = edit { prefs ->
        prefs[Keys.MUSIC_BAR_STYLE] = style.id
        prefs[Keys.PILL_MUSIC_BAR] = (style != MusicBarStyle.Bare)
    }

    suspend fun updateBlurMusicBar(enabled: Boolean) = edit { prefs ->
        prefs[Keys.BLUR_MUSIC_BAR] = enabled
        if (!enabled) prefs[Keys.FROSTED_MUSIC_BAR] = false
    }

    suspend fun updateMusicBarBlurIntensity(value: Float) = edit { it[Keys.MUSIC_BAR_BLUR_INTENSITY] = value.coerceIn(0f, 32f) }
    suspend fun updateFrostedMusicBar(enabled: Boolean) = edit { it[Keys.FROSTED_MUSIC_BAR] = enabled }
    suspend fun updatePillMusicBar(enabled: Boolean) = edit { it[Keys.PILL_MUSIC_BAR] = enabled }

    suspend fun updateNavbarStyle(style: NavbarStyle) = edit { prefs ->
        prefs[Keys.NAVBAR_STYLE] = style.id
        prefs[Keys.CLASSIC_NAVBAR] = (style == NavbarStyle.Classic)
    }

    suspend fun updateBlurNavbar(enabled: Boolean) = edit { it[Keys.BLUR_NAVBAR] = enabled }
    suspend fun updateNavbarBlurIntensity(value: Float) = edit { it[Keys.NAVBAR_BLUR_INTENSITY] = value.coerceIn(0f, 32f) }
    suspend fun updateClassicNavbar(enabled: Boolean) = edit { it[Keys.CLASSIC_NAVBAR] = enabled }

    // =========================================================================
    // Display, Home Rows & Fonts Setters
    // =========================================================================
    suspend fun updateForceHighRefreshRate(enabled: Boolean) = edit { it[Keys.FORCE_HIGH_REFRESH_RATE] = enabled }
    suspend fun updateArtistGroupByAlbum(enabled: Boolean) = edit { it[Keys.ARTIST_GROUP_BY_ALBUM] = enabled }
    suspend fun updateShowAlbumNextToArtist(enabled: Boolean) = edit { it[Keys.SHOW_ALBUM_ARTIST] = enabled }
    suspend fun updateShowAlbumInQuickPicks(enabled: Boolean) = edit { it[Keys.SHOW_ALBUM_IN_QUICK_PICKS] = enabled }
    suspend fun updateShowCachedSongs(enabled: Boolean) = edit { it[Keys.SHOW_CACHED_SONGS] = enabled }
    suspend fun updateShowHomeArtists(enabled: Boolean) = edit { it[Keys.SHOW_HOME_ARTISTS] = enabled }
    suspend fun updateShowHomeAlbums(enabled: Boolean) = edit { it[Keys.SHOW_HOME_ALBUMS] = enabled }
    suspend fun updateShowHomeGenres(enabled: Boolean) = edit { it[Keys.SHOW_HOME_GENRES] = enabled }
    suspend fun updateShowHomeRecent(enabled: Boolean) = edit { it[Keys.SHOW_HOME_RECENT] = enabled }
    suspend fun updateShowHomePlaylists(enabled: Boolean) = edit { it[Keys.SHOW_HOME_PLAYLISTS] = enabled }
    suspend fun updateHomeSectionOrder(order: List<String>) = edit { it[Keys.HOME_SECTION_ORDER] = json.encodeToString(order) }

    suspend fun updateLibraryPins(pins: List<String>) = edit { it[Keys.LIBRARY_PINS] = json.encodeToString(pins) }
    suspend fun toggleLibraryPin(key: String) = edit { prefs ->
        val current = decodeStringList(prefs[Keys.LIBRARY_PINS], emptyList()).toMutableList()
        if (!current.remove(key)) current.add(key)
        prefs[Keys.LIBRARY_PINS] = json.encodeToString(current)
    }

    suspend fun updateUiScale(value: Float) = edit { it[Keys.UI_SCALE] = value.coerceIn(0.8f, 1.3f) }
    suspend fun updateLetterSpacingPercent(value: Float) = edit { it[Keys.LETTER_SPACING_PERCENT] = value.coerceIn(-10f, 10f) }
    suspend fun updateUseNewFont(enabled: Boolean) = edit { it[Keys.USE_NEW_FONT] = enabled }
    suspend fun updateCustomFontWeightDelta(delta: Int) = edit { it[Keys.CUSTOM_FONT_WEIGHT_DELTA] = delta.coerceIn(-3, 5) }

    // =========================================================================
    // Now Playing, Progress Bar, Quality Badge, Visualizer & Animated Artwork
    // =========================================================================
    suspend fun updatePlayerBackgroundMode(mode: PlayerBackgroundMode) = edit { prefs ->
        when (mode) {
            PlayerBackgroundMode.Black -> {
                prefs[Keys.CARD_BLACK_BACKGROUND] = true
                prefs[Keys.CARD_ACCENT_BACKGROUND] = false
                prefs[Keys.PLAYER_STYLE_BLUR] = false
            }
            PlayerBackgroundMode.Accent -> {
                prefs[Keys.CARD_BLACK_BACKGROUND] = false
                prefs[Keys.CARD_ACCENT_BACKGROUND] = true
                prefs[Keys.PLAYER_STYLE_BLUR] = false
            }
            PlayerBackgroundMode.Blur -> {
                prefs[Keys.CARD_BLACK_BACKGROUND] = false
                prefs[Keys.CARD_ACCENT_BACKGROUND] = false
                prefs[Keys.PLAYER_STYLE_BLUR] = true
            }
        }
    }

    suspend fun updateImmersiveBackground(enabled: Boolean) = edit { prefs ->
        prefs[Keys.IMMERSIVE_BACKGROUND] = enabled
        val currentStyle = PlayerStyle.fromId(prefs[Keys.PLAYER_STYLE] ?: AppDefaults.PLAYER_STYLE)
        if (currentStyle == PlayerStyle.Vista && enabled) {
            prefs[Keys.PLAYER_STYLE] = PlayerStyle.Immersive.id
        } else if (currentStyle == PlayerStyle.Immersive && !enabled) {
            prefs[Keys.PLAYER_STYLE] = PlayerStyle.Vista.id
        }
    }

    suspend fun updatePlayerDynamicBackground(enabled: Boolean) = edit { it[Keys.PLAYER_DYNAMIC_BACKGROUND] = enabled }

    suspend fun updateEnablePlayerGradient(enabled: Boolean) = edit { prefs ->
        prefs[Keys.PLAYER_GRADIENT] = enabled
        if (!enabled) prefs[Keys.KEEP_BACKGROUND_GRADIENT] = false
    }

    suspend fun updateAnimatePlayerGradient(enabled: Boolean) = edit { prefs ->
        prefs[Keys.ANIMATE_PLAYER_GRADIENT] = enabled
        if (enabled) prefs[Keys.DYNAMIC_ACCENT] = true
    }

    suspend fun updatePlayerStyleBlur(enabled: Boolean) = edit { prefs ->
        prefs[Keys.PLAYER_STYLE_BLUR] = enabled
        if (enabled) {
            prefs[Keys.CARD_BLACK_BACKGROUND] = false
            prefs[Keys.CARD_ACCENT_BACKGROUND] = false
        }
    }

    suspend fun updateCardBlackBackground(enabled: Boolean) = edit { it[Keys.CARD_BLACK_BACKGROUND] = enabled }
    suspend fun updateCardAccentBackground(enabled: Boolean) = edit { it[Keys.CARD_ACCENT_BACKGROUND] = enabled }

    suspend fun updateCardAccentColors(enabled: Boolean) = edit { prefs ->
        prefs[Keys.CARD_ACCENT_COLORS] = enabled
        prefs[Keys.PLAYER_STYLE_ACCENT] = enabled
    }

    suspend fun updateFullAccentColors(enabled: Boolean) = edit { it[Keys.FULL_ACCENT_COLORS] = enabled }
    suspend fun updateM3StyledIcons(enabled: Boolean) = edit { it[Keys.M3_STYLED_ICONS] = enabled }
    suspend fun updateEnableSlideGesture(enabled: Boolean) = edit { it[Keys.ENABLE_SLIDE_GESTURE] = enabled }
    suspend fun updatePlayerLyricLine(enabled: Boolean) = edit { it[Keys.PLAYER_LYRIC_LINE] = enabled }
    suspend fun updatePlayerLyricLineTransition(transition: LyricLineTransition) = edit {
        it[Keys.PLAYER_LYRIC_LINE_TRANSITION] = transition.id
    }
    suspend fun updatePlayerArtScale(scale: Float) = edit { it[Keys.PLAYER_ART_SCALE] = scale.coerceIn(0.70f, 1.15f) }
    suspend fun updateLikeCelebrationAnimation(enabled: Boolean) = edit { it[Keys.LIKE_CELEBRATION_ANIMATION] = enabled }
    suspend fun updateShowRemainingTime(enabled: Boolean) = edit { it[Keys.SHOW_REMAINING_TIME] = enabled }
    suspend fun updateKeepScreenAwake(enabled: Boolean) = edit { it[Keys.KEEP_SCREEN_AWAKE] = enabled }
    suspend fun updateSegmentedUtilityButtons(enabled: Boolean) = edit { it[Keys.SEGMENTED_UTILITY_BUTTONS] = enabled }
    suspend fun updateDisableAnimatedDuration(disabled: Boolean) = edit { it[Keys.DISABLE_ANIMATED_DURATION] = disabled }
    suspend fun updateShowQualityBadge(enabled: Boolean) = edit { it[Keys.SHOW_QUALITY_BADGE] = enabled }

    suspend fun updateQualityBadgeConfig(config: QualityBadgeConfig) = edit { prefs ->
        prefs[Keys.QUALITY_BADGE_LOOK] = config.look.ordinal
        prefs[Keys.QUALITY_BADGE_ICON] = config.icon.ordinal
        prefs[Keys.QUALITY_BADGE_COLORS] = config.colors.ordinal
        prefs[Keys.QUALITY_BADGE_SEPARATOR] = config.separator.ordinal
        prefs[Keys.QUALITY_BADGE_SHAPE] = config.shape.ordinal
        prefs[Keys.QUALITY_BADGE_LAYOUT] = config.layout.ordinal
        prefs[Keys.QUALITY_BADGE_FIELDS] = config.fields
    }

    suspend fun updateQualityBadgeField(field: QualityBadgeField, enabled: Boolean) = edit { prefs ->
        val currentFields = prefs[Keys.QUALITY_BADGE_FIELDS] ?: AppDefaults.QUALITY_BADGE_FIELDS
        val next = if (enabled) {
            currentFields or field.bitMask
        } else {
            currentFields and field.bitMask.inv()
        }
        if ((next and QualityBadgeConfig.ALL_FIELDS) != 0) {
            prefs[Keys.QUALITY_BADGE_FIELDS] = next and QualityBadgeConfig.ALL_FIELDS
        }
    }

    suspend fun updateProgressBarStyle(style: ProgressBarStyle) = edit { prefs ->
        val c = style.clamped()
        prefs[Keys.DISABLE_SQUIGGLE] = !c.wave
        prefs[Keys.PROGRESS_BAR_THICKNESS] = c.thickness
        prefs[Keys.PROGRESS_WAVE_HEIGHT] = c.waveHeight
        prefs[Keys.PROGRESS_WAVE_LENGTH] = c.waveLength
        prefs[Keys.PROGRESS_WAVE_SPEED] = c.waveSpeed
        prefs[Keys.PROGRESS_THUMB_STYLE] = c.thumbStyle.ordinal
        prefs[Keys.PROGRESS_THUMB_WIDTH] = c.thumbWidth
        prefs[Keys.PROGRESS_THUMB_HEIGHT] = c.thumbHeight
        prefs[Keys.PROGRESS_THUMB_GAP] = c.thumbGap
        prefs[Keys.PROGRESS_INACTIVE_OPACITY] = c.inactiveOpacity
        prefs[Keys.PROGRESS_WAVE_FROM_START] = c.waveFromStart
        prefs[Keys.PROGRESS_FREEZE_WHEN_PAUSED] = c.freezeWhenPaused
        prefs[Keys.PROGRESS_GROW_THUMB_ON_DRAG] = c.growThumbOnDrag
    }

    suspend fun resetProgressBarStyle() = updateProgressBarStyle(ProgressBarStyle.DEFAULT)
    suspend fun updateDisableSquiggle(disabled: Boolean) = edit { it[Keys.DISABLE_SQUIGGLE] = disabled }

    suspend fun updateArtworkVisualizerConfig(config: ArtworkVisualizerConfig) = edit { prefs ->
        prefs[Keys.ARTWORK_VISUALIZER_TYPE] = config.type.ordinal
        prefs[Keys.ARTWORK_VISUALIZER_INTENSITY] = config.intensity.ordinal
        prefs[Keys.ARTWORK_VISUALIZER_COLORS] = config.colorMode.ordinal
        prefs[Keys.ARTWORK_VISUALIZER_SYNC_MS] = config.syncMs.coerceIn(
            ArtworkVisualizerConfig.MIN_SYNC_MS,
            ArtworkVisualizerConfig.MAX_SYNC_MS,
        )
    }

    suspend fun updateAnimatedArtworkMode(mode: AnimatedArtworkMode) = edit { it[Keys.ANIMATED_ARTWORK_MODE] = mode.id }
    suspend fun updateAnimatedArtworkSource(source: AnimatedArtworkSource) = edit { it[Keys.ANIMATED_ARTWORK_SOURCE] = source.id }
    suspend fun updateAnimateAlbumCover(enabled: Boolean) = edit { it[Keys.ANIMATE_ALBUM_COVER] = enabled }
    suspend fun updateAnimateAlbumCoverByStyleJson(jsonMap: String) = edit { it[Keys.ANIMATE_ALBUM_COVER_BY_STYLE] = jsonMap }
    suspend fun updateAmbientGlow(enabled: Boolean) = edit { it[Keys.AMBIENT_GLOW] = enabled }
    suspend fun updateAnimatedArtworkCacheLimitMb(limitMb: Int) = edit {
        it[Keys.ANIMATED_ARTWORK_CACHE_LIMIT_MB] = limitMb.coerceAtLeast(50)
    }

    // =========================================================================
    // Lyrics Setters
    // =========================================================================
    suspend fun updateLyricsSyncStyle(style: LyricsSyncStyle) = edit { it[Keys.LYRICS_SYNC_STYLE] = style.id }
    suspend fun updateDynamicLyrics(enabled: Boolean) = edit { it[Keys.DYNAMIC_LYRICS] = enabled }
    suspend fun updateDynamicColorActiveLyrics(enabled: Boolean) = edit { it[Keys.DYNAMIC_COLOR_ACTIVE_LYRICS] = enabled }
    suspend fun updateActiveLyricsIntensity(value: Float) = edit { it[Keys.ACTIVE_LYRICS_INTENSITY] = value.coerceIn(0f, 1f) }
    suspend fun updateInactiveLyricsOpacity(value: Float) = edit { it[Keys.INACTIVE_LYRICS_OPACITY] = value.coerceIn(0.05f, 0.9f) }
    suspend fun updateLyricsLineGrouping(enabled: Boolean) = edit { it[Keys.LYRICS_NO_LINE_GROUPING] = !enabled }
    suspend fun updateShowLyricsTranslation(enabled: Boolean) = edit { it[Keys.SHOW_LYRICS_TRANSLATION] = enabled }
    suspend fun updateShowLyricsRomanization(enabled: Boolean) = edit { it[Keys.SHOW_LYRICS_ROMANIZATION] = enabled }
    suspend fun updateLyricsFollowPlayerBackground(followPlayer: Boolean) = edit { it[Keys.LYRICS_OWN_BACKGROUND] = !followPlayer }

    suspend fun updateLyricsBackground(kind: LyricsBgKind) = edit { prefs ->
        prefs[Keys.ENABLE_LYRICS_GRADIENT] = (kind == LyricsBgKind.AccentGradient || kind == LyricsBgKind.ArtworkColors)
        prefs[Keys.AMBIENT_COLOR_BACKGROUND] = (kind == LyricsBgKind.ArtworkColors)
        prefs[Keys.BLURRED_ARTWORK_FOR_LYRICS] = (kind == LyricsBgKind.BlurredArtwork)
    }

    suspend fun updateUseNewFontLyrics(enabled: Boolean) = edit { it[Keys.USE_NEW_FONT_LYRICS] = enabled }
    suspend fun updateCustomFontFamilyLyrics(family: String?) = edit { prefs ->
        if (family.isNullOrBlank()) prefs.remove(Keys.CUSTOM_FONT_FAMILY_LYRICS) else prefs[Keys.CUSTOM_FONT_FAMILY_LYRICS] = family
    }
    suspend fun updateLyricsFontScale(scale: Float) = edit { it[Keys.LYRICS_FONT_SCALE] = scale.coerceIn(0.8f, 1.3f) }
    suspend fun updateLyricsWeightOverride(weight: Int) = edit { it[Keys.LYRICS_WEIGHT_OVERRIDE] = weight }
    suspend fun updateLyricsItalic(italic: Boolean) = edit { it[Keys.LYRICS_ITALIC] = italic }
    suspend fun updateLyricsLineSpacing(spacing: Float) = edit { it[Keys.LYRICS_LINE_SPACING] = spacing.coerceIn(0.9f, 1.5f) }
    suspend fun updateLyricsTextCase(textCase: LyricsTextCase) = edit { it[Keys.LYRICS_TEXT_CASE] = textCase.id }
    suspend fun updateLyricsAlignment(alignment: LyricsAlignment) = edit { it[Keys.LYRICS_ALIGNMENT] = alignment.id }
    suspend fun updateCustomFontWeightLyricsDelta(delta: Int) = edit { it[Keys.CUSTOM_FONT_WEIGHT_LYRICS_DELTA] = delta }
    suspend fun updateActiveLyricsFontWeightDelta(delta: Int) = edit { it[Keys.ACTIVE_LYRICS_FONT_WEIGHT_DELTA] = delta }

    suspend fun resetLyricsTextToDefaults() = edit { prefs ->
        prefs.remove(Keys.CUSTOM_FONT_FAMILY_LYRICS)
        prefs[Keys.LYRICS_WEIGHT_OVERRIDE] = AppDefaults.LYRICS_WEIGHT_OVERRIDE
        prefs[Keys.LYRICS_ITALIC] = AppDefaults.LYRICS_ITALIC
        prefs[Keys.LYRICS_FONT_SCALE] = AppDefaults.LYRICS_FONT_SCALE
        prefs[Keys.LYRICS_LINE_SPACING] = AppDefaults.LYRICS_LINE_SPACING
        prefs[Keys.LYRICS_ALIGNMENT] = AppDefaults.LYRICS_ALIGNMENT
        prefs[Keys.LYRICS_TEXT_CASE] = AppDefaults.LYRICS_TEXT_CASE
    }

    suspend fun updateLyricsProvider(provider: String) = edit { it[Keys.LYRICS_PROVIDER] = provider }
    suspend fun updateLyricsProviderOrder(order: List<String>) = edit { it[Keys.LYRICS_PROVIDER_ORDER] = json.encodeToString(order) }
    suspend fun setLyricsProviderEnabled(id: String, enabled: Boolean) = edit { prefs ->
        val off = decodeStringList(prefs[Keys.LYRICS_PROVIDERS_OFF], emptyList())
            .filterNot { it.equals(id, ignoreCase = true) }
            .toMutableList()
        if (!enabled) off.add(id)
        prefs[Keys.LYRICS_PROVIDERS_OFF] = json.encodeToString(off)
    }
    suspend fun updateAutoLyricsFallback(enabled: Boolean) = edit { it[Keys.AUTO_LYRICS_FALLBACK] = enabled }
    suspend fun updateLyricsOffsetMs(offsetMs: Int) = edit { it[Keys.LYRICS_OFFSET_MS] = offsetMs.coerceIn(-5000, 5000) }
    suspend fun updateLyricsGestureTutorialSeen(seen: Boolean) = edit { it[Keys.LYRICS_GESTURE_TUTORIAL_SEEN] = seen }

    // =========================================================================
    // Playback, Audio Focus, EQ & Crossmix Setters
    // =========================================================================
    suspend fun updateVolume(volume: Float) = edit { it[Keys.VOLUME] = volume.coerceIn(0f, 1f) }
    suspend fun updatePersistQueue(enabled: Boolean) = edit { prefs ->
        prefs[Keys.PERSIST_QUEUE] = enabled
        if (!enabled) {
            prefs.remove(Keys.LAST_QUEUE_SONG_IDS)
            prefs[Keys.LAST_QUEUE_INDEX] = -1
            prefs.remove(Keys.LAST_SONG_ID)
            prefs[Keys.LAST_POSITION_MS] = 0L
        }
    }
    suspend fun updateLastQueueState(songIds: List<Long>, index: Int, lastSongId: Long?, positionMs: Long = 0L) = edit { prefs ->
        prefs[Keys.LAST_QUEUE_SONG_IDS] = json.encodeToString(songIds)
        prefs[Keys.LAST_QUEUE_INDEX] = index
        if (lastSongId != null) prefs[Keys.LAST_SONG_ID] = lastSongId else prefs.remove(Keys.LAST_SONG_ID)
        prefs[Keys.LAST_POSITION_MS] = positionMs
    }
    suspend fun updateKeepSongProgress(enabled: Boolean) = edit { it[Keys.KEEP_SONG_PROGRESS] = enabled }
    suspend fun updateAudioFocus(enabled: Boolean) = edit { it[Keys.AUDIO_FOCUS] = enabled }
    suspend fun updateResumeAfterCall(enabled: Boolean) = edit { it[Keys.RESUME_AFTER_CALL] = enabled }
    suspend fun updatePauseOnDuck(enabled: Boolean) = edit { it[Keys.PAUSE_ON_DUCK] = enabled }
    suspend fun updateResumeOnBluetoothConnect(enabled: Boolean) = edit { it[Keys.RESUME_BT] = enabled }
    suspend fun updateResumeOnStart(enabled: Boolean) = edit { it[Keys.RESUME_ON_START] = enabled }
    suspend fun updateSearchPlaysOnlySong(enabled: Boolean) = edit { it[Keys.SEARCH_PLAYS_ONLY_SONG] = enabled }
    suspend fun updateFadePlayPauseStop(enabled: Boolean) = edit { it[Keys.FADE_PLAY_PAUSE_STOP] = enabled }
    suspend fun updatePlayPauseStopFadeMs(ms: Int) = edit { it[Keys.PLAY_PAUSE_STOP_FADE_MS] = ms.coerceIn(10, 1000) }
    suspend fun updateCrossfadeEnabled(enabled: Boolean) = edit { it[Keys.CROSSFADE_ENABLED] = enabled }
    suspend fun updateCrossmixDurationSeconds(seconds: Float) = edit {
        it[Keys.CROSSMIX_DURATION_SECONDS] = seconds.coerceIn(
            AppDefaults.CROSSMIX_MIN_DURATION_SECONDS,
            AppDefaults.CROSSMIX_MAX_DURATION_SECONDS,
        )
    }
    suspend fun updateCrossmixSmartTransitions(enabled: Boolean) = edit { it[Keys.CROSSMIX_SMART_TRANSITIONS] = enabled }
    suspend fun updateCrossmixBeatMixing(enabled: Boolean) = edit { it[Keys.CROSSMIX_BEAT_MIXING] = enabled }
    suspend fun updateEqualizerEnabled(enabled: Boolean) = edit { it[Keys.EQUALIZER_ENABLED] = enabled }
    suspend fun updateEqualizerGlobalMode(enabled: Boolean) = edit { it[Keys.EQUALIZER_GLOBAL_MODE] = enabled }
    suspend fun updateFirstTimeEqualizer(firstTime: Boolean) = edit { it[Keys.FIRST_TIME_EQUALIZER] = firstTime }
    suspend fun updateGlobalEqualizerGains(gains: List<Double>) = edit { it[Keys.GLOBAL_EQUALIZER_GAINS] = json.encodeToString(gains) }
    suspend fun updateExclusiveHardwareMode(enabled: Boolean) = edit { it[Keys.EXCLUSIVE_HARDWARE_MODE] = enabled }
    suspend fun updateEnableAudioCache(enabled: Boolean) = edit { it[Keys.ENABLE_AUDIO_CACHE] = enabled }
    suspend fun updateAudioCacheSizeMb(sizeMb: Int) = edit { it[Keys.AUDIO_CACHE_SIZE_MB] = sizeMb.coerceAtLeast(10) }

    // =========================================================================
    // Online, Network & Sources Setters
    // =========================================================================
    suspend fun updateDownloadArtwork(enabled: Boolean) = edit { it[Keys.DOWNLOAD_ARTWORK] = enabled }
    suspend fun updateOnlineEnabled(enabled: Boolean) = edit { it[Keys.ONLINE_ENABLED] = enabled }
    suspend fun updateOnlineDisclaimerAccepted(accepted: Boolean) = edit { it[Keys.ONLINE_DISCLAIMER_ACCEPTED] = accepted }
    suspend fun updateOnlineQualityWifi(quality: OnlineQuality) = edit { it[Keys.ONLINE_QUALITY_WIFI] = quality.id }
    suspend fun updateOnlineQualityMobile(quality: OnlineQuality) = edit { it[Keys.ONLINE_QUALITY_MOBILE] = quality.id }
    suspend fun updateOnlineCachePlayed(enabled: Boolean) = edit { it[Keys.ONLINE_CACHE_PLAYED] = enabled }
    suspend fun updateOnlineCachePlayedOnMobile(enabled: Boolean) = edit { it[Keys.ONLINE_CACHE_PLAYED_ON_MOBILE] = enabled }
    suspend fun updateOnlinePreload(enabled: Boolean) = edit { it[Keys.ONLINE_PRELOAD] = enabled }
    suspend fun updateOnlinePreloadOnMobile(enabled: Boolean) = edit { it[Keys.ONLINE_PRELOAD_ON_MOBILE] = enabled }
    suspend fun updateOnlineCacheLimitMb(limitMb: Int) = edit { it[Keys.ONLINE_CACHE_LIMIT_MB] = limitMb.coerceAtLeast(100) }
    suspend fun updateOnlinePreferLocal(preferLocal: Boolean) = edit { it[Keys.ONLINE_PREFER_LOCAL] = preferLocal }
    suspend fun updateOnlineDownloadDir(dir: String?) = edit { prefs ->
        if (dir.isNullOrBlank()) prefs.remove(Keys.ONLINE_DOWNLOAD_DIR) else prefs[Keys.ONLINE_DOWNLOAD_DIR] = dir
    }
    suspend fun updateOnlineDownloadQuality(quality: OnlineQuality) = edit { it[Keys.ONLINE_DOWNLOAD_QUALITY] = quality.id }
    suspend fun updateContentRegion(region: String?) = edit { prefs ->
        val clean = region?.trim()?.uppercase()?.takeIf { Regex("^[A-Z]{2}$").matches(it) }
        if (clean == null) prefs.remove(Keys.CONTENT_REGION) else prefs[Keys.CONTENT_REGION] = clean
    }
    suspend fun updateContentLanguage(language: String?) = edit { prefs ->
        if (language.isNullOrBlank()) prefs.remove(Keys.CONTENT_LANGUAGE) else prefs[Keys.CONTENT_LANGUAGE] = language
    }
    suspend fun updateUseAccount(enabled: Boolean) = edit { it[Keys.USE_ACCOUNT] = enabled }
    suspend fun updateSendHistoryToYouTube(enabled: Boolean) = edit { it[Keys.SEND_HISTORY_TO_YOUTUBE] = enabled }
    suspend fun updateSendDislikesToYouTube(enabled: Boolean) = edit { it[Keys.SEND_DISLIKES_TO_YOUTUBE] = enabled }
    suspend fun updatePrivateSession(enabled: Boolean) = edit { prefs ->
        if (enabled) {
            prefs[Keys.PRIVATE_SESSION_UNTIL_MS] = System.currentTimeMillis() + 6L * 60L * 60L * 1000L
        } else {
            prefs.remove(Keys.PRIVATE_SESSION_UNTIL_MS)
        }
    }

    suspend fun updateSourceQualityWifi(quality: SourceQuality) = edit { it[Keys.SOURCE_QUALITY_WIFI] = quality.id }
    suspend fun updateSourceQualityMobile(quality: SourceQuality) = edit { it[Keys.SOURCE_QUALITY_MOBILE] = quality.id }
    suspend fun updateLosslessOnlyOnLosslessOutputs(enabled: Boolean) = edit { it[Keys.SOURCE_LOSSLESS_ONLY_ON_LOSSLESS_OUTPUTS] = enabled }
    suspend fun updateSubstituteYoutube(enabled: Boolean) = edit { it[Keys.SOURCE_SUBSTITUTE_YOUTUBE] = enabled }
    suspend fun updateSourceDownloadQuality(quality: SourceQuality) = edit { it[Keys.SOURCE_DOWNLOAD_QUALITY] = quality.id }
    suspend fun updateSourceCacheLimitMb(limitMb: Int) = edit { it[Keys.SOURCE_CACHE_LIMIT_MB] = limitMb.coerceAtLeast(100) }
    suspend fun updateUpgradeWhilePlaying(enabled: Boolean) = edit { it[Keys.SOURCE_UPGRADE_WHILE_PLAYING] = enabled }

    // =========================================================================
    // Library, Folders & Sorting Setters
    // =========================================================================
    suspend fun updateLibraryFolders(folders: List<String>) = edit { it[Keys.LIBRARY_FOLDERS] = json.encodeToString(folders) }
    suspend fun updateExcludedFolders(folders: List<String>) = edit { it[Keys.EXCLUDED_FOLDERS] = json.encodeToString(folders) }
    suspend fun updateSafTreeUris(uris: List<String>) = edit { it[Keys.SAF_TREE_URIS] = json.encodeToString(uris) }
    suspend fun updateIncludeSystemAndMessagingAudio(enabled: Boolean) = edit { it[Keys.INCLUDE_SYSTEM_AND_MESSAGING_AUDIO] = enabled }

    suspend fun updateSongSortStrategy(strategy: LibrarySortOption, ascending: Boolean) = edit { prefs ->
        prefs[Keys.SONG_SORT_STRATEGY] = strategy.index
        prefs[Keys.SONG_SORT] = strategy.toSongSortOption().ordinal
        prefs[Keys.SORT_ASC] = ascending
    }
    suspend fun updateSortAscending(ascending: Boolean) = edit { it[Keys.SORT_ASC] = ascending }
    suspend fun updateAlbumSortOption(option: AlbumSortOption) = edit { it[Keys.ALBUM_SORT_OPTION] = option.ordinal }
    suspend fun updateArtistSortOption(option: ArtistSortOption) = edit { it[Keys.ARTIST_SORT_OPTION] = option.ordinal }
    suspend fun updateGenreSortOption(option: GenreSortOption) = edit { it[Keys.GENRE_SORT_OPTION] = option.ordinal }
    suspend fun updateCollectionSortOption(option: CollectionSortOption) = edit { it[Keys.COLLECTION_SORT_OPTION] = option.ordinal }

    // =========================================================================
    // Misc, Haptics, Language, Account & Onboarding Setters
    // =========================================================================
    suspend fun updateHapticsEnabled(enabled: Boolean) = edit { it[Keys.DISABLE_HAPTICS] = !enabled }
    suspend fun updateDisableHaptics(disabled: Boolean) = edit { it[Keys.DISABLE_HAPTICS] = disabled }
    suspend fun updateHapticStrength(strength: Int) = edit { it[Keys.HAPTIC_STRENGTH] = strength.coerceIn(0, 2) }
    suspend fun updateLanguage(language: String) = edit { it[Keys.LANGUAGE] = language }

    suspend fun updateUserName(name: String) = edit { it[Keys.USER_NAME] = name.trim() }
    suspend fun updateUserPhotoPath(path: String?) = edit { prefs ->
        if (path.isNullOrBlank()) prefs.remove(Keys.USER_PHOTO_PATH) else prefs[Keys.USER_PHOTO_PATH] = path
    }
    suspend fun updateShowHeaderProfilePhoto(show: Boolean) = edit { it[Keys.SHOW_HEADER_PROFILE_PHOTO] = show }
    suspend fun updateSelectedAvatarAsset(asset: String) = edit { it[Keys.SELECTED_AVATAR_ASSET] = asset }
    suspend fun updateAvatarDynamicColor(enabled: Boolean) = edit { it[Keys.AVATAR_DYNAMIC_COLOR] = enabled }

    suspend fun updateWelcomeCompleted(completed: Boolean) = edit { it[Keys.WELCOME_COMPLETED] = completed }
    suspend fun updateTasteSetupCompleted(completed: Boolean) = edit { it[Keys.TASTE_SETUP_COMPLETED] = completed }
    suspend fun updateFirstScanCompleted(completed: Boolean) = edit { it[Keys.FIRST_SCAN_COMPLETED] = completed }

    // =========================================================================
    // Backup / Restore Serialization Helpers
    // =========================================================================
    suspend fun exportSettingsMap(): Map<String, Any?> {
        val prefs = context.settingsDataStore.data.first()
        val out = linkedMapOf<String, Any?>()
        for ((key, value) in prefs.asMap()) {
            out[key.name] = value
        }
        return out
    }

    suspend fun exportSettingsJson(): String {
        val map = exportSettingsMap()
        val jsonObj = JsonObject(
            map.mapValues { (_, v) ->
                when (v) {
                    null -> JsonNull
                    is Boolean -> JsonPrimitive(v)
                    is Number -> JsonPrimitive(v)
                    is String -> JsonPrimitive(v)
                    is Iterable<*> -> JsonArray(v.map { item -> JsonPrimitive(item?.toString().orEmpty()) })
                    else -> JsonPrimitive(v.toString())
                }
            }
        )
        return json.encodeToString(jsonObj)
    }

    suspend fun importSettingsMap(map: Map<String, Any?>) = edit { prefs ->
        for ((name, rawVal) in map) {
            when (val key = allKeysByName[name]) {
                is Preferences.Key<*> -> applyUntypedKey(prefs, key, rawVal)
                null -> Unit
            }
        }
    }

    suspend fun importSettingsJson(raw: String): Int {
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return 0
        val mapped = linkedMapOf<String, Any?>()
        for ((k, v) in obj) {
            mapped[k] = when (v) {
                is JsonNull -> null
                is JsonPrimitive -> when {
                    v.isString -> v.content
                    v.booleanOrNull != null -> v.booleanOrNull
                    v.intOrNull != null -> v.intOrNull
                    v.longOrNull != null -> v.longOrNull
                    v.doubleOrNull != null -> v.doubleOrNull
                    else -> v.content
                }
                else -> v.toString()
            }
        }
        importSettingsMap(mapped)
        return mapped.size
    }

    @Suppress("UNCHECKED_CAST")
    private fun applyUntypedKey(prefs: MutablePreferences, key: Preferences.Key<*>, rawVal: Any?) {
        if (rawVal == null) {
            prefs.remove(key)
            return
        }
        when (key.name) {
            in booleanKeyNames -> {
                val b = when (rawVal) {
                    is Boolean -> rawVal
                    is String -> rawVal.toBooleanStrictOrNull()
                    else -> null
                } ?: return
                prefs[key as Preferences.Key<Boolean>] = b
            }
            in intKeyNames -> {
                val i = when (rawVal) {
                    is Number -> rawVal.toInt()
                    is String -> rawVal.toIntOrNull()
                    else -> null
                } ?: return
                prefs[key as Preferences.Key<Int>] = i
            }
            in longKeyNames -> {
                val l = when (rawVal) {
                    is Number -> rawVal.toLong()
                    is String -> rawVal.toLongOrNull()
                    else -> null
                } ?: return
                prefs[key as Preferences.Key<Long>] = l
            }
            in floatKeyNames -> {
                val f = when (rawVal) {
                    is Number -> rawVal.toFloat()
                    is String -> rawVal.toFloatOrNull()
                    else -> null
                } ?: return
                prefs[key as Preferences.Key<Float>] = f
            }
            in stringKeyNames -> {
                prefs[key as Preferences.Key<String>] = rawVal.toString()
            }
        }
    }

    private fun resetArtAccentIfNeeded(prefs: MutablePreferences) {
        val current = prefs[Keys.ACCENT_COLOR] ?: AppDefaults.ACCENT_COLOR
        if (current !in AppDefaults.quickAccentSwatches) {
            prefs[Keys.ACCENT_COLOR] = AppDefaults.ACCENT_COLOR
        }
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.settingsDataStore.edit(block)
    }

    internal object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
            val DYNAMIC_THEMING = booleanPreferencesKey("enable_dynamic_theming")
            val DYNAMIC_ACCENT = booleanPreferencesKey("dynamic_accent_color")
            val SAVE_DYNAMIC_COLOR = booleanPreferencesKey("save_dynamic_color")
            val ACCENT_COLOR = intPreferencesKey("accent_color")
            val ACCENT_VIBRANCY = floatPreferencesKey("accent_vibrancy")
            val FONT_FAMILY = stringPreferencesKey("custom_font_family")
            val PLAYER_STYLE = stringPreferencesKey("player_style")
            val LYRICS_STYLE = stringPreferencesKey("lyrics_style")
            val PLAYER_GRADIENT = booleanPreferencesKey("enable_player_gradient")
            val ANIMATE_PLAYER_GRADIENT = booleanPreferencesKey("animate_player_gradient")
            val PLAYER_LYRIC_LINE = booleanPreferencesKey("player_lyric_line")
            val SHOW_QUALITY_BADGE = booleanPreferencesKey("show_quality_badge")
            val SHOW_ALBUM_ARTIST = booleanPreferencesKey("show_album_next_to_artist")
            val SHUFFLE = booleanPreferencesKey("shuffle")
            val REPEAT_MODE = intPreferencesKey("repeat_mode")
            val VOLUME = floatPreferencesKey("volume")
            val LAST_SONG_ID = longPreferencesKey("last_played_song_id")
            val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
            val STOP_ON_TASK_REMOVED = booleanPreferencesKey("stop_on_task_removed")
            val PERSIST_QUEUE = booleanPreferencesKey("persist_queue")
            val KEEP_SONG_PROGRESS = booleanPreferencesKey("keep_song_progress")
            val RESUME_BT = booleanPreferencesKey("resume_on_bt_connect")
            val RESUME_ON_START = booleanPreferencesKey("resume_on_start")
            val DISABLE_HAPTICS = booleanPreferencesKey("disable_haptics")
            val HAPTIC_STRENGTH = intPreferencesKey("haptic_strength")
            val EQUALIZER_ENABLED = booleanPreferencesKey("equalizer_enabled")
            val ENABLE_INTERNET = booleanPreferencesKey("enable_internet")
            val SONG_SORT = intPreferencesKey("song_sort_option")
            val SORT_ASC = booleanPreferencesKey("sort_ascending")
            val KEEP_SCREEN_AWAKE = booleanPreferencesKey("keep_screen_awake")

            // Appearance / Blur / Darkness
            val KEEP_BACKGROUND_GRADIENT = booleanPreferencesKey("keep_background_gradient")
            val ANIMATE_BACKGROUND_GRADIENT = booleanPreferencesKey("animate_background_gradient")
            val APP_BLUR_STYLE = stringPreferencesKey("app_blur_style")
            val PLAYER_BLUR_STYLE = stringPreferencesKey("player_blur_style")
            val DISABLE_BLUR = booleanPreferencesKey("disable_blur")
            val ALWAYS_BLUR_SHEETS = booleanPreferencesKey("always_blur_sheets")
            val SHEET_BLUR_INTENSITY = floatPreferencesKey("sheet_blur_intensity")
            val PAGE_HEADER_BLUR = booleanPreferencesKey("page_header_blur")
            val PAGE_HEADER_BLUR_PREF = booleanPreferencesKey("page_header_blur_pref")
            val HEADER_BLUR_INTENSITY = floatPreferencesKey("header_blur_intensity")
            val STATUS_BAR_BLUR = booleanPreferencesKey("status_bar_blur")
            val STATUS_BAR_BLUR_INTENSITY = floatPreferencesKey("status_bar_blur_intensity")
            val HOME_DARKNESS = floatPreferencesKey("home_darkness")
            val SONGS_DARKNESS = floatPreferencesKey("songs_darkness")
            val LIBRARY_DARKNESS = floatPreferencesKey("library_darkness")
            val MUSIC_DARKNESS = floatPreferencesKey("music_darkness")
            val LYRICS_DARKNESS = floatPreferencesKey("lyrics_darkness")
            val DESKTOP_BACKGROUND_DARKNESS = floatPreferencesKey("desktop_background_darkness")
            val PLAYER_BLUR_INTENSITY = floatPreferencesKey("player_blur_intensity")
            val LYRICS_BLUR_INTENSITY = floatPreferencesKey("lyrics_blur_intensity")
            val CUSTOM_BG_IMAGE_PATH = stringPreferencesKey("custom_bg_image_path")
            val BG_BRIGHTNESS = floatPreferencesKey("bg_brightness")
            val BG_OPACITY = floatPreferencesKey("bg_opacity")

            // Music Bar & Navbar
            val MUSIC_BAR_STYLE = stringPreferencesKey("music_bar_style")
            val MUSIC_BAR_STYLE_PREF = stringPreferencesKey("music_bar_style_pref")
            val BLUR_MUSIC_BAR = booleanPreferencesKey("blur_music_bar")
            val MUSIC_BAR_BLUR_INTENSITY = floatPreferencesKey("music_bar_blur_intensity")
            val FROSTED_MUSIC_BAR = booleanPreferencesKey("frosted_music_bar")
            val FROSTED_MUSIC_BAR_PREF = booleanPreferencesKey("frosted_music_bar_pref")
            val PILL_MUSIC_BAR = booleanPreferencesKey("pill_music_bar")
            val PILL_MUSIC_BAR_PREF = booleanPreferencesKey("pill_music_bar_pref")
            val NAVBAR_STYLE = stringPreferencesKey("navbar_style")
            val NAVBAR_STYLE_PREF = stringPreferencesKey("navbar_style_pref")
            val BLUR_NAVBAR = booleanPreferencesKey("blur_navbar")
            val NAVBAR_BLUR_INTENSITY = floatPreferencesKey("navbar_blur_intensity")
            val CLASSIC_NAVBAR = booleanPreferencesKey("classic_navbar")

            // Display & Home Rows
            val FORCE_HIGH_REFRESH_RATE = booleanPreferencesKey("force_high_refresh_rate")
            val ARTIST_GROUP_BY_ALBUM = booleanPreferencesKey("artist_group_by_album")
            val SHOW_ALBUM_IN_QUICK_PICKS = booleanPreferencesKey("show_album_in_quick_picks")
            val SHOW_CACHED_SONGS = booleanPreferencesKey("show_cached_songs")
            val SHOW_HOME_ARTISTS = booleanPreferencesKey("show_home_artists")
            val SHOW_HOME_ALBUMS = booleanPreferencesKey("show_home_albums")
            val SHOW_HOME_GENRES = booleanPreferencesKey("show_home_genres")
            val SHOW_HOME_RECENT = booleanPreferencesKey("show_home_recent")
            val SHOW_HOME_PLAYLISTS = booleanPreferencesKey("show_home_playlists")
            val HOME_SECTION_ORDER = stringPreferencesKey("home_section_order")
            val LIBRARY_PINS = stringPreferencesKey("library_pins")

            // Fonts
            val UI_SCALE = floatPreferencesKey("ui_scale")
            val DESKTOP_UI_SCALE = floatPreferencesKey("desktop_ui_scale")
            val LETTER_SPACING_PERCENT = floatPreferencesKey("letter_spacing_percent")
            val USE_NEW_FONT = booleanPreferencesKey("use_new_font")
            val CUSTOM_FONT_WEIGHT = intPreferencesKey("custom_font_weight")
            val CUSTOM_FONT_WEIGHT_DELTA = intPreferencesKey("custom_font_weight_delta")
            val USE_NEW_FONT_LYRICS = booleanPreferencesKey("use_new_font_lyrics")
            val CUSTOM_FONT_FAMILY_LYRICS = stringPreferencesKey("custom_font_family_lyrics")
            val CUSTOM_FONT_WEIGHT_LYRICS = stringPreferencesKey("custom_font_weight_lyrics")
            val LYRICS_FONT_SCALE = floatPreferencesKey("lyrics_font_scale")
            val LYRICS_WEIGHT_OVERRIDE = intPreferencesKey("lyrics_weight_override")
            val LYRICS_ITALIC = booleanPreferencesKey("lyrics_italic")
            val LYRICS_LINE_SPACING = floatPreferencesKey("lyrics_line_spacing")
            val LYRICS_TEXT_CASE = stringPreferencesKey("lyrics_text_case")
            val LYRICS_ALIGNMENT = stringPreferencesKey("lyrics_alignment")
            val CUSTOM_FONT_WEIGHT_LYRICS_DELTA = intPreferencesKey("custom_font_weight_lyrics_delta")
            val ACTIVE_LYRICS_FONT_WEIGHT_DELTA = intPreferencesKey("active_lyrics_font_weight_delta")

            // Now Playing
            val IMMERSIVE_BACKGROUND = booleanPreferencesKey("immersive_background")
            val PLAYER_DYNAMIC_BACKGROUND = booleanPreferencesKey("player_dynamic_background")
            val PLAYER_STYLE_BLUR = booleanPreferencesKey("player_style_blur")
            val PLAYER_STYLE_ACCENT = booleanPreferencesKey("player_style_accent")
            val CARD_BLACK_BACKGROUND = booleanPreferencesKey("card_black_background")
            val CARD_ACCENT_BACKGROUND = booleanPreferencesKey("card_accent_background")
            val CARD_ACCENT_COLORS = booleanPreferencesKey("card_accent_colors")
            val FULL_ACCENT_COLORS = booleanPreferencesKey("full_accent_colors")
            val M3_STYLED_ICONS = booleanPreferencesKey("m3_styled_icons")
            val ENABLE_SLIDE_GESTURE = booleanPreferencesKey("enable_slide_gesture")
            val PLAYER_LYRIC_LINE_TRANSITION = stringPreferencesKey("player_lyric_line_transition")
            val PLAYER_ART_SCALE = floatPreferencesKey("player_art_scale")
            val LIKE_CELEBRATION_ANIMATION = booleanPreferencesKey("like_celebration_animation")
            val SHOW_REMAINING_TIME = booleanPreferencesKey("show_remaining_time")
            val SEGMENTED_UTILITY_BUTTONS = booleanPreferencesKey("segmented_utility_buttons")
            val DISABLE_ANIMATED_DURATION = booleanPreferencesKey("disable_animated_duration")

            // Quality Badge
            val QUALITY_BADGE_LOOK = intPreferencesKey("quality_badge_look")
            val QUALITY_BADGE_ICON = intPreferencesKey("quality_badge_icon")
            val QUALITY_BADGE_COLORS = intPreferencesKey("quality_badge_colors")
            val QUALITY_BADGE_SEPARATOR = intPreferencesKey("quality_badge_separator")
            val QUALITY_BADGE_SHAPE = intPreferencesKey("quality_badge_shape")
            val QUALITY_BADGE_LAYOUT = intPreferencesKey("quality_badge_layout")
            val QUALITY_BADGE_FIELDS = intPreferencesKey("quality_badge_fields")

            // Progress Bar Style
            val DISABLE_SQUIGGLE = booleanPreferencesKey("disable_squiggle")
            val PROGRESS_BAR_THICKNESS = floatPreferencesKey("progress_bar_thickness")
            val PROGRESS_WAVE_HEIGHT = floatPreferencesKey("progress_wave_height")
            val PROGRESS_WAVE_LENGTH = floatPreferencesKey("progress_wave_length")
            val PROGRESS_WAVE_SPEED = floatPreferencesKey("progress_wave_speed")
            val PROGRESS_THUMB_STYLE = intPreferencesKey("progress_thumb_style")
            val PROGRESS_THUMB_WIDTH = floatPreferencesKey("progress_thumb_width")
            val PROGRESS_THUMB_HEIGHT = floatPreferencesKey("progress_thumb_height")
            val PROGRESS_THUMB_GAP = floatPreferencesKey("progress_thumb_gap")
            val PROGRESS_INACTIVE_OPACITY = floatPreferencesKey("progress_inactive_opacity")
            val PROGRESS_WAVE_FROM_START = booleanPreferencesKey("progress_wave_from_start")
            val PROGRESS_FREEZE_WHEN_PAUSED = booleanPreferencesKey("progress_freeze_when_paused")
            val PROGRESS_GROW_THUMB_ON_DRAG = booleanPreferencesKey("progress_grow_thumb_on_drag")

            // Artwork Visualizer
            val ARTWORK_VISUALIZER_TYPE = intPreferencesKey("artwork_visualizer_type")
            val ARTWORK_VISUALIZER_INTENSITY = intPreferencesKey("artwork_visualizer_intensity")
            val ARTWORK_VISUALIZER_COLORS = intPreferencesKey("artwork_visualizer_colors")
            val ARTWORK_VISUALIZER_SYNC_MS = intPreferencesKey("artwork_visualizer_sync_ms")

            // Animated Artworks
            val ANIMATED_ARTWORK_MODE = stringPreferencesKey("animated_artwork_mode")
            val ANIMATED_ARTWORK_SOURCE = stringPreferencesKey("animated_artwork_source")
            val ANIMATE_ALBUM_COVER = booleanPreferencesKey("animate_album_cover")
            val ANIMATE_ALBUM_COVER_BY_STYLE = stringPreferencesKey("animate_album_cover_by_style")
            val AMBIENT_GLOW = booleanPreferencesKey("ambient_glow")
            val ANIMATED_ARTWORK_CACHE_LIMIT_MB = intPreferencesKey("animated_artwork_cache_limit_mb")

            // Lyrics
            val LYRICS_SYNC_STYLE = stringPreferencesKey("lyrics_sync_style")
            val DYNAMIC_LYRICS = booleanPreferencesKey("dynamic_lyrics")
            val DYNAMIC_COLOR_ACTIVE_LYRICS = booleanPreferencesKey("dynamic_color_active_lyrics")
            val ACTIVE_LYRICS_INTENSITY = floatPreferencesKey("active_lyrics_intensity")
            val INACTIVE_LYRICS_OPACITY = floatPreferencesKey("inactive_lyrics_opacity")
            val LYRICS_NO_LINE_GROUPING = booleanPreferencesKey("lyrics_no_line_grouping")
            val SHOW_LYRICS_TRANSLATION = booleanPreferencesKey("show_lyrics_translation")
            val SHOW_LYRICS_ROMANIZATION = booleanPreferencesKey("show_lyrics_romanization")
            val LYRICS_OWN_BACKGROUND = booleanPreferencesKey("lyrics_own_background")
            val ENABLE_LYRICS_GRADIENT = booleanPreferencesKey("enable_lyrics_gradient")
            val AMBIENT_COLOR_BACKGROUND = booleanPreferencesKey("ambient_color_background")
            val BLURRED_ARTWORK_FOR_LYRICS = booleanPreferencesKey("blurred_artwork_for_lyrics")
            val LYRICS_PROVIDER = stringPreferencesKey("lyrics_provider")
            val LYRICS_PROVIDER_ORDER = stringPreferencesKey("lyrics_provider_order")
            val LYRICS_PROVIDERS_OFF = stringPreferencesKey("lyrics_providers_off")
            val AUTO_LYRICS_FALLBACK = booleanPreferencesKey("auto_lyrics_fallback")
            val LYRICS_OFFSET_MS = intPreferencesKey("lyrics_offset_ms")
            val LYRICS_GESTURE_TUTORIAL_SEEN = booleanPreferencesKey("lyrics_gesture_tutorial_seen")

            // Playback / Audio Focus / Crossmix / EQ
            val LAST_QUEUE_SONG_IDS = stringPreferencesKey("last_queue_song_ids")
            val LAST_QUEUE_INDEX = intPreferencesKey("last_queue_index")
            val AUDIO_FOCUS = booleanPreferencesKey("audio_focus")
            val AUDIO_FOCUS_REQUEST_ON_PLAY = booleanPreferencesKey("audio_focus_request_on_play")
            val AUDIO_FOCUS_RELEASE_ON_PAUSE = booleanPreferencesKey("audio_focus_release_on_pause")
            val AUDIO_FOCUS_STOP_ON_OTHER_SESSION = booleanPreferencesKey("audio_focus_stop_on_other_session")
            val AUDIO_FOCUS_RESTART_ON_GAIN = booleanPreferencesKey("audio_focus_restart_on_gain")
            val RESUME_AFTER_CALL = booleanPreferencesKey("resume_after_call")
            val PAUSE_ON_DUCK = booleanPreferencesKey("pause_on_duck")
            val PERMANENT_AUDIO_FOCUS_CHANGE = booleanPreferencesKey("permanent_audio_focus_change")
            val SEARCH_PLAYS_ONLY_SONG = booleanPreferencesKey("search_plays_only_song")
            val FADE_PLAY_PAUSE_STOP = booleanPreferencesKey("fade_play_pause_stop")
            val PLAY_PAUSE_STOP_FADE_MS = intPreferencesKey("play_pause_stop_fade_ms")
            val CROSSFADE_ENABLED = booleanPreferencesKey("crossfade_enabled")
            val CROSSMIX_DURATION_SECONDS = floatPreferencesKey("crossmix_duration_seconds")
            val CROSSMIX_SMART_TRANSITIONS = booleanPreferencesKey("crossmix_smart_transitions")
            val CROSSMIX_BEAT_MIXING = booleanPreferencesKey("crossmix_beat_mixing")
            val EQUALIZER_GLOBAL_MODE = booleanPreferencesKey("equalizer_global_mode")
            val FIRST_TIME_EQUALIZER = booleanPreferencesKey("first_time_equalizer")
            val GLOBAL_EQUALIZER_GAINS = stringPreferencesKey("global_equalizer_gains")
            val EXCLUSIVE_HARDWARE_MODE = booleanPreferencesKey("exclusive_hardware_mode")
            val ENABLE_AUDIO_CACHE = booleanPreferencesKey("enable_audio_cache")
            val AUDIO_CACHE_SIZE_MB = intPreferencesKey("audio_cache_size_mb")
            val AUDIO_CACHE_SECS = intPreferencesKey("audio_cache_secs")
            val AUDIO_BACK_CACHE_SIZE_MB = intPreferencesKey("audio_back_cache_size_mb")

            // Online & Sources
            val DOWNLOAD_ARTWORK = booleanPreferencesKey("download_artwork")
            val ONLINE_ENABLED = booleanPreferencesKey("online_enabled")
            val ONLINE_DISCLAIMER_ACCEPTED = booleanPreferencesKey("online_disclaimer_accepted")
            val ONLINE_QUALITY_WIFI = stringPreferencesKey("online_quality_wifi")
            val ONLINE_QUALITY_MOBILE = stringPreferencesKey("online_quality_mobile")
            val ONLINE_CACHE_PLAYED = booleanPreferencesKey("online_cache_played")
            val ONLINE_CACHE_PLAYED_ON_MOBILE = booleanPreferencesKey("online_cache_played_on_mobile")
            val ONLINE_PRELOAD = booleanPreferencesKey("online_preload")
            val ONLINE_PRELOAD_ON_MOBILE = booleanPreferencesKey("online_preload_on_mobile")
            val ONLINE_CACHE_LIMIT_MB = intPreferencesKey("online_cache_limit_mb")
            val ONLINE_PREFER_LOCAL = booleanPreferencesKey("online_prefer_local")
            val ONLINE_DOWNLOAD_DIR = stringPreferencesKey("online_download_dir")
            val ONLINE_DOWNLOAD_QUALITY = stringPreferencesKey("online_download_quality")
            val CONTENT_REGION = stringPreferencesKey("content_region")
            val CONTENT_LANGUAGE = stringPreferencesKey("content_language")
            val USE_ACCOUNT = booleanPreferencesKey("use_account")
            val SEND_HISTORY_TO_YOUTUBE = booleanPreferencesKey("send_history_to_youtube")
            val SEND_DISLIKES_TO_YOUTUBE = booleanPreferencesKey("send_dislikes_to_youtube")
            val PRIVATE_SESSION_UNTIL_MS = longPreferencesKey("private_session_until_ms")

            val SOURCE_QUALITY_WIFI = stringPreferencesKey("source_quality_wifi")
            val SOURCE_QUALITY_MOBILE = stringPreferencesKey("source_quality_mobile")
            val SOURCE_LOSSLESS_ONLY_ON_LOSSLESS_OUTPUTS = booleanPreferencesKey("source_lossless_only_on_lossless_outputs")
            val SOURCE_SUBSTITUTE_YOUTUBE = booleanPreferencesKey("source_substitute_youtube")
            val SOURCE_DOWNLOAD_QUALITY = stringPreferencesKey("source_download_quality")
            val SOURCE_CACHE_LIMIT_MB = intPreferencesKey("source_cache_limit_mb")
            val SOURCE_UPGRADE_WHILE_PLAYING = booleanPreferencesKey("source_upgrade_while_playing")

            // Library & Sorting
            val LIBRARY_FOLDERS = stringPreferencesKey("library_folders")
            val EXCLUDED_FOLDERS = stringPreferencesKey("excluded_folders")
            val SAF_TREE_URIS = stringPreferencesKey("saf_tree_uris")
            val INCLUDE_SYSTEM_AND_MESSAGING_AUDIO = booleanPreferencesKey("include_system_and_messaging_audio")
            val SONG_SORT_STRATEGY = intPreferencesKey("song_sort_strategy_index")
            val ALBUM_SORT_OPTION = intPreferencesKey("album_sort_option_index")
            val ARTIST_SORT_OPTION = intPreferencesKey("artist_sort_option_index")
            val GENRE_SORT_OPTION = intPreferencesKey("genre_sort_option_index")
            val COLLECTION_SORT_OPTION = intPreferencesKey("collection_sort_option_index")

            // Misc, Language, Account, Onboarding & Migrations
            val LANGUAGE = stringPreferencesKey("language")
            val USER_NAME = stringPreferencesKey("user_name")
            val USER_PHOTO_PATH = stringPreferencesKey("user_photo_path")
            val SHOW_HEADER_PROFILE_PHOTO = booleanPreferencesKey("show_header_profile_photo")
            val SELECTED_AVATAR_ASSET = stringPreferencesKey("selected_avatar_asset")
            val AVATAR_DYNAMIC_COLOR = booleanPreferencesKey("avatar_dynamic_color")
            val WELCOME_COMPLETED = booleanPreferencesKey("welcome_completed")
            val TASTE_SETUP_COMPLETED = booleanPreferencesKey("taste_setup_completed")
            val FIRST_SCAN_COMPLETED = booleanPreferencesKey("first_scan_completed")
            val HOME_REDESIGN_V1 = booleanPreferencesKey("home_redesign_v1")
            val SETTINGS_V2 = booleanPreferencesKey("settings_v2")
            val SETTINGS_V3 = booleanPreferencesKey("settings_v3")
            val SHOW_PERFORMANCE_OPTIMIZER = booleanPreferencesKey("show_performance_optimizer")
            val LYRICS_PROVIDER_WORD_SYNC_MIGRATED = booleanPreferencesKey("lyrics_provider_word_sync_migrated")
            val LYRICS_OFFSET_PER_SONG_MIGRATED = booleanPreferencesKey("lyrics_offset_per_song_migrated")
            val LYRICS_OFFSET_EARLIER_MIGRATED = booleanPreferencesKey("lyrics_offset_earlier_migrated")
        val STACK_SANS_DEFAULT_MIGRATED = booleanPreferencesKey("stack_sans_default_migrated")
        val ACTIVE_LYRICS_INTENSITY_DEFAULT_MIGRATED = booleanPreferencesKey("active_lyrics_intensity_default_migrated")
    }

    internal companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        private fun Preferences.getFiniteFloat(key: Preferences.Key<Float>, default: Float): Float {
            val v = this[key] ?: return default
            return if (v.isNaN() || v.isInfinite()) default else v
        }

        internal fun mapPrefsToState(prefs: Preferences): AppSettingsState {
            val songSortOption = SongSortOption.entries.getOrElse(prefs[Keys.SONG_SORT] ?: 0) { SongSortOption.TitleAZ }
            val songSortStrategy = prefs[Keys.SONG_SORT_STRATEGY]?.let { LibrarySortOption.fromIndex(it) }
                ?: LibrarySortOption.fromSongSortOption(songSortOption)

            return AppSettingsState(
                darkTheme = prefs[Keys.DARK_THEME] ?: AppDefaults.DARK_THEME,
                enableDynamicTheming = prefs[Keys.DYNAMIC_THEMING] ?: AppDefaults.ENABLE_DYNAMIC_THEMING,
                dynamicAccentColor = prefs[Keys.DYNAMIC_ACCENT] ?: AppDefaults.DYNAMIC_ACCENT_COLOR,
                saveDynamicColor = prefs[Keys.SAVE_DYNAMIC_COLOR] ?: AppDefaults.SAVE_DYNAMIC_COLOR,
                accentColor = prefs[Keys.ACCENT_COLOR] ?: AppDefaults.ACCENT_COLOR,
                accentVibrancy = prefs.getFiniteFloat(Keys.ACCENT_VIBRANCY, AppDefaults.DEFAULT_ACCENT_VIBRANCY),
                customFontFamily = prefs[Keys.FONT_FAMILY] ?: AppDefaults.CUSTOM_FONT_FAMILY,
                playerStyle = PlayerStyle.fromId(prefs[Keys.PLAYER_STYLE] ?: AppDefaults.PLAYER_STYLE),
                lyricsStyle = LyricsStyle.fromId(prefs[Keys.LYRICS_STYLE] ?: AppDefaults.LYRICS_STYLE),
                enablePlayerGradient = prefs[Keys.PLAYER_GRADIENT] ?: AppDefaults.ENABLE_PLAYER_GRADIENT,
                animatePlayerGradient = prefs[Keys.ANIMATE_PLAYER_GRADIENT] ?: AppDefaults.ANIMATE_PLAYER_GRADIENT,
                playerLyricLine = prefs[Keys.PLAYER_LYRIC_LINE] ?: AppDefaults.PLAYER_LYRIC_LINE,
                showQualityBadge = prefs[Keys.SHOW_QUALITY_BADGE] ?: AppDefaults.SHOW_QUALITY_BADGE,
                showAlbumNextToArtist = prefs[Keys.SHOW_ALBUM_ARTIST] ?: AppDefaults.SHOW_ALBUM_NEXT_TO_ARTIST,
                shuffle = prefs[Keys.SHUFFLE] ?: AppDefaults.SHUFFLE,
                repeatMode = RepeatMode.fromInt(prefs[Keys.REPEAT_MODE] ?: AppDefaults.REPEAT_MODE),
                volume = prefs.getFiniteFloat(Keys.VOLUME, AppDefaults.VOLUME),
                lastPlayedSongId = prefs[Keys.LAST_SONG_ID],
                lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
                stopOnTaskRemoved = prefs[Keys.STOP_ON_TASK_REMOVED] ?: AppDefaults.STOP_ON_TASK_REMOVED,
                persistQueue = prefs[Keys.PERSIST_QUEUE] ?: AppDefaults.PERSIST_QUEUE,
                keepSongProgress = prefs[Keys.KEEP_SONG_PROGRESS] ?: AppDefaults.KEEP_SONG_PROGRESS,
                resumeOnBluetoothConnect = prefs[Keys.RESUME_BT] ?: AppDefaults.RESUME_ON_BLUETOOTH_CONNECT,
                resumeOnStart = prefs[Keys.RESUME_ON_START] ?: AppDefaults.RESUME_ON_START,
                disableHaptics = prefs[Keys.DISABLE_HAPTICS] ?: AppDefaults.DISABLE_HAPTICS,
                hapticStrength = (prefs[Keys.HAPTIC_STRENGTH] ?: AppDefaults.HAPTIC_STRENGTH).coerceIn(0, 2),
                equalizerEnabled = prefs[Keys.EQUALIZER_ENABLED] ?: AppDefaults.EQUALIZER_ENABLED,
                enableInternet = prefs[Keys.ENABLE_INTERNET] ?: AppDefaults.ENABLE_INTERNET,
                songSortOption = songSortOption,
                sortAscending = prefs[Keys.SORT_ASC] ?: AppDefaults.DEFAULT_SORT_ASCENDING,
                keepScreenAwake = prefs[Keys.KEEP_SCREEN_AWAKE] ?: AppDefaults.KEEP_SCREEN_AWAKE,

                keepBackgroundGradient = prefs[Keys.KEEP_BACKGROUND_GRADIENT] ?: AppDefaults.KEEP_BACKGROUND_GRADIENT,
                animateBackgroundGradient = prefs[Keys.ANIMATE_BACKGROUND_GRADIENT] ?: AppDefaults.ANIMATE_BACKGROUND_GRADIENT,
                appBlurStylePref = prefs[Keys.APP_BLUR_STYLE],
                playerBlurStylePref = prefs[Keys.PLAYER_BLUR_STYLE],
                disableBlur = prefs[Keys.DISABLE_BLUR] ?: AppDefaults.DISABLE_BLUR,
                alwaysBlurSheets = prefs[Keys.ALWAYS_BLUR_SHEETS] ?: AppDefaults.ALWAYS_BLUR_SHEETS,
                sheetBlurIntensity = prefs.getFiniteFloat(Keys.SHEET_BLUR_INTENSITY, AppDefaults.SHEET_BLUR_INTENSITY),
                pageHeaderBlur = prefs[Keys.PAGE_HEADER_BLUR] ?: AppDefaults.PAGE_HEADER_BLUR,
                pageHeaderBlurPref = prefs[Keys.PAGE_HEADER_BLUR_PREF],
                headerBlurIntensity = prefs.getFiniteFloat(Keys.HEADER_BLUR_INTENSITY, AppDefaults.HEADER_BLUR_INTENSITY),
                statusBarBlur = prefs[Keys.STATUS_BAR_BLUR] ?: AppDefaults.STATUS_BAR_BLUR,
                statusBarBlurIntensity = prefs.getFiniteFloat(Keys.STATUS_BAR_BLUR_INTENSITY, AppDefaults.STATUS_BAR_BLUR_INTENSITY),
                homeDarkness = prefs.getFiniteFloat(Keys.HOME_DARKNESS, AppDefaults.HOME_DARKNESS),
                songsDarkness = prefs.getFiniteFloat(Keys.SONGS_DARKNESS, AppDefaults.SONGS_DARKNESS),
                libraryDarkness = prefs.getFiniteFloat(Keys.LIBRARY_DARKNESS, AppDefaults.LIBRARY_DARKNESS),
                musicDarkness = prefs.getFiniteFloat(Keys.MUSIC_DARKNESS, AppDefaults.MUSIC_DARKNESS),
                lyricsDarkness = prefs.getFiniteFloat(Keys.LYRICS_DARKNESS, AppDefaults.LYRICS_DARKNESS),
                desktopBackgroundDarkness = prefs.getFiniteFloat(Keys.DESKTOP_BACKGROUND_DARKNESS, AppDefaults.DEFAULT_DESKTOP_BACKGROUND_DARKNESS),
                playerBlurIntensity = prefs.getFiniteFloat(Keys.PLAYER_BLUR_INTENSITY, AppDefaults.PLAYER_BLUR_INTENSITY),
                lyricsBlurIntensity = prefs.getFiniteFloat(Keys.LYRICS_BLUR_INTENSITY, AppDefaults.LYRICS_BLUR_INTENSITY),
                customBackgroundImagePath = prefs[Keys.CUSTOM_BG_IMAGE_PATH],
                bgBrightness = prefs.getFiniteFloat(Keys.BG_BRIGHTNESS, AppDefaults.BG_BRIGHTNESS),
                bgOpacity = prefs.getFiniteFloat(Keys.BG_OPACITY, AppDefaults.BG_OPACITY),

                musicBarStyle = MusicBarStyle.fromId(prefs[Keys.MUSIC_BAR_STYLE]),
                musicBarStylePref = prefs[Keys.MUSIC_BAR_STYLE_PREF],
                blurMusicBar = prefs[Keys.BLUR_MUSIC_BAR] ?: AppDefaults.BLUR_MUSIC_BAR,
                musicBarBlurIntensity = prefs.getFiniteFloat(Keys.MUSIC_BAR_BLUR_INTENSITY, AppDefaults.MUSIC_BAR_BLUR_INTENSITY),
                frostedMusicBar = prefs[Keys.FROSTED_MUSIC_BAR] ?: AppDefaults.FROSTED_MUSIC_BAR,
                frostedMusicBarPref = prefs[Keys.FROSTED_MUSIC_BAR_PREF],
                pillMusicBar = prefs[Keys.PILL_MUSIC_BAR] ?: AppDefaults.PILL_MUSIC_BAR,
                pillMusicBarPref = prefs[Keys.PILL_MUSIC_BAR_PREF],
                navbarStyle = NavbarStyle.fromId(prefs[Keys.NAVBAR_STYLE]),
                navbarStylePref = prefs[Keys.NAVBAR_STYLE_PREF],
                blurNavbar = prefs[Keys.BLUR_NAVBAR] ?: AppDefaults.BLUR_NAVBAR,
                navbarBlurIntensity = prefs.getFiniteFloat(Keys.NAVBAR_BLUR_INTENSITY, AppDefaults.NAVBAR_BLUR_INTENSITY),
                classicNavbar = prefs[Keys.CLASSIC_NAVBAR] ?: AppDefaults.CLASSIC_NAVBAR,

                forceHighRefreshRate = prefs[Keys.FORCE_HIGH_REFRESH_RATE] ?: AppDefaults.FORCE_HIGH_REFRESH_RATE,
                artistGroupByAlbum = prefs[Keys.ARTIST_GROUP_BY_ALBUM] ?: AppDefaults.ARTIST_GROUP_BY_ALBUM,
                showAlbumInQuickPicks = prefs[Keys.SHOW_ALBUM_IN_QUICK_PICKS] ?: AppDefaults.SHOW_ALBUM_IN_QUICK_PICKS,
                showCachedSongs = prefs[Keys.SHOW_CACHED_SONGS] ?: AppDefaults.SHOW_CACHED_SONGS,
                showHomeArtists = prefs[Keys.SHOW_HOME_ARTISTS] ?: AppDefaults.SHOW_HOME_ARTISTS,
                showHomeAlbums = prefs[Keys.SHOW_HOME_ALBUMS] ?: AppDefaults.SHOW_HOME_ALBUMS,
                showHomeGenres = prefs[Keys.SHOW_HOME_GENRES] ?: AppDefaults.SHOW_HOME_GENRES,
                showHomeRecent = prefs[Keys.SHOW_HOME_RECENT] ?: AppDefaults.SHOW_HOME_RECENT,
                showHomePlaylists = prefs[Keys.SHOW_HOME_PLAYLISTS] ?: AppDefaults.SHOW_HOME_PLAYLISTS,
                homeSectionOrder = decodeStringList(prefs[Keys.HOME_SECTION_ORDER], AppDefaults.defaultHomeSectionOrder),
                libraryPins = decodeStringList(prefs[Keys.LIBRARY_PINS], emptyList()),

                uiScale = prefs.getFiniteFloat(Keys.UI_SCALE, AppDefaults.UI_SCALE),
                desktopUiScale = prefs.getFiniteFloat(Keys.DESKTOP_UI_SCALE, AppDefaults.DESKTOP_UI_SCALE),
                letterSpacingPercent = prefs.getFiniteFloat(Keys.LETTER_SPACING_PERCENT, AppDefaults.LETTER_SPACING_PERCENT),
                useNewFont = prefs[Keys.USE_NEW_FONT] ?: AppDefaults.USE_NEW_FONT,
                customFontWeight = prefs[Keys.CUSTOM_FONT_WEIGHT] ?: AppDefaults.CUSTOM_FONT_WEIGHT,
                customFontWeightDelta = prefs[Keys.CUSTOM_FONT_WEIGHT_DELTA] ?: AppDefaults.CUSTOM_FONT_WEIGHT_DELTA,
                useNewFontLyrics = prefs[Keys.USE_NEW_FONT_LYRICS] ?: AppDefaults.USE_NEW_FONT_LYRICS,
                customFontFamilyLyrics = prefs[Keys.CUSTOM_FONT_FAMILY_LYRICS],
                customFontWeightLyrics = prefs[Keys.CUSTOM_FONT_WEIGHT_LYRICS] ?: AppDefaults.CUSTOM_FONT_WEIGHT_LYRICS,
                lyricsFontScale = prefs.getFiniteFloat(Keys.LYRICS_FONT_SCALE, AppDefaults.LYRICS_FONT_SCALE),
                lyricsWeightOverride = prefs[Keys.LYRICS_WEIGHT_OVERRIDE] ?: AppDefaults.LYRICS_WEIGHT_OVERRIDE,
                lyricsItalic = prefs[Keys.LYRICS_ITALIC] ?: AppDefaults.LYRICS_ITALIC,
                lyricsLineSpacing = prefs.getFiniteFloat(Keys.LYRICS_LINE_SPACING, AppDefaults.LYRICS_LINE_SPACING),
                lyricsTextCase = LyricsTextCase.fromId(prefs[Keys.LYRICS_TEXT_CASE]),
                lyricsAlignment = LyricsAlignment.fromId(prefs[Keys.LYRICS_ALIGNMENT]),
                customFontWeightLyricsDelta = prefs[Keys.CUSTOM_FONT_WEIGHT_LYRICS_DELTA] ?: AppDefaults.CUSTOM_FONT_WEIGHT_LYRICS_DELTA,
                activeLyricsFontWeightDelta = prefs[Keys.ACTIVE_LYRICS_FONT_WEIGHT_DELTA] ?: AppDefaults.ACTIVE_LYRICS_FONT_WEIGHT_DELTA,

                immersiveBackground = prefs[Keys.IMMERSIVE_BACKGROUND] ?: AppDefaults.ANIMATED_ARTWORK_IMMERSIVE_BACKGROUND,
                playerDynamicBackground = prefs[Keys.PLAYER_DYNAMIC_BACKGROUND] ?: AppDefaults.PLAYER_DYNAMIC_BACKGROUND,
                playerStyleBlur = prefs[Keys.PLAYER_STYLE_BLUR] ?: AppDefaults.PLAYER_STYLE_BLUR,
                playerStyleAccent = prefs[Keys.PLAYER_STYLE_ACCENT] ?: AppDefaults.PLAYER_STYLE_ACCENT,
                cardBlackBackground = prefs[Keys.CARD_BLACK_BACKGROUND] ?: AppDefaults.CARD_BLACK_BACKGROUND,
                cardAccentBackground = prefs[Keys.CARD_ACCENT_BACKGROUND] ?: AppDefaults.CARD_ACCENT_BACKGROUND,
                cardAccentColors = prefs[Keys.CARD_ACCENT_COLORS] ?: AppDefaults.CARD_ACCENT_COLORS,
                fullAccentColors = prefs[Keys.FULL_ACCENT_COLORS] ?: AppDefaults.FULL_ACCENT_COLORS,
                m3StyledIcons = prefs[Keys.M3_STYLED_ICONS] ?: AppDefaults.M3_STYLED_ICONS,
                enableSlideGesture = prefs[Keys.ENABLE_SLIDE_GESTURE] ?: AppDefaults.ENABLE_SLIDE_GESTURE,
                playerLyricLineTransition = LyricLineTransition.fromId(prefs[Keys.PLAYER_LYRIC_LINE_TRANSITION]),
                playerArtScale = prefs.getFiniteFloat(Keys.PLAYER_ART_SCALE, AppDefaults.PLAYER_ART_SCALE),
                likeCelebrationAnimation = prefs[Keys.LIKE_CELEBRATION_ANIMATION] ?: AppDefaults.LIKE_CELEBRATION_ANIMATION,
                showRemainingTime = prefs[Keys.SHOW_REMAINING_TIME] ?: AppDefaults.SHOW_REMAINING_TIME,
                segmentedUtilityButtons = prefs[Keys.SEGMENTED_UTILITY_BUTTONS] ?: AppDefaults.SEGMENTED_UTILITY_BUTTONS,
                disableAnimatedDuration = prefs[Keys.DISABLE_ANIMATED_DURATION] ?: AppDefaults.DISABLE_ANIMATED_DURATION,

                qualityBadgeLook = prefs[Keys.QUALITY_BADGE_LOOK] ?: AppDefaults.QUALITY_BADGE_LOOK,
                qualityBadgeIcon = prefs[Keys.QUALITY_BADGE_ICON] ?: AppDefaults.QUALITY_BADGE_ICON,
                qualityBadgeColors = prefs[Keys.QUALITY_BADGE_COLORS] ?: AppDefaults.QUALITY_BADGE_COLORS,
                qualityBadgeSeparator = prefs[Keys.QUALITY_BADGE_SEPARATOR] ?: AppDefaults.QUALITY_BADGE_SEPARATOR,
                qualityBadgeShape = prefs[Keys.QUALITY_BADGE_SHAPE] ?: AppDefaults.QUALITY_BADGE_SHAPE,
                qualityBadgeLayout = prefs[Keys.QUALITY_BADGE_LAYOUT] ?: AppDefaults.QUALITY_BADGE_LAYOUT,
                qualityBadgeFields = prefs[Keys.QUALITY_BADGE_FIELDS] ?: AppDefaults.QUALITY_BADGE_FIELDS,

                disableSquiggle = prefs[Keys.DISABLE_SQUIGGLE] ?: AppDefaults.DISABLE_SQUIGGLE,
                progressBarThickness = prefs.getFiniteFloat(Keys.PROGRESS_BAR_THICKNESS, AppDefaults.PROGRESS_BAR_THICKNESS),
                progressWaveHeight = prefs.getFiniteFloat(Keys.PROGRESS_WAVE_HEIGHT, AppDefaults.PROGRESS_WAVE_HEIGHT),
                progressWaveLength = prefs.getFiniteFloat(Keys.PROGRESS_WAVE_LENGTH, AppDefaults.PROGRESS_WAVE_LENGTH),
                progressWaveSpeed = prefs.getFiniteFloat(Keys.PROGRESS_WAVE_SPEED, AppDefaults.PROGRESS_WAVE_SPEED),
                progressThumbStyle = prefs[Keys.PROGRESS_THUMB_STYLE] ?: AppDefaults.PROGRESS_THUMB_STYLE,
                progressThumbWidth = prefs.getFiniteFloat(Keys.PROGRESS_THUMB_WIDTH, AppDefaults.PROGRESS_THUMB_WIDTH),
                progressThumbHeight = prefs.getFiniteFloat(Keys.PROGRESS_THUMB_HEIGHT, AppDefaults.PROGRESS_THUMB_HEIGHT),
                progressThumbGap = prefs.getFiniteFloat(Keys.PROGRESS_THUMB_GAP, AppDefaults.PROGRESS_THUMB_GAP),
                progressInactiveOpacity = prefs.getFiniteFloat(Keys.PROGRESS_INACTIVE_OPACITY, AppDefaults.PROGRESS_INACTIVE_OPACITY),
                progressWaveFromStart = prefs[Keys.PROGRESS_WAVE_FROM_START] ?: AppDefaults.PROGRESS_WAVE_FROM_START,
                progressFreezeWhenPaused = prefs[Keys.PROGRESS_FREEZE_WHEN_PAUSED] ?: AppDefaults.PROGRESS_FREEZE_WHEN_PAUSED,
                progressGrowThumbOnDrag = prefs[Keys.PROGRESS_GROW_THUMB_ON_DRAG] ?: AppDefaults.PROGRESS_GROW_THUMB_ON_DRAG,

                artworkVisualizerType = prefs[Keys.ARTWORK_VISUALIZER_TYPE] ?: AppDefaults.ARTWORK_VISUALIZER_TYPE,
                artworkVisualizerIntensity = prefs[Keys.ARTWORK_VISUALIZER_INTENSITY] ?: AppDefaults.ARTWORK_VISUALIZER_INTENSITY,
                artworkVisualizerColors = prefs[Keys.ARTWORK_VISUALIZER_COLORS] ?: AppDefaults.ARTWORK_VISUALIZER_COLORS,
                artworkVisualizerSyncMs = prefs[Keys.ARTWORK_VISUALIZER_SYNC_MS] ?: AppDefaults.ARTWORK_VISUALIZER_SYNC_MS,

                animatedArtworkMode = AnimatedArtworkMode.fromId(prefs[Keys.ANIMATED_ARTWORK_MODE]),
                animatedArtworkSource = AnimatedArtworkSource.fromId(prefs[Keys.ANIMATED_ARTWORK_SOURCE]),
                animateAlbumCover = prefs[Keys.ANIMATE_ALBUM_COVER] ?: AppDefaults.ANIMATED_ARTWORK_ANIMATE_ALBUM_COVER,
                animateAlbumCoverByStyleJson = prefs[Keys.ANIMATE_ALBUM_COVER_BY_STYLE] ?: "{}",
                ambientGlow = prefs[Keys.AMBIENT_GLOW] ?: AppDefaults.ANIMATED_ARTWORK_AMBIENT_GLOW,
                animatedArtworkCacheLimitMb = prefs[Keys.ANIMATED_ARTWORK_CACHE_LIMIT_MB] ?: AppDefaults.ANIMATED_ARTWORK_CACHE_LIMIT_MB,

                lyricsSyncStyle = LyricsSyncStyle.fromId(prefs[Keys.LYRICS_SYNC_STYLE] ?: AppDefaults.LYRICS_SYNC_STYLE),
                dynamicLyrics = prefs[Keys.DYNAMIC_LYRICS] ?: AppDefaults.DYNAMIC_LYRICS,
                dynamicColorActiveLyrics = prefs[Keys.DYNAMIC_COLOR_ACTIVE_LYRICS] ?: AppDefaults.DYNAMIC_COLOR_ACTIVE_LYRICS,
                activeLyricsIntensity = prefs.getFiniteFloat(Keys.ACTIVE_LYRICS_INTENSITY, AppDefaults.ACTIVE_LYRICS_INTENSITY),
                inactiveLyricsOpacity = prefs.getFiniteFloat(Keys.INACTIVE_LYRICS_OPACITY, AppDefaults.DEFAULT_INACTIVE_LYRICS_OPACITY),
                lyricsNoLineGrouping = prefs[Keys.LYRICS_NO_LINE_GROUPING] ?: AppDefaults.LYRICS_NO_LINE_GROUPING,
                showLyricsTranslation = prefs[Keys.SHOW_LYRICS_TRANSLATION] ?: AppDefaults.SHOW_LYRICS_TRANSLATION,
                showLyricsRomanization = prefs[Keys.SHOW_LYRICS_ROMANIZATION] ?: AppDefaults.SHOW_LYRICS_ROMANIZATION,
                lyricsOwnBackground = prefs[Keys.LYRICS_OWN_BACKGROUND] ?: AppDefaults.LYRICS_OWN_BACKGROUND,
                enableLyricsGradient = prefs[Keys.ENABLE_LYRICS_GRADIENT] ?: AppDefaults.ENABLE_LYRICS_GRADIENT,
                ambientColorBackground = prefs[Keys.AMBIENT_COLOR_BACKGROUND] ?: AppDefaults.AMBIENT_COLOR_BACKGROUND,
                blurredArtworkForLyrics = prefs[Keys.BLURRED_ARTWORK_FOR_LYRICS] ?: AppDefaults.BLURRED_ARTWORK_FOR_LYRICS,
                lyricsProvider = prefs[Keys.LYRICS_PROVIDER] ?: AppDefaults.DEFAULT_LYRICS_PROVIDER,
                lyricsProviderOrder = decodeStringList(prefs[Keys.LYRICS_PROVIDER_ORDER], AppDefaults.defaultLyricsProviderOrder),
                lyricsProvidersOff = decodeStringList(prefs[Keys.LYRICS_PROVIDERS_OFF], emptyList()),
                autoLyricsFallback = prefs[Keys.AUTO_LYRICS_FALLBACK] ?: AppDefaults.AUTO_LYRICS_FALLBACK,
                lyricsOffsetMs = prefs[Keys.LYRICS_OFFSET_MS] ?: AppDefaults.DEFAULT_LYRICS_OFFSET_MS,
                lyricsGestureTutorialSeen = prefs[Keys.LYRICS_GESTURE_TUTORIAL_SEEN] ?: AppDefaults.LYRICS_GESTURE_TUTORIAL_SEEN,

                lastQueueSongIds = decodeLongList(prefs[Keys.LAST_QUEUE_SONG_IDS]),
                lastQueueIndex = prefs[Keys.LAST_QUEUE_INDEX] ?: -1,
                audioFocus = prefs[Keys.AUDIO_FOCUS] ?: AppDefaults.AUDIO_FOCUS,
                audioFocusRequestOnPlay = prefs[Keys.AUDIO_FOCUS_REQUEST_ON_PLAY] ?: AppDefaults.AUDIO_FOCUS_REQUEST_ON_PLAY,
                audioFocusReleaseOnPause = prefs[Keys.AUDIO_FOCUS_RELEASE_ON_PAUSE] ?: AppDefaults.AUDIO_FOCUS_RELEASE_ON_PAUSE,
                audioFocusStopOnOtherSession = prefs[Keys.AUDIO_FOCUS_STOP_ON_OTHER_SESSION] ?: AppDefaults.AUDIO_FOCUS_STOP_ON_OTHER_SESSION,
                audioFocusRestartOnGain = prefs[Keys.AUDIO_FOCUS_RESTART_ON_GAIN] ?: AppDefaults.AUDIO_FOCUS_RESTART_ON_GAIN,
                resumeAfterCall = prefs[Keys.RESUME_AFTER_CALL] ?: AppDefaults.RESUME_AFTER_CALL,
                pauseOnDuck = prefs[Keys.PAUSE_ON_DUCK] ?: AppDefaults.PAUSE_ON_DUCK,
                permanentAudioFocusChange = prefs[Keys.PERMANENT_AUDIO_FOCUS_CHANGE] ?: AppDefaults.PERMANENT_AUDIO_FOCUS_CHANGE,
                searchPlaysOnlySong = prefs[Keys.SEARCH_PLAYS_ONLY_SONG] ?: AppDefaults.SEARCH_PLAYS_ONLY_SONG,
                fadePlayPauseStop = prefs[Keys.FADE_PLAY_PAUSE_STOP] ?: AppDefaults.FADE_PLAY_PAUSE_STOP,
                playPauseStopFadeMs = prefs[Keys.PLAY_PAUSE_STOP_FADE_MS] ?: AppDefaults.PLAY_PAUSE_STOP_FADE_MS,
                crossfadeEnabled = prefs[Keys.CROSSFADE_ENABLED] ?: AppDefaults.CROSSFADE_ENABLED,
                crossmixDurationSeconds = prefs.getFiniteFloat(Keys.CROSSMIX_DURATION_SECONDS, AppDefaults.CROSSMIX_DURATION_SECONDS),
                crossmixSmartTransitions = prefs[Keys.CROSSMIX_SMART_TRANSITIONS] ?: AppDefaults.CROSSMIX_SMART_TRANSITIONS,
                crossmixBeatMixing = prefs[Keys.CROSSMIX_BEAT_MIXING] ?: AppDefaults.CROSSMIX_BEAT_MIXING,
                equalizerGlobalMode = prefs[Keys.EQUALIZER_GLOBAL_MODE] ?: AppDefaults.EQUALIZER_GLOBAL_MODE,
                firstTimeEqualizer = prefs[Keys.FIRST_TIME_EQUALIZER] ?: AppDefaults.FIRST_TIME_EQUALIZER,
                globalEqualizerGains = decodeDoubleList(prefs[Keys.GLOBAL_EQUALIZER_GAINS], AppDefaults.createDefaultEqualizerGains()),
                exclusiveHardwareMode = prefs[Keys.EXCLUSIVE_HARDWARE_MODE] ?: AppDefaults.EXCLUSIVE_HARDWARE_MODE,
                enableAudioCache = prefs[Keys.ENABLE_AUDIO_CACHE] ?: AppDefaults.ENABLE_AUDIO_CACHE,
                audioCacheSizeMb = prefs[Keys.AUDIO_CACHE_SIZE_MB] ?: AppDefaults.AUDIO_CACHE_SIZE_MB,
                audioCacheSecs = prefs[Keys.AUDIO_CACHE_SECS] ?: AppDefaults.AUDIO_CACHE_SECS,
                audioBackCacheSizeMb = prefs[Keys.AUDIO_BACK_CACHE_SIZE_MB] ?: AppDefaults.AUDIO_BACK_CACHE_SIZE_MB,

                downloadArtwork = prefs[Keys.DOWNLOAD_ARTWORK] ?: AppDefaults.DOWNLOAD_ARTWORK,
                onlineEnabled = prefs[Keys.ONLINE_ENABLED] ?: AppDefaults.ONLINE_ENABLED,
                onlineDisclaimerAccepted = prefs[Keys.ONLINE_DISCLAIMER_ACCEPTED] ?: AppDefaults.ONLINE_DISCLAIMER_ACCEPTED,
                onlineQualityWifi = OnlineQuality.fromId(prefs[Keys.ONLINE_QUALITY_WIFI] ?: AppDefaults.ONLINE_QUALITY_WIFI),
                onlineQualityMobile = OnlineQuality.fromId(prefs[Keys.ONLINE_QUALITY_MOBILE] ?: AppDefaults.ONLINE_QUALITY_MOBILE),
                onlineCachePlayed = prefs[Keys.ONLINE_CACHE_PLAYED] ?: AppDefaults.ONLINE_CACHE_PLAYED,
                onlineCachePlayedOnMobile = prefs[Keys.ONLINE_CACHE_PLAYED_ON_MOBILE] ?: AppDefaults.ONLINE_CACHE_PLAYED_ON_MOBILE,
                onlinePreload = prefs[Keys.ONLINE_PRELOAD] ?: AppDefaults.ONLINE_PRELOAD,
                onlinePreloadOnMobile = prefs[Keys.ONLINE_PRELOAD_ON_MOBILE] ?: AppDefaults.ONLINE_PRELOAD_ON_MOBILE,
                onlineCacheLimitMb = prefs[Keys.ONLINE_CACHE_LIMIT_MB] ?: AppDefaults.ONLINE_CACHE_LIMIT_MB,
                onlinePreferLocal = prefs[Keys.ONLINE_PREFER_LOCAL] ?: AppDefaults.ONLINE_PREFER_LOCAL,
                onlineDownloadDir = prefs[Keys.ONLINE_DOWNLOAD_DIR],
                onlineDownloadQuality = OnlineQuality.fromId(prefs[Keys.ONLINE_DOWNLOAD_QUALITY] ?: AppDefaults.ONLINE_DOWNLOAD_QUALITY),
                contentRegion = prefs[Keys.CONTENT_REGION],
                contentLanguage = prefs[Keys.CONTENT_LANGUAGE],
                useAccount = prefs[Keys.USE_ACCOUNT] ?: AppDefaults.ONLINE_USE_ACCOUNT,
                sendHistoryToYouTube = prefs[Keys.SEND_HISTORY_TO_YOUTUBE] ?: AppDefaults.ONLINE_SEND_HISTORY_TO_YOUTUBE,
                sendDislikesToYouTube = prefs[Keys.SEND_DISLIKES_TO_YOUTUBE] ?: AppDefaults.ONLINE_SEND_DISLIKES_TO_YOUTUBE,
                privateSessionUntilMs = prefs[Keys.PRIVATE_SESSION_UNTIL_MS],

                sourceQualityWifi = SourceQuality.fromId(prefs[Keys.SOURCE_QUALITY_WIFI] ?: AppDefaults.SOURCE_QUALITY_WIFI),
                sourceQualityMobile = SourceQuality.fromId(prefs[Keys.SOURCE_QUALITY_MOBILE] ?: AppDefaults.SOURCE_QUALITY_MOBILE),
                losslessOnlyOnLosslessOutputs = prefs[Keys.SOURCE_LOSSLESS_ONLY_ON_LOSSLESS_OUTPUTS] ?: AppDefaults.SOURCE_LOSSLESS_ONLY_ON_LOSSLESS_OUTPUTS,
                substituteYoutube = prefs[Keys.SOURCE_SUBSTITUTE_YOUTUBE] ?: AppDefaults.SOURCE_SUBSTITUTE_YOUTUBE,
                sourceDownloadQuality = SourceQuality.fromId(prefs[Keys.SOURCE_DOWNLOAD_QUALITY] ?: AppDefaults.SOURCE_DOWNLOAD_QUALITY),
                sourceCacheLimitMb = prefs[Keys.SOURCE_CACHE_LIMIT_MB] ?: AppDefaults.SOURCE_CACHE_LIMIT_MB,
                upgradeWhilePlaying = prefs[Keys.SOURCE_UPGRADE_WHILE_PLAYING] ?: AppDefaults.SOURCE_UPGRADE_WHILE_PLAYING,

                libraryFolders = decodeStringList(prefs[Keys.LIBRARY_FOLDERS], emptyList()),
                excludedFolders = decodeStringList(prefs[Keys.EXCLUDED_FOLDERS], emptyList()),
                safTreeUris = decodeStringList(prefs[Keys.SAF_TREE_URIS], emptyList()),
                includeSystemAndMessagingAudio = prefs[Keys.INCLUDE_SYSTEM_AND_MESSAGING_AUDIO] ?: AppDefaults.INCLUDE_SYSTEM_AND_MESSAGING_AUDIO,
                songSortStrategy = songSortStrategy,
                albumSortOption = AlbumSortOption.fromIndex(prefs[Keys.ALBUM_SORT_OPTION] ?: AppDefaults.DEFAULT_ALBUM_SORT_OPTION_INDEX),
                artistSortOption = ArtistSortOption.fromIndex(prefs[Keys.ARTIST_SORT_OPTION] ?: AppDefaults.DEFAULT_ARTIST_SORT_OPTION_INDEX),
                genreSortOption = GenreSortOption.fromIndex(prefs[Keys.GENRE_SORT_OPTION] ?: AppDefaults.DEFAULT_GENRE_SORT_OPTION_INDEX),
                collectionSortOption = CollectionSortOption.fromIndex(prefs[Keys.COLLECTION_SORT_OPTION] ?: AppDefaults.DEFAULT_COLLECTION_SORT_OPTION_INDEX),

                language = prefs[Keys.LANGUAGE] ?: AppDefaults.LANGUAGE,
                userName = prefs[Keys.USER_NAME] ?: "",
                userPhotoPath = prefs[Keys.USER_PHOTO_PATH],
                showHeaderProfilePhoto = prefs[Keys.SHOW_HEADER_PROFILE_PHOTO] ?: AppDefaults.SHOW_HEADER_PROFILE_PHOTO,
                selectedAvatarAsset = prefs[Keys.SELECTED_AVATAR_ASSET] ?: AppDefaults.SELECTED_AVATAR_ASSET,
                avatarDynamicColor = prefs[Keys.AVATAR_DYNAMIC_COLOR] ?: AppDefaults.AVATAR_DYNAMIC_COLOR,
                welcomeCompleted = prefs[Keys.WELCOME_COMPLETED] ?: false,
                tasteSetupCompleted = prefs[Keys.TASTE_SETUP_COMPLETED] ?: false,
                firstScanCompleted = prefs[Keys.FIRST_SCAN_COMPLETED] ?: false,
                homeRedesignV1 = prefs[Keys.HOME_REDESIGN_V1] ?: false,
                settingsV2 = prefs[Keys.SETTINGS_V2] ?: false,
                settingsV3 = prefs[Keys.SETTINGS_V3] ?: false,
                showPerformanceOptimizer = prefs[Keys.SHOW_PERFORMANCE_OPTIMIZER] ?: AppDefaults.SHOW_PERFORMANCE_OPTIMIZER,
                lyricsProviderWordSyncMigrated = prefs[Keys.LYRICS_PROVIDER_WORD_SYNC_MIGRATED] ?: false,
                lyricsOffsetPerSongMigrated = prefs[Keys.LYRICS_OFFSET_PER_SONG_MIGRATED] ?: false,
                lyricsOffsetEarlierMigrated = prefs[Keys.LYRICS_OFFSET_EARLIER_MIGRATED] ?: false,
                stackSansDefaultMigrated = prefs[Keys.STACK_SANS_DEFAULT_MIGRATED] ?: false,
                activeLyricsIntensityDefaultMigrated = prefs[Keys.ACTIVE_LYRICS_INTENSITY_DEFAULT_MIGRATED] ?: false,
            )
        }

        private fun decodeStringList(raw: String?, fallback: List<String>): List<String> {
            if (raw.isNullOrBlank()) return fallback
            return runCatching {
                json.parseToJsonElement(raw).jsonArray.map { it.jsonPrimitive.content }
            }.getOrElse { fallback }
        }

        private fun decodeLongList(raw: String?): List<Long> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                json.parseToJsonElement(raw).jsonArray.mapNotNull { it.jsonPrimitive.longOrNull }
            }.getOrElse { emptyList() }
        }

        private fun decodeDoubleList(raw: String?, fallback: List<Double>): List<Double> {
            if (raw.isNullOrBlank()) return fallback
            return runCatching {
                val decoded = json.parseToJsonElement(raw).jsonArray.mapNotNull { it.jsonPrimitive.doubleOrNull }
                if (decoded.size >= 48) decoded else fallback
            }.getOrElse { fallback }
        }
        val booleanKeys = listOf(
            Keys.DARK_THEME, Keys.DYNAMIC_THEMING, Keys.DYNAMIC_ACCENT, Keys.SAVE_DYNAMIC_COLOR,
            Keys.PLAYER_GRADIENT, Keys.ANIMATE_PLAYER_GRADIENT, Keys.PLAYER_LYRIC_LINE,
            Keys.SHOW_QUALITY_BADGE, Keys.SHOW_ALBUM_ARTIST, Keys.SHUFFLE, Keys.STOP_ON_TASK_REMOVED,
            Keys.PERSIST_QUEUE, Keys.KEEP_SONG_PROGRESS, Keys.RESUME_BT, Keys.RESUME_ON_START,
            Keys.DISABLE_HAPTICS, Keys.EQUALIZER_ENABLED, Keys.ENABLE_INTERNET, Keys.SORT_ASC,
            Keys.KEEP_SCREEN_AWAKE, Keys.KEEP_BACKGROUND_GRADIENT, Keys.ANIMATE_BACKGROUND_GRADIENT,
            Keys.DISABLE_BLUR, Keys.ALWAYS_BLUR_SHEETS, Keys.PAGE_HEADER_BLUR, Keys.STATUS_BAR_BLUR,
            Keys.BLUR_MUSIC_BAR, Keys.FROSTED_MUSIC_BAR, Keys.PILL_MUSIC_BAR, Keys.BLUR_NAVBAR,
            Keys.CLASSIC_NAVBAR, Keys.FORCE_HIGH_REFRESH_RATE, Keys.ARTIST_GROUP_BY_ALBUM,
            Keys.SHOW_ALBUM_IN_QUICK_PICKS, Keys.SHOW_CACHED_SONGS, Keys.SHOW_HOME_ARTISTS,
            Keys.SHOW_HOME_ALBUMS, Keys.SHOW_HOME_GENRES, Keys.SHOW_HOME_RECENT, Keys.SHOW_HOME_PLAYLISTS,
            Keys.USE_NEW_FONT, Keys.USE_NEW_FONT_LYRICS, Keys.LYRICS_ITALIC,
            Keys.IMMERSIVE_BACKGROUND, Keys.PLAYER_DYNAMIC_BACKGROUND, Keys.PLAYER_STYLE_BLUR,
            Keys.PLAYER_STYLE_ACCENT, Keys.CARD_BLACK_BACKGROUND, Keys.CARD_ACCENT_BACKGROUND,
            Keys.CARD_ACCENT_COLORS, Keys.FULL_ACCENT_COLORS, Keys.M3_STYLED_ICONS,
            Keys.ENABLE_SLIDE_GESTURE, Keys.LIKE_CELEBRATION_ANIMATION, Keys.SHOW_REMAINING_TIME,
            Keys.SEGMENTED_UTILITY_BUTTONS, Keys.DISABLE_ANIMATED_DURATION, Keys.DISABLE_SQUIGGLE,
            Keys.PROGRESS_WAVE_FROM_START, Keys.PROGRESS_FREEZE_WHEN_PAUSED, Keys.PROGRESS_GROW_THUMB_ON_DRAG,
            Keys.ANIMATE_ALBUM_COVER, Keys.AMBIENT_GLOW, Keys.DYNAMIC_LYRICS,
            Keys.DYNAMIC_COLOR_ACTIVE_LYRICS, Keys.LYRICS_NO_LINE_GROUPING, Keys.SHOW_LYRICS_TRANSLATION,
            Keys.SHOW_LYRICS_ROMANIZATION, Keys.LYRICS_OWN_BACKGROUND, Keys.ENABLE_LYRICS_GRADIENT,
            Keys.AMBIENT_COLOR_BACKGROUND, Keys.BLURRED_ARTWORK_FOR_LYRICS, Keys.AUTO_LYRICS_FALLBACK,
            Keys.LYRICS_GESTURE_TUTORIAL_SEEN, Keys.AUDIO_FOCUS, Keys.AUDIO_FOCUS_REQUEST_ON_PLAY,
            Keys.AUDIO_FOCUS_RELEASE_ON_PAUSE, Keys.AUDIO_FOCUS_STOP_ON_OTHER_SESSION,
            Keys.AUDIO_FOCUS_RESTART_ON_GAIN, Keys.RESUME_AFTER_CALL, Keys.PAUSE_ON_DUCK,
            Keys.PERMANENT_AUDIO_FOCUS_CHANGE, Keys.SEARCH_PLAYS_ONLY_SONG, Keys.FADE_PLAY_PAUSE_STOP,
            Keys.CROSSFADE_ENABLED, Keys.CROSSMIX_SMART_TRANSITIONS, Keys.CROSSMIX_BEAT_MIXING,
            Keys.EQUALIZER_GLOBAL_MODE, Keys.FIRST_TIME_EQUALIZER, Keys.EXCLUSIVE_HARDWARE_MODE,
            Keys.ENABLE_AUDIO_CACHE, Keys.DOWNLOAD_ARTWORK, Keys.ONLINE_ENABLED,
            Keys.ONLINE_DISCLAIMER_ACCEPTED, Keys.ONLINE_CACHE_PLAYED, Keys.ONLINE_CACHE_PLAYED_ON_MOBILE,
            Keys.ONLINE_PRELOAD, Keys.ONLINE_PRELOAD_ON_MOBILE, Keys.ONLINE_PREFER_LOCAL,
            Keys.USE_ACCOUNT, Keys.SEND_HISTORY_TO_YOUTUBE, Keys.SEND_DISLIKES_TO_YOUTUBE,
            Keys.SOURCE_LOSSLESS_ONLY_ON_LOSSLESS_OUTPUTS, Keys.SOURCE_SUBSTITUTE_YOUTUBE,
            Keys.SOURCE_UPGRADE_WHILE_PLAYING, Keys.INCLUDE_SYSTEM_AND_MESSAGING_AUDIO,
            Keys.SHOW_HEADER_PROFILE_PHOTO, Keys.AVATAR_DYNAMIC_COLOR,
            Keys.WELCOME_COMPLETED, Keys.TASTE_SETUP_COMPLETED, Keys.FIRST_SCAN_COMPLETED,
            Keys.PAGE_HEADER_BLUR_PREF, Keys.FROSTED_MUSIC_BAR_PREF, Keys.PILL_MUSIC_BAR_PREF,
            Keys.HOME_REDESIGN_V1, Keys.SETTINGS_V2, Keys.SETTINGS_V3, Keys.SHOW_PERFORMANCE_OPTIMIZER,
            Keys.LYRICS_PROVIDER_WORD_SYNC_MIGRATED, Keys.LYRICS_OFFSET_PER_SONG_MIGRATED,
            Keys.LYRICS_OFFSET_EARLIER_MIGRATED, Keys.STACK_SANS_DEFAULT_MIGRATED,
            Keys.ACTIVE_LYRICS_INTENSITY_DEFAULT_MIGRATED,
        )

        val intKeys = listOf(
            Keys.ACCENT_COLOR, Keys.REPEAT_MODE, Keys.HAPTIC_STRENGTH, Keys.SONG_SORT,
            Keys.CUSTOM_FONT_WEIGHT, Keys.CUSTOM_FONT_WEIGHT_DELTA, Keys.LYRICS_WEIGHT_OVERRIDE,
            Keys.CUSTOM_FONT_WEIGHT_LYRICS_DELTA,
            Keys.ACTIVE_LYRICS_FONT_WEIGHT_DELTA, Keys.QUALITY_BADGE_LOOK, Keys.QUALITY_BADGE_ICON,
            Keys.QUALITY_BADGE_COLORS, Keys.QUALITY_BADGE_SEPARATOR, Keys.QUALITY_BADGE_SHAPE,
            Keys.QUALITY_BADGE_LAYOUT, Keys.QUALITY_BADGE_FIELDS, Keys.PROGRESS_THUMB_STYLE,
            Keys.ARTWORK_VISUALIZER_TYPE, Keys.ARTWORK_VISUALIZER_INTENSITY, Keys.ARTWORK_VISUALIZER_COLORS,
            Keys.ARTWORK_VISUALIZER_SYNC_MS, Keys.ANIMATED_ARTWORK_CACHE_LIMIT_MB, Keys.LYRICS_OFFSET_MS,
            Keys.LAST_QUEUE_INDEX, Keys.PLAY_PAUSE_STOP_FADE_MS, Keys.AUDIO_CACHE_SIZE_MB,
            Keys.AUDIO_CACHE_SECS, Keys.AUDIO_BACK_CACHE_SIZE_MB, Keys.ONLINE_CACHE_LIMIT_MB,
            Keys.SOURCE_CACHE_LIMIT_MB, Keys.SONG_SORT_STRATEGY, Keys.ALBUM_SORT_OPTION,
            Keys.ARTIST_SORT_OPTION, Keys.GENRE_SORT_OPTION, Keys.COLLECTION_SORT_OPTION,
        )

        val longKeys = listOf(
            Keys.LAST_SONG_ID, Keys.LAST_POSITION_MS, Keys.PRIVATE_SESSION_UNTIL_MS,
        )

        val floatKeys = listOf(
            Keys.ACCENT_VIBRANCY, Keys.VOLUME, Keys.SHEET_BLUR_INTENSITY, Keys.HEADER_BLUR_INTENSITY,
            Keys.STATUS_BAR_BLUR_INTENSITY, Keys.HOME_DARKNESS, Keys.SONGS_DARKNESS, Keys.LIBRARY_DARKNESS,
            Keys.MUSIC_DARKNESS, Keys.LYRICS_DARKNESS, Keys.DESKTOP_BACKGROUND_DARKNESS,
            Keys.PLAYER_BLUR_INTENSITY, Keys.LYRICS_BLUR_INTENSITY,
            Keys.BG_BRIGHTNESS, Keys.BG_OPACITY, Keys.MUSIC_BAR_BLUR_INTENSITY, Keys.NAVBAR_BLUR_INTENSITY,
            Keys.UI_SCALE, Keys.DESKTOP_UI_SCALE, Keys.LETTER_SPACING_PERCENT, Keys.LYRICS_FONT_SCALE,
            Keys.LYRICS_LINE_SPACING,
            Keys.PLAYER_ART_SCALE, Keys.PROGRESS_BAR_THICKNESS, Keys.PROGRESS_WAVE_HEIGHT,
            Keys.PROGRESS_WAVE_LENGTH, Keys.PROGRESS_WAVE_SPEED, Keys.PROGRESS_THUMB_WIDTH,
            Keys.PROGRESS_THUMB_HEIGHT, Keys.PROGRESS_THUMB_GAP, Keys.PROGRESS_INACTIVE_OPACITY,
            Keys.ACTIVE_LYRICS_INTENSITY, Keys.INACTIVE_LYRICS_OPACITY, Keys.CROSSMIX_DURATION_SECONDS,
        )

        val stringKeys = listOf(
            Keys.FONT_FAMILY, Keys.PLAYER_STYLE, Keys.LYRICS_STYLE, Keys.APP_BLUR_STYLE,
            Keys.PLAYER_BLUR_STYLE, Keys.CUSTOM_BG_IMAGE_PATH, Keys.MUSIC_BAR_STYLE, Keys.MUSIC_BAR_STYLE_PREF,
            Keys.NAVBAR_STYLE, Keys.NAVBAR_STYLE_PREF,
            Keys.HOME_SECTION_ORDER, Keys.LIBRARY_PINS, Keys.CUSTOM_FONT_FAMILY_LYRICS,
            Keys.CUSTOM_FONT_WEIGHT_LYRICS,
            Keys.LYRICS_TEXT_CASE, Keys.LYRICS_ALIGNMENT, Keys.PLAYER_LYRIC_LINE_TRANSITION,
            Keys.ANIMATED_ARTWORK_MODE, Keys.ANIMATED_ARTWORK_SOURCE, Keys.ANIMATE_ALBUM_COVER_BY_STYLE,
            Keys.LYRICS_SYNC_STYLE, Keys.LYRICS_PROVIDER, Keys.LYRICS_PROVIDER_ORDER,
            Keys.LYRICS_PROVIDERS_OFF, Keys.LAST_QUEUE_SONG_IDS, Keys.GLOBAL_EQUALIZER_GAINS,
            Keys.ONLINE_QUALITY_WIFI, Keys.ONLINE_QUALITY_MOBILE, Keys.ONLINE_DOWNLOAD_DIR,
            Keys.ONLINE_DOWNLOAD_QUALITY, Keys.CONTENT_REGION, Keys.CONTENT_LANGUAGE,
            Keys.SOURCE_QUALITY_WIFI, Keys.SOURCE_QUALITY_MOBILE, Keys.SOURCE_DOWNLOAD_QUALITY,
            Keys.LIBRARY_FOLDERS, Keys.EXCLUDED_FOLDERS, Keys.SAF_TREE_URIS,
            Keys.LANGUAGE, Keys.USER_NAME, Keys.USER_PHOTO_PATH, Keys.SELECTED_AVATAR_ASSET,
        )

        val booleanKeyNames = booleanKeys.map { it.name }.toSet()
        val intKeyNames = intKeys.map { it.name }.toSet()
        val longKeyNames = longKeys.map { it.name }.toSet()
        val floatKeyNames = floatKeys.map { it.name }.toSet()
        val stringKeyNames = stringKeys.map { it.name }.toSet()

        val allKeysByName: Map<String, Preferences.Key<*>> =
            (booleanKeys + intKeys + longKeys + floatKeys + stringKeys).associateBy { it.name }
    }
}
