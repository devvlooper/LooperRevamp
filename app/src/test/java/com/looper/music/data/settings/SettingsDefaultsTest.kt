package com.looper.music.data.settings

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.looper.music.core.defaults.AnimatedArtworkMode
import com.looper.music.core.defaults.AnimatedArtworkSource
import com.looper.music.core.defaults.AppBackgroundMode
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.defaults.ArtworkVisualizerColorMode
import com.looper.music.core.defaults.ArtworkVisualizerColors
import com.looper.music.core.defaults.ArtworkVisualizerIntensity
import com.looper.music.core.defaults.ArtworkVisualizerStyle
import com.looper.music.core.defaults.ArtworkVisualizerType
import com.looper.music.core.defaults.LyricLineTransition
import com.looper.music.core.defaults.LyricsAlignment
import com.looper.music.core.defaults.LyricsBgKind
import com.looper.music.core.defaults.LyricsStyle
import com.looper.music.core.defaults.LyricsSyncStyle
import com.looper.music.core.defaults.LyricsTextCase
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.defaults.OnlineQuality
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.core.defaults.ProgressBarStyle
import com.looper.music.core.defaults.ProgressThumbStyle
import com.looper.music.core.defaults.QualityBadgeColors
import com.looper.music.core.defaults.QualityBadgeField
import com.looper.music.core.defaults.QualityBadgeIcon
import com.looper.music.core.defaults.QualityBadgeLayout
import com.looper.music.core.defaults.QualityBadgeLook
import com.looper.music.core.defaults.QualityBadgeSeparator
import com.looper.music.core.defaults.QualityBadgeShape
import com.looper.music.core.defaults.QualityBadgeStyle
import com.looper.music.core.defaults.RepeatMode
import com.looper.music.core.defaults.SourceQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDefaultsTest {

    @Test
    fun appDefaultsMatchDoc26Table() {
        // Orders
        assertEquals(
            listOf(
                "quick_picks", "online_feed", "online_artists", "online_more",
                "playlists", "songs", "albums", "artists", "genres", "recent",
            ),
            AppDefaults.defaultHomeSectionOrder,
        )
        assertEquals(
            listOf(
                "quick_picks", "playlists", "recently_played",
                "featured_artists", "albums", "genres", "artists",
            ),
            AppDefaults.defaultDesktopHomeSectionOrder,
        )
        assertEquals(21, AppDefaults.defaultLyricsProviderOrder.size)
        assertEquals("LRC.RED", AppDefaults.defaultLyricsProviderOrder.first())
        assertEquals("LYRICSOVH", AppDefaults.defaultLyricsProviderOrder.last())
        assertEquals(listOf("home", "songs", "library"), AppDefaults.defaultNavTabsOrder)
        assertEquals(
            listOf(
                "theme", "now_playing", "lyrics", "audio_playback",
                "online", "library", "playback", "about", "support_us",
            ),
            AppDefaults.defaultSettingsCategoriesOrder,
        )
        assertEquals(
            listOf("VISIONOS", "ANDROID_VR", "IOS", "yt-dlp"),
            AppDefaults.defaultStreamClientOrder,
        )

        // Playback & Audio
        assertEquals(0, AppDefaults.DEFAULT_SONG_SORT_STRATEGY_INDEX)
        assertFalse(AppDefaults.DEFAULT_SORT_ASCENDING)
        assertEquals(0, AppDefaults.DEFAULT_ALBUM_SORT_OPTION_INDEX)
        assertEquals(0, AppDefaults.DEFAULT_ARTIST_SORT_OPTION_INDEX)
        assertEquals(0, AppDefaults.DEFAULT_GENRE_SORT_OPTION_INDEX)
        assertEquals(0, AppDefaults.DEFAULT_COLLECTION_SORT_OPTION_INDEX)
        assertEquals(1.0f, AppDefaults.VOLUME, 1e-6f)
        assertFalse(AppDefaults.SHUFFLE)
        assertEquals(0, AppDefaults.REPEAT_MODE)
        assertTrue(AppDefaults.AUDIO_FOCUS)
        assertTrue(AppDefaults.AUDIO_FOCUS_REQUEST_ON_PLAY)
        assertTrue(AppDefaults.AUDIO_FOCUS_RELEASE_ON_PAUSE)
        assertTrue(AppDefaults.AUDIO_FOCUS_STOP_ON_OTHER_SESSION)
        assertTrue(AppDefaults.AUDIO_FOCUS_RESTART_ON_GAIN)
        assertTrue(AppDefaults.STOP_ON_TASK_REMOVED)
        assertFalse(AppDefaults.PERSIST_QUEUE)
        assertFalse(AppDefaults.KEEP_SONG_PROGRESS)
        assertTrue(AppDefaults.FADE_PLAY_PAUSE_STOP)
        assertEquals(150, AppDefaults.PLAY_PAUSE_STOP_FADE_LENGTH)
        assertTrue(AppDefaults.RESUME_AFTER_CALL)
        assertFalse(AppDefaults.PAUSE_ON_DUCK)
        assertFalse(AppDefaults.RESUME_ON_BLUETOOTH_CONNECT)
        assertFalse(AppDefaults.RESUME_ON_START)
        assertFalse(AppDefaults.PERMANENT_AUDIO_FOCUS_CHANGE)
        assertTrue(AppDefaults.ENABLE_AUDIO_CACHE)
        assertEquals(200, AppDefaults.AUDIO_CACHE_SIZE_MB)
        assertEquals(120, AppDefaults.AUDIO_CACHE_SECS)
        assertEquals(100, AppDefaults.AUDIO_BACK_CACHE_SIZE_MB)
        assertFalse(AppDefaults.EXCLUSIVE_HARDWARE_MODE)
        assertFalse(AppDefaults.EQUALIZER_ENABLED)
        assertTrue(AppDefaults.EQUALIZER_GLOBAL_MODE)
        assertTrue(AppDefaults.FIRST_TIME_EQUALIZER)
        assertEquals(48, AppDefaults.createDefaultEqualizerGains().size)

        // Theme, UI & Display
        assertEquals("en", AppDefaults.LANGUAGE)
        assertTrue(AppDefaults.DARK_THEME)
        assertFalse(AppDefaults.ENABLE_DYNAMIC_THEMING)
        assertTrue(AppDefaults.SAVE_DYNAMIC_COLOR)
        assertEquals(0xFFFFFFFF.toInt(), AppDefaults.ACCENT_COLOR)
        assertEquals(0.3f, AppDefaults.DEFAULT_ACCENT_VIBRANCY, 1e-6f)
        assertTrue(AppDefaults.DISABLE_BLUR)
        assertFalse(AppDefaults.ALWAYS_BLUR_SHEETS)
        assertFalse(AppDefaults.BLUR_MUSIC_BAR)
        assertTrue(AppDefaults.PILL_MUSIC_BAR)
        assertTrue(AppDefaults.FROSTED_MUSIC_BAR)
        assertTrue(AppDefaults.SHOW_CACHED_SONGS)
        assertFalse(AppDefaults.STATUS_BAR_BLUR)
        assertTrue(AppDefaults.PLAYER_DYNAMIC_BACKGROUND)
        assertFalse(AppDefaults.KEEP_BACKGROUND_GRADIENT)
        assertFalse(AppDefaults.ANIMATE_BACKGROUND_GRADIENT)
        assertTrue(AppDefaults.ENABLE_PLAYER_GRADIENT)
        assertTrue(AppDefaults.ANIMATE_PLAYER_GRADIENT)
        assertFalse(AppDefaults.SEGMENTED_UTILITY_BUTTONS)
        assertTrue(AppDefaults.PLAYER_LYRIC_LINE)
        assertEquals("cube", AppDefaults.PLAYER_LYRIC_LINE_TRANSITION)
        assertEquals("immersive", AppDefaults.PLAYER_STYLE)
        assertFalse(AppDefaults.PLAYER_STYLE_ACCENT)
        assertFalse(AppDefaults.M3_STYLED_ICONS)
        assertFalse(AppDefaults.CARD_BLACK_BACKGROUND)
        assertFalse(AppDefaults.CARD_ACCENT_BACKGROUND)
        assertFalse(AppDefaults.CARD_ACCENT_COLORS)
        assertTrue(AppDefaults.PLAYER_STYLE_BLUR)
        assertTrue(AppDefaults.SHOW_ALBUM_NEXT_TO_ARTIST)
        assertTrue(AppDefaults.SHOW_ALBUM_IN_QUICK_PICKS)
        assertFalse(AppDefaults.DISABLE_HAPTICS)
        assertEquals(0, AppDefaults.HAPTIC_STRENGTH)
        assertEquals(0.35f, AppDefaults.HOME_DARKNESS, 1e-6f)
        assertEquals(0.72f, AppDefaults.SONGS_DARKNESS, 1e-6f)
        assertEquals(0.72f, AppDefaults.LIBRARY_DARKNESS, 1e-6f)
        assertEquals(0.39f, AppDefaults.MUSIC_DARKNESS, 1e-6f)
        assertEquals(0.35f, AppDefaults.LYRICS_DARKNESS, 1e-6f)
        assertEquals(3.0f, AppDefaults.STATUS_BAR_BLUR_INTENSITY, 1e-6f)
        assertEquals(24.0f, AppDefaults.HEADER_BLUR_INTENSITY, 1e-6f)
        assertEquals(16.0f, AppDefaults.MUSIC_BAR_BLUR_INTENSITY, 1e-6f)
        assertEquals(3.0f, AppDefaults.NAVBAR_BLUR_INTENSITY, 1e-6f)
        assertEquals(16.0f, AppDefaults.SHEET_BLUR_INTENSITY, 1e-6f)
        assertEquals(18.0f, AppDefaults.PLAYER_BLUR_INTENSITY, 1e-6f)
        assertEquals(20.0f, AppDefaults.LYRICS_BLUR_INTENSITY, 1e-6f)
        assertEquals(0.92f, AppDefaults.DEFAULT_DESKTOP_BACKGROUND_DARKNESS, 1e-6f)
        assertEquals(0.5f, AppDefaults.BG_BRIGHTNESS, 1e-6f)
        assertEquals(0.3f, AppDefaults.BG_OPACITY, 1e-6f)
        assertEquals(1.0f, AppDefaults.DESKTOP_UI_SCALE, 1e-6f)
        assertEquals(1.0f, AppDefaults.LYRICS_FONT_SCALE, 1e-6f)
        assertTrue(AppDefaults.KEEP_SCREEN_AWAKE)
        assertTrue(AppDefaults.FORCE_HIGH_REFRESH_RATE)
        assertTrue(AppDefaults.LIKE_CELEBRATION_ANIMATION)
        assertEquals("looper_mark.svg", AppDefaults.SELECTED_AVATAR_ASSET)
        assertFalse(AppDefaults.AVATAR_DYNAMIC_COLOR)
        assertFalse(AppDefaults.SHOW_PERFORMANCE_OPTIMIZER)
        assertTrue(AppDefaults.SHOW_HOME_ARTISTS)
        assertFalse(AppDefaults.SHOW_HOME_ALBUMS)
        assertTrue(AppDefaults.SHOW_HOME_GENRES)
        assertTrue(AppDefaults.SHOW_HOME_RECENT)
        assertTrue(AppDefaults.SHOW_HOME_PLAYLISTS)
        assertTrue(AppDefaults.ARTIST_GROUP_BY_ALBUM)
        assertTrue(AppDefaults.ENABLE_SLIDE_GESTURE)

        // Fonts
        assertTrue(AppDefaults.USE_NEW_FONT)
        assertEquals("DM Sans", AppDefaults.CUSTOM_FONT_FAMILY)
        assertEquals(400, AppDefaults.CUSTOM_FONT_WEIGHT)
        assertEquals(0, AppDefaults.CUSTOM_FONT_WEIGHT_DELTA)
        assertEquals(-2.0f, AppDefaults.LETTER_SPACING_PERCENT, 1e-6f)
        assertTrue(AppDefaults.USE_NEW_FONT_LYRICS)
        assertNull(AppDefaults.CUSTOM_FONT_FAMILY_LYRICS)
        assertEquals("Normal", AppDefaults.CUSTOM_FONT_WEIGHT_LYRICS)
        assertEquals(0, AppDefaults.CUSTOM_FONT_WEIGHT_LYRICS_DELTA)
        assertEquals(0, AppDefaults.ACTIVE_LYRICS_FONT_WEIGHT_DELTA)
        assertEquals(0, AppDefaults.LYRICS_WEIGHT_OVERRIDE)
        assertFalse(AppDefaults.LYRICS_ITALIC)
        assertEquals(1.0f, AppDefaults.LYRICS_LINE_SPACING, 1e-6f)
        assertEquals("auto", AppDefaults.LYRICS_TEXT_CASE)

        // Lyrics
        assertFalse(AppDefaults.DYNAMIC_LYRICS)
        assertTrue(AppDefaults.BLURRED_ARTWORK_FOR_LYRICS)
        assertTrue(AppDefaults.DYNAMIC_COLOR_ACTIVE_LYRICS)
        assertEquals(0.7f, AppDefaults.ACTIVE_LYRICS_INTENSITY, 1e-6f)
        assertEquals(0.35f, AppDefaults.DEFAULT_INACTIVE_LYRICS_OPACITY, 1e-6f)
        assertFalse(AppDefaults.LYRICS_NO_LINE_GROUPING)
        assertFalse(AppDefaults.SHOW_LYRICS_TRANSLATION)
        assertFalse(AppDefaults.SHOW_LYRICS_ROMANIZATION)
        assertFalse(AppDefaults.LYRICS_OWN_BACKGROUND)
        assertTrue(AppDefaults.ENABLE_LYRICS_GRADIENT)
        assertTrue(AppDefaults.AMBIENT_COLOR_BACKGROUND)
        assertEquals("auto", AppDefaults.LYRICS_ALIGNMENT)
        assertTrue(AppDefaults.DYNAMIC_ACCENT_COLOR)
        assertEquals("char", AppDefaults.LYRICS_SYNC_STYLE)
        assertEquals("classic", AppDefaults.LYRICS_STYLE)
        assertEquals(200, AppDefaults.DEFAULT_LYRICS_OFFSET_MS)
        assertEquals("lrc.red", AppDefaults.DEFAULT_LYRICS_PROVIDER)
        assertTrue(AppDefaults.AUTO_LYRICS_FALLBACK)
        assertFalse(AppDefaults.LYRICS_GESTURE_TUTORIAL_SEEN)

        // Progress Bar Style
        assertEquals(6.0f, AppDefaults.PROGRESS_BAR_THICKNESS, 1e-6f)
        assertEquals(4.0f, AppDefaults.PROGRESS_WAVE_HEIGHT, 1e-6f)
        assertEquals(45.0f, AppDefaults.PROGRESS_WAVE_LENGTH, 1e-6f)
        assertEquals(0.05f, AppDefaults.PROGRESS_WAVE_SPEED, 1e-6f)
        assertEquals(0, AppDefaults.PROGRESS_THUMB_STYLE)
        assertEquals(6.0f, AppDefaults.PROGRESS_THUMB_WIDTH, 1e-6f)
        assertEquals(16.0f, AppDefaults.PROGRESS_THUMB_HEIGHT, 1e-6f)
        assertEquals(7.25f, AppDefaults.PROGRESS_THUMB_GAP, 1e-6f)
        assertEquals(0.23f, AppDefaults.PROGRESS_INACTIVE_OPACITY, 1e-6f)
        assertFalse(AppDefaults.PROGRESS_WAVE_FROM_START)
        assertFalse(AppDefaults.PROGRESS_FREEZE_WHEN_PAUSED)
        assertTrue(AppDefaults.PROGRESS_GROW_THUMB_ON_DRAG)
        assertFalse(AppDefaults.DISABLE_SQUIGGLE)
        assertFalse(AppDefaults.DISABLE_ANIMATED_DURATION)

        // Artwork Visualizer
        assertEquals(0, AppDefaults.ARTWORK_VISUALIZER_TYPE)
        assertEquals(1, AppDefaults.ARTWORK_VISUALIZER_INTENSITY)
        assertEquals(0, AppDefaults.ARTWORK_VISUALIZER_COLORS)
        assertEquals(150, AppDefaults.ARTWORK_VISUALIZER_SYNC_MS)

        // Quality Badge
        assertTrue(AppDefaults.SHOW_QUALITY_BADGE)
        assertEquals(0, AppDefaults.QUALITY_BADGE_LOOK)
        assertEquals(4, AppDefaults.QUALITY_BADGE_ICON)
        assertEquals(0, AppDefaults.QUALITY_BADGE_COLORS)
        assertEquals(2, AppDefaults.QUALITY_BADGE_SEPARATOR)
        assertEquals(1, AppDefaults.QUALITY_BADGE_SHAPE)
        assertEquals(0, AppDefaults.QUALITY_BADGE_LAYOUT)
        assertEquals(0x1f, AppDefaults.QUALITY_BADGE_FIELDS)

        // Online & Streaming
        assertTrue(AppDefaults.ENABLE_INTERNET)
        assertTrue(AppDefaults.DOWNLOAD_ARTWORK)
        assertFalse(AppDefaults.INCLUDE_SYSTEM_AND_MESSAGING_AUDIO)
        assertTrue(AppDefaults.ONLINE_ENABLED)
        assertFalse(AppDefaults.ONLINE_DISCLAIMER_ACCEPTED)
        assertEquals("high", AppDefaults.ONLINE_QUALITY_WIFI)
        assertEquals("normal", AppDefaults.ONLINE_QUALITY_MOBILE)
        assertTrue(AppDefaults.ONLINE_CACHE_PLAYED)
        assertTrue(AppDefaults.ONLINE_CACHE_PLAYED_ON_MOBILE)
        assertTrue(AppDefaults.ONLINE_PRELOAD)
        assertTrue(AppDefaults.ONLINE_PRELOAD_ON_MOBILE)
        assertEquals(5120, AppDefaults.ONLINE_CACHE_LIMIT_MB)
        assertTrue(AppDefaults.ONLINE_PREFER_LOCAL)
        assertEquals("high", AppDefaults.ONLINE_DOWNLOAD_QUALITY)

        // Crossmix
        assertFalse(AppDefaults.CROSSFADE_ENABLED)
        assertEquals(6.0f, AppDefaults.CROSSMIX_DURATION_SECONDS, 1e-6f)
        assertTrue(AppDefaults.CROSSMIX_SMART_TRANSITIONS)
        assertTrue(AppDefaults.CROSSMIX_BEAT_MIXING)

        // Animated Artwork
        assertEquals("always", AppDefaults.ANIMATED_ARTWORK_MODE)
        assertTrue(AppDefaults.ANIMATED_ARTWORK_IMMERSIVE_BACKGROUND)
        assertTrue(AppDefaults.ANIMATED_ARTWORK_ANIMATE_ALBUM_COVER)
        assertFalse(AppDefaults.ANIMATED_ARTWORK_AMBIENT_GLOW)
        assertEquals(300, AppDefaults.ANIMATED_ARTWORK_CACHE_LIMIT_MB)
    }

    @Test
    fun appSettingsStateDefaultsMatchDoc26() {
        val s = AppSettingsState()
        assertEquals(0L, s.id)
        assertTrue(s.darkTheme)
        assertFalse(s.enableDynamicTheming)
        assertTrue(s.dynamicAccentColor)
        assertTrue(s.saveDynamicColor)
        assertEquals(0xFFFFFFFF.toInt(), s.accentColor)
        assertEquals(0.3f, s.accentVibrancy, 1e-6f)
        assertEquals("DM Sans", s.customFontFamily)
        assertEquals(PlayerStyle.Immersive, s.playerStyle)
        assertEquals(LyricsStyle.Classic, s.lyricsStyle)
        assertEquals(LyricsSyncStyle.Char, s.lyricsSyncStyle)
        assertEquals(LyricLineTransition.Cube, s.playerLyricLineTransition)
        assertEquals(LyricsAlignment.Auto, s.lyricsAlignment)
        assertEquals(LyricsTextCase.Auto, s.lyricsTextCase)
        assertEquals(MusicBarStyle.Pill, s.musicBarStyle)
        assertEquals(NavbarStyle.Premium, s.navbarStyle)
        assertEquals(AnimatedArtworkMode.Always, s.animatedArtworkMode)
        assertEquals(AnimatedArtworkSource.AppleThenYoutube, s.animatedArtworkSource)
        assertEquals(OnlineQuality.High, s.onlineQualityWifi)
        assertEquals(OnlineQuality.Normal, s.onlineQualityMobile)
        assertEquals(OnlineQuality.High, s.onlineDownloadQuality)
        assertEquals(SourceQuality.Lossless, s.sourceQualityWifi)
        assertEquals(SourceQuality.High, s.sourceQualityMobile)
        assertEquals(SourceQuality.Lossless, s.sourceDownloadQuality)
        assertEquals(RepeatMode.Off, s.repeatMode)
        assertFalse(s.sortAscending)
        assertFalse(s.showLyricsTranslation)
        assertFalse(s.showLyricsRomanization)
        assertEquals(200, s.lyricsOffsetMs)
        assertEquals(0.92f, s.desktopBackgroundDarkness, 1e-6f)
        assertEquals(1.0f, s.desktopUiScale, 1e-6f)
        assertNull(s.pillMusicBarPref)
        assertNull(s.frostedMusicBarPref)
        assertNull(s.musicBarStylePref)
        assertNull(s.navbarStylePref)
        assertNull(s.pageHeaderBlurPref)
        assertFalse(s.homeRedesignV1)
        assertFalse(s.settingsV2)
        assertFalse(s.settingsV3)
        assertFalse(s.showPerformanceOptimizer)
        assertFalse(s.lyricsProviderWordSyncMigrated)
        assertFalse(s.lyricsOffsetPerSongMigrated)
        assertFalse(s.lyricsOffsetEarlierMigrated)
        assertFalse(s.stackSansDefaultMigrated)
        assertFalse(s.activeLyricsIntensityDefaultMigrated)
    }

    @Test
    fun missingKeysReturnDefaults() {
        val emptyState = SettingsRepository.mapPrefsToState(emptyPreferences())
        assertEquals(AppSettingsState(), emptyState)

        // NaN / Infinite values (e.g., from upgraded Isar rows) must fall back to defaults
        val nanPrefs = mutablePreferencesOf(
            SettingsRepository.Keys.ACTIVE_LYRICS_INTENSITY to Float.NaN,
            SettingsRepository.Keys.INACTIVE_LYRICS_OPACITY to Float.NaN,
            SettingsRepository.Keys.LETTER_SPACING_PERCENT to Float.NaN,
            SettingsRepository.Keys.LYRICS_FONT_SCALE to Float.NaN,
            SettingsRepository.Keys.UI_SCALE to Float.NaN,
            SettingsRepository.Keys.DESKTOP_UI_SCALE to Float.NaN,
            SettingsRepository.Keys.ACCENT_VIBRANCY to Float.NaN,
            SettingsRepository.Keys.PROGRESS_BAR_THICKNESS to Float.NaN,
            SettingsRepository.Keys.PROGRESS_WAVE_HEIGHT to Float.NaN,
            SettingsRepository.Keys.PROGRESS_WAVE_LENGTH to Float.NaN,
            SettingsRepository.Keys.PROGRESS_WAVE_SPEED to Float.NaN,
            SettingsRepository.Keys.PROGRESS_THUMB_WIDTH to Float.NaN,
            SettingsRepository.Keys.PROGRESS_THUMB_HEIGHT to Float.NaN,
            SettingsRepository.Keys.PROGRESS_THUMB_GAP to Float.NaN,
            SettingsRepository.Keys.PROGRESS_INACTIVE_OPACITY to Float.NaN,
            SettingsRepository.Keys.STATUS_BAR_BLUR_INTENSITY to Float.POSITIVE_INFINITY,
            SettingsRepository.Keys.HEADER_BLUR_INTENSITY to Float.NaN,
            SettingsRepository.Keys.MUSIC_BAR_BLUR_INTENSITY to Float.NaN,
            SettingsRepository.Keys.NAVBAR_BLUR_INTENSITY to Float.NaN,
            SettingsRepository.Keys.SHEET_BLUR_INTENSITY to Float.NaN,
            SettingsRepository.Keys.PLAYER_BLUR_INTENSITY to Float.NaN,
            SettingsRepository.Keys.LYRICS_BLUR_INTENSITY to Float.NEGATIVE_INFINITY,
            SettingsRepository.Keys.HOME_DARKNESS to Float.NaN,
            SettingsRepository.Keys.DESKTOP_BACKGROUND_DARKNESS to Float.NaN,
            SettingsRepository.Keys.VOLUME to Float.NaN,
            SettingsRepository.Keys.CROSSMIX_DURATION_SECONDS to Float.NaN,
        )

        val recovered = SettingsRepository.mapPrefsToState(nanPrefs)
        assertEquals(AppDefaults.ACTIVE_LYRICS_INTENSITY, recovered.activeLyricsIntensity, 1e-6f)
        assertEquals(AppDefaults.DEFAULT_INACTIVE_LYRICS_OPACITY, recovered.inactiveLyricsOpacity, 1e-6f)
        assertEquals(AppDefaults.LETTER_SPACING_PERCENT, recovered.letterSpacingPercent, 1e-6f)
        assertEquals(AppDefaults.LYRICS_FONT_SCALE, recovered.lyricsFontScale, 1e-6f)
        assertEquals(AppDefaults.UI_SCALE, recovered.uiScale, 1e-6f)
        assertEquals(AppDefaults.DESKTOP_UI_SCALE, recovered.desktopUiScale, 1e-6f)
        assertEquals(AppDefaults.DEFAULT_ACCENT_VIBRANCY, recovered.accentVibrancy, 1e-6f)
        assertEquals(AppDefaults.PROGRESS_BAR_THICKNESS, recovered.progressBarThickness, 1e-6f)
        assertEquals(AppDefaults.PROGRESS_WAVE_HEIGHT, recovered.progressWaveHeight, 1e-6f)
        assertEquals(AppDefaults.PROGRESS_WAVE_LENGTH, recovered.progressWaveLength, 1e-6f)
        assertEquals(AppDefaults.PROGRESS_WAVE_SPEED, recovered.progressWaveSpeed, 1e-6f)
        assertEquals(AppDefaults.PROGRESS_THUMB_WIDTH, recovered.progressThumbWidth, 1e-6f)
        assertEquals(AppDefaults.PROGRESS_THUMB_HEIGHT, recovered.progressThumbHeight, 1e-6f)
        assertEquals(AppDefaults.PROGRESS_THUMB_GAP, recovered.progressThumbGap, 1e-6f)
        assertEquals(AppDefaults.PROGRESS_INACTIVE_OPACITY, recovered.progressInactiveOpacity, 1e-6f)
        assertEquals(AppDefaults.STATUS_BAR_BLUR_INTENSITY, recovered.statusBarBlurIntensity, 1e-6f)
        assertEquals(AppDefaults.HEADER_BLUR_INTENSITY, recovered.headerBlurIntensity, 1e-6f)
        assertEquals(AppDefaults.MUSIC_BAR_BLUR_INTENSITY, recovered.musicBarBlurIntensity, 1e-6f)
        assertEquals(AppDefaults.NAVBAR_BLUR_INTENSITY, recovered.navbarBlurIntensity, 1e-6f)
        assertEquals(AppDefaults.SHEET_BLUR_INTENSITY, recovered.sheetBlurIntensity, 1e-6f)
        assertEquals(AppDefaults.PLAYER_BLUR_INTENSITY, recovered.playerBlurIntensity, 1e-6f)
        assertEquals(AppDefaults.LYRICS_BLUR_INTENSITY, recovered.lyricsBlurIntensity, 1e-6f)
        assertEquals(AppDefaults.HOME_DARKNESS, recovered.homeDarkness, 1e-6f)
        assertEquals(AppDefaults.DEFAULT_DESKTOP_BACKGROUND_DARKNESS, recovered.desktopBackgroundDarkness, 1e-6f)
        assertEquals(AppDefaults.VOLUME, recovered.volume, 1e-6f)
        assertEquals(AppDefaults.CROSSMIX_DURATION_SECONDS, recovered.crossmixDurationSeconds, 1e-6f)

        // Direct ProgressBarStyle NaN clamping + SheetBlur sigma helpers
        val nanBar = ProgressBarStyle(thickness = Float.NaN, waveHeight = Float.POSITIVE_INFINITY).clamped()
        assertEquals(AppDefaults.PROGRESS_BAR_THICKNESS, nanBar.thickness, 1e-6f)
        assertEquals(AppDefaults.PROGRESS_WAVE_HEIGHT, nanBar.waveHeight, 1e-6f)
        assertEquals(ProgressThumbStyle.Pill, nanBar.thumbStyle)

        val nanSigmaState = AppSettingsState(
            accentVibrancy = Float.NaN,
            statusBarBlurIntensity = Float.NaN,
            sheetBlurIntensity = Float.POSITIVE_INFINITY,
        )
        assertEquals(AppDefaults.ACCENT_VIBRANCY_BOOST, nanSigmaState.accentVibrancyValue, 1e-6f)
        assertEquals(AppDefaults.STATUS_BAR_BLUR_INTENSITY, nanSigmaState.statusBarBlurSigma, 1e-6f)
        assertEquals(AppDefaults.SHEET_BLUR_INTENSITY, nanSigmaState.sheetBlurSigma, 1e-6f)
    }

    @Test
    fun styleConfigsAndHomeOrderWorkAsExpected() {
        val badge = QualityBadgeStyle.fromIndices(
            look = -1,
            icon = -1,
            colors = -1,
            separator = -1,
            shape = -1,
            layout = -1,
            fields = 0,
        )
        assertEquals(QualityBadgeLook.Pill, badge.look)
        assertEquals(QualityBadgeIcon.Headphones, badge.icon)
        assertEquals(QualityBadgeColors.White, badge.colors)
        assertEquals(QualityBadgeSeparator.Bar, badge.separator)
        assertEquals(QualityBadgeShape.Rounded, badge.shape)
        assertEquals(QualityBadgeLayout.Details, badge.layout)
        assertEquals(AppDefaults.QUALITY_BADGE_FIELDS, badge.fields)
        assertTrue(badge.shows(QualityBadgeField.Tier))
        assertFalse(badge.shows(QualityBadgeField.Channels))

        val viz = ArtworkVisualizerStyle.fromIndices(type = 99, intensity = 99, colorMode = 99, syncMs = 9999)
        assertEquals(ArtworkVisualizerType.None, viz.type)
        assertEquals(ArtworkVisualizerIntensity.Normal, viz.intensity)
        assertEquals(ArtworkVisualizerColors.Artwork, viz.colorMode)
        assertEquals(ArtworkVisualizerColorMode.Artwork, viz.colorMode)
        assertEquals(ArtworkVisualizerStyle.MAX_SYNC_MS, viz.syncMs)

        val merged = HomeOrder.mergeHomeOrder(
            saved = listOf("quick_picks", "online_feed", "playlists", "songs"),
            draft = listOf("songs", "quick_picks"),
        )
        assertEquals(listOf("songs", "online_feed", "playlists", "quick_picks"), merged)

        val withIds = HomeOrder.withHomeRowIds(listOf("playlists", "songs"))
        assertEquals(
            listOf("quick_picks", "online_feed", "online_artists", "online_more", "playlists", "songs"),
            withIds,
        )
        assertEquals("Quick Picks", HomeOrder.homeRowInfo("quick_picks").title)
    }

    @Test
    fun visibilityRulesMatchDartDomain() {
        val defaultState = AppSettingsState()
        assertEquals(AppBackgroundMode.PureBlack, defaultState.appBackgroundMode)
        assertEquals(LyricsBgKind.ArtworkColors, defaultState.lyricsBgKind)
        assertFalse(defaultState.showImmersiveRow)
        assertTrue(defaultState.showImmersiveRow(PlayerStyle.Classic))
        assertFalse(defaultState.showSheetBlurSliders)
        assertTrue(defaultState.showLyricsBackgroundCard)

        val dynamicState = defaultState.copy(enableDynamicTheming = true, disableBlur = false)
        assertEquals(AppBackgroundMode.Blur, dynamicState.appBackgroundMode)
        assertTrue(dynamicState.showSheetBlurSliders)
        assertTrue(dynamicState.showTabDarkness)
    }
}
