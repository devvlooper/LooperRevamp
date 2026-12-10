package com.looper.music.data.settings

import com.looper.music.BuildConfig
import com.looper.music.core.defaults.AnimatedArtworkMode
import com.looper.music.core.defaults.AppBackgroundMode
import com.looper.music.core.defaults.AppBlurStyle
import com.looper.music.core.defaults.LyricsBgKind
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.defaults.PlayerStyle

/**
 * Pure Kotlin visibility predicates over [AppSettingsState] and build flavor flags.
 *
 * Shared by Settings category screens and [SettingsSearchIndex] so visibility rules
 * never drift between browsing and search.
 */
object SettingsVisibility {

    fun appBackgroundMode(settings: AppSettingsState): AppBackgroundMode = when {
        settings.enableDynamicTheming -> AppBackgroundMode.Blur
        settings.keepBackgroundGradient -> AppBackgroundMode.Gradient
        settings.darkTheme -> AppBackgroundMode.PureBlack
        else -> AppBackgroundMode.Dark
    }

    fun appBlurStyle(settings: AppSettingsState): AppBlurStyle =
        AppBlurStyle.fromId(settings.appBlurStylePref)

    fun playerBlurKind(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): AppBlurStyle =
        AppBlurStyle.fromIdNullable(settings.playerBlurStylePref) ?: AppBlurStyle.nativeFor(style)

    fun lyricsBgKind(settings: AppSettingsState): LyricsBgKind = when {
        settings.enableLyricsGradient && settings.ambientColorBackground -> LyricsBgKind.ArtworkColors
        settings.blurredArtworkForLyrics -> LyricsBgKind.BlurredArtwork
        settings.enableLyricsGradient -> LyricsBgKind.AccentGradient
        else -> LyricsBgKind.Plain
    }

    fun isClassicPlayer(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean = style.isClassic

    fun showAppBlurStyle(settings: AppSettingsState): Boolean =
        appBackgroundMode(settings) == AppBackgroundMode.Blur

    fun showAnimateBackgroundGradient(settings: AppSettingsState): Boolean =
        appBackgroundMode(settings) == AppBackgroundMode.Gradient

    fun showDynamicAccentColor(settings: AppSettingsState): Boolean =
        appBackgroundMode(settings) != AppBackgroundMode.Blur

    fun showAccentColorSwatches(settings: AppSettingsState): Boolean =
        showDynamicAccentColor(settings) && !settings.dynamicAccentColor

    fun showBackgroundDarknessSliders(settings: AppSettingsState): Boolean =
        settings.enableDynamicTheming || settings.keepBackgroundGradient

    fun musicBarShouldBlur(settings: AppSettingsState): Boolean =
        if (settings.enableDynamicTheming) !settings.disableBlur else settings.blurMusicBar

    fun navbarShouldBlur(settings: AppSettingsState): Boolean =
        if (settings.enableDynamicTheming) !settings.disableBlur else settings.blurNavbar

    fun sheetShouldBlur(settings: AppSettingsState): Boolean =
        if (settings.enableDynamicTheming) !settings.disableBlur else settings.alwaysBlurSheets

    fun pageHeaderShouldBlur(settings: AppSettingsState): Boolean =
        settings.pageHeaderBlur

    fun showMusicBarBlur(settings: AppSettingsState): Boolean =
        settings.musicBarStyle != MusicBarStyle.ArtGlow &&
            (!settings.enableDynamicTheming || !settings.disableBlur || settings.frostedMusicBar)

    fun showFrostedMusicBar(settings: AppSettingsState): Boolean =
        (settings.musicBarStyle == MusicBarStyle.Pill ||
            settings.musicBarStyle == MusicBarStyle.Sections) &&
            musicBarShouldBlur(settings)

    fun showNavbarBlur(settings: AppSettingsState): Boolean =
        settings.navbarStyle != NavbarStyle.Premium &&
            (!settings.enableDynamicTheming || !settings.disableBlur)

    fun showDisableBlur(settings: AppSettingsState): Boolean =
        settings.enableDynamicTheming

    fun showAlwaysBlurSheets(settings: AppSettingsState): Boolean =
        !settings.enableDynamicTheming

    fun showSheetBlurIntensity(settings: AppSettingsState): Boolean =
        sheetShouldBlur(settings)

    fun showHeaderBlurIntensity(settings: AppSettingsState): Boolean =
        pageHeaderShouldBlur(settings)

    fun showStatusBarBlurIntensity(settings: AppSettingsState): Boolean =
        settings.statusBarBlur

    fun showAlbumInQuickPicks(settings: AppSettingsState): Boolean =
        settings.showAlbumNextToArtist

    fun showFontFamilySelection(settings: AppSettingsState): Boolean =
        settings.useNewFont

    fun showClassicPlayerBackground(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean = isClassicPlayer(settings, style)

    fun showNonClassicPlayerBackground(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean = !isClassicPlayer(settings, style)

    fun showPlayerDynamicBackground(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean = isClassicPlayer(settings, style) &&
        !settings.enableDynamicTheming &&
        (settings.playerDynamicBackground || !settings.enablePlayerGradient)

    fun showPlayerBlurStyle(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean {
        if (style == PlayerStyle.Classic) {
            return settings.enableDynamicTheming || settings.playerDynamicBackground
        }
        if (!settings.playerStyleBlur || settings.cardBlackBackground) return false
        return style.isM3Expressive || !settings.cardAccentBackground
    }

    fun showPlayerGradient(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean = if (isClassicPlayer(settings, style)) {
        settings.enableDynamicTheming || !settings.playerDynamicBackground
    } else {
        !settings.cardBlackBackground && settings.cardAccentBackground
    }

    fun showAnimatePlayerGradient(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean = showPlayerGradient(settings, style) && settings.enablePlayerGradient

    fun showPlayerBlurIntensity(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
        ambientGlowActive: Boolean = showAnimatedArtworkSource(settings) && settings.ambientGlow,
    ): Boolean = (isClassicPlayer(settings, style) && ambientGlowActive) ||
        (showPlayerBlurStyle(settings, style) && playerBlurKind(settings, style) == AppBlurStyle.Classic)

    fun showMusicDarkness(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean {
        val classicBlur = showPlayerBlurStyle(settings, style) &&
            playerBlurKind(settings, style) == AppBlurStyle.Classic
        return if (isClassicPlayer(settings, style)) {
            if (settings.enableDynamicTheming || settings.playerDynamicBackground) {
                classicBlur
            } else {
                settings.enablePlayerGradient
            }
        } else {
            classicBlur || (!settings.cardBlackBackground && settings.cardAccentBackground && settings.enablePlayerGradient)
        }
    }

    fun showAnimatedArtworkSettings(settings: AppSettingsState): Boolean =
        BuildConfig.ENABLE_ONLINE_STREAMING && settings.onlineEnabled

    fun showAnimatedArtworkSource(settings: AppSettingsState): Boolean =
        showAnimatedArtworkSettings(settings) &&
            settings.animatedArtworkMode != AnimatedArtworkMode.Never

    fun showFullAccentColors(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean = !isClassicPlayer(settings, style) &&
        (settings.cardAccentColors || settings.playerStyleAccent)

    fun showM3StyledIcons(
        style: PlayerStyle,
    ): Boolean = style.isM3Expressive

    fun showPlayerLyricLine(
        style: PlayerStyle,
    ): Boolean = !style.isStudio

    fun showPlayerLyricLineTransition(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean = isClassicPlayer(settings, style) && settings.playerLyricLine

    fun showQualityBadgeStyle(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean = settings.showQualityBadge && !style.isStudio

    fun showArtShapeSize(
        style: PlayerStyle,
    ): Boolean = style.supportsArtScale

    fun showClassicLayoutSection(
        style: PlayerStyle,
    ): Boolean = style.isClassic

    fun showActiveLyricsColorRow(settings: AppSettingsState): Boolean =
        !settings.lyricsStyle.forcesActiveColor

    fun showActiveLyricsIntensity(settings: AppSettingsState): Boolean =
        showActiveLyricsColorRow(settings) && settings.dynamicColorActiveLyrics

    fun showLyricsFollowPlayerBackground(settings: AppSettingsState): Boolean =
        !settings.lyricsStyle.hasOwnBackground

    fun showLyricsOwnBackgroundControls(settings: AppSettingsState): Boolean =
        showLyricsFollowPlayerBackground(settings) && settings.lyricsOwnBackground

    fun showLyricsGradientAnimate(settings: AppSettingsState): Boolean {
        val kind = lyricsBgKind(settings)
        return showLyricsOwnBackgroundControls(settings) &&
            (kind == LyricsBgKind.AccentGradient || kind == LyricsBgKind.ArtworkColors)
    }

    fun showLyricsBlurIntensity(settings: AppSettingsState): Boolean =
        showLyricsOwnBackgroundControls(settings) &&
            lyricsBgKind(settings) == LyricsBgKind.BlurredArtwork

    fun showLyricsDarkness(settings: AppSettingsState): Boolean =
        showLyricsOwnBackgroundControls(settings) &&
            lyricsBgKind(settings) != LyricsBgKind.Plain

    fun showAudioFocusSubOptions(settings: AppSettingsState): Boolean =
        settings.audioFocus

    fun showResumeOnStartEnabled(settings: AppSettingsState): Boolean =
        settings.persistQueue

    fun showFadeDuration(settings: AppSettingsState): Boolean =
        settings.fadePlayPauseStop

    fun showCrossfadeOptions(settings: AppSettingsState): Boolean =
        settings.crossfadeEnabled

    fun showOnlineCategory(): Boolean =
        BuildConfig.ENABLE_ONLINE_STREAMING

    fun showOnlineSubOptions(settings: AppSettingsState): Boolean =
        BuildConfig.ENABLE_ONLINE_STREAMING && settings.onlineEnabled

    fun showOnlinePreloadOnMobile(settings: AppSettingsState): Boolean =
        showOnlineSubOptions(settings) && settings.onlinePreload

    fun showOnlineCachePlayedOnMobile(settings: AppSettingsState): Boolean =
        showOnlineSubOptions(settings) && settings.onlineCachePlayed

    fun showHapticStrength(settings: AppSettingsState): Boolean =
        !settings.disableHaptics

    fun showUpdatesTile(): Boolean =
        BuildConfig.IS_GITHUB_FLAVOR

    fun showImmersiveRow(
        settings: AppSettingsState,
        style: PlayerStyle = settings.playerStyle,
    ): Boolean = isClassicPlayer(settings, style)

    fun validBlur(value: Float, fallback: Float): Float =
        if (value.isNaN() || value.isInfinite()) fallback else value
}

val AppSettingsState.appBackgroundMode: AppBackgroundMode
    get() = SettingsVisibility.appBackgroundMode(this)

val AppSettingsState.appBlurStyle: AppBlurStyle
    get() = SettingsVisibility.appBlurStyle(this)

fun AppSettingsState.playerBlurKind(style: PlayerStyle = playerStyle): AppBlurStyle =
    SettingsVisibility.playerBlurKind(this, style)

val AppSettingsState.lyricsBgKind: LyricsBgKind
    get() = SettingsVisibility.lyricsBgKind(this)

fun AppSettingsState.isClassicPlayer(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.isClassicPlayer(this, style)

val AppSettingsState.showAppBlurStyle: Boolean
    get() = SettingsVisibility.showAppBlurStyle(this)

val AppSettingsState.showAnimateBackgroundGradient: Boolean
    get() = SettingsVisibility.showAnimateBackgroundGradient(this)

val AppSettingsState.showDynamicAccentColor: Boolean
    get() = SettingsVisibility.showDynamicAccentColor(this)

val AppSettingsState.showAccentColorSwatches: Boolean
    get() = SettingsVisibility.showAccentColorSwatches(this)

val AppSettingsState.showBackgroundDarknessSliders: Boolean
    get() = SettingsVisibility.showBackgroundDarknessSliders(this)

val AppSettingsState.showMusicBarBlur: Boolean
    get() = SettingsVisibility.showMusicBarBlur(this)

val AppSettingsState.showFrostedMusicBar: Boolean
    get() = SettingsVisibility.showFrostedMusicBar(this)

val AppSettingsState.showNavbarBlur: Boolean
    get() = SettingsVisibility.showNavbarBlur(this)

val AppSettingsState.showDisableBlur: Boolean
    get() = SettingsVisibility.showDisableBlur(this)

val AppSettingsState.showAlwaysBlurSheets: Boolean
    get() = SettingsVisibility.showAlwaysBlurSheets(this)

val AppSettingsState.sheetShouldBlur: Boolean
    get() = SettingsVisibility.sheetShouldBlur(this)

val AppSettingsState.musicBarShouldBlur: Boolean
    get() = SettingsVisibility.musicBarShouldBlur(this)

val AppSettingsState.navbarShouldBlur: Boolean
    get() = SettingsVisibility.navbarShouldBlur(this)

val AppSettingsState.pageHeaderShouldBlur: Boolean
    get() = SettingsVisibility.pageHeaderShouldBlur(this)

val AppSettingsState.showSheetBlurIntensity: Boolean
    get() = SettingsVisibility.showSheetBlurIntensity(this)

val AppSettingsState.showHeaderBlurIntensity: Boolean
    get() = SettingsVisibility.showHeaderBlurIntensity(this)

val AppSettingsState.showStatusBarBlurIntensity: Boolean
    get() = SettingsVisibility.showStatusBarBlurIntensity(this)

val AppSettingsState.showAlbumInQuickPicks: Boolean
    get() = SettingsVisibility.showAlbumInQuickPicks(this)

val AppSettingsState.showFontFamilySelection: Boolean
    get() = SettingsVisibility.showFontFamilySelection(this)

val AppSettingsState.showClassicPlayerBackground: Boolean
    get() = SettingsVisibility.showClassicPlayerBackground(this)

fun AppSettingsState.showClassicPlayerBackground(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showClassicPlayerBackground(this, style)

val AppSettingsState.showNonClassicPlayerBackground: Boolean
    get() = SettingsVisibility.showNonClassicPlayerBackground(this)

fun AppSettingsState.showNonClassicPlayerBackground(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showNonClassicPlayerBackground(this, style)

fun AppSettingsState.showPlayerDynamicBackground(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showPlayerDynamicBackground(this, style)

fun AppSettingsState.showPlayerBlurStyle(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showPlayerBlurStyle(this, style)

fun AppSettingsState.showPlayerGradient(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showPlayerGradient(this, style)

val AppSettingsState.showAnimatePlayerGradient: Boolean
    get() = SettingsVisibility.showAnimatePlayerGradient(this)

fun AppSettingsState.showAnimatePlayerGradient(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showAnimatePlayerGradient(this, style)

val AppSettingsState.showPlayerBlurIntensity: Boolean
    get() = SettingsVisibility.showPlayerBlurIntensity(this)

fun AppSettingsState.showPlayerBlurIntensity(
    style: PlayerStyle = playerStyle,
    ambientGlowActive: Boolean = showAnimatedArtworkSource && ambientGlow,
): Boolean = SettingsVisibility.showPlayerBlurIntensity(this, style, ambientGlowActive)

val AppSettingsState.showMusicDarkness: Boolean
    get() = SettingsVisibility.showMusicDarkness(this)

fun AppSettingsState.showMusicDarkness(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showMusicDarkness(this, style)

val AppSettingsState.showAnimatedArtworkSettings: Boolean
    get() = SettingsVisibility.showAnimatedArtworkSettings(this)

val AppSettingsState.showAnimatedArtworkSource: Boolean
    get() = SettingsVisibility.showAnimatedArtworkSource(this)

val AppSettingsState.showFullAccentColors: Boolean
    get() = SettingsVisibility.showFullAccentColors(this)

fun AppSettingsState.showFullAccentColors(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showFullAccentColors(this, style)

val AppSettingsState.showM3StyledIcons: Boolean
    get() = SettingsVisibility.showM3StyledIcons(playerStyle)

fun AppSettingsState.showM3StyledIcons(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showM3StyledIcons(style)

val AppSettingsState.showPlayerLyricLine: Boolean
    get() = SettingsVisibility.showPlayerLyricLine(playerStyle)

fun AppSettingsState.showPlayerLyricLine(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showPlayerLyricLine(style)

val AppSettingsState.showPlayerLyricLineTransition: Boolean
    get() = SettingsVisibility.showPlayerLyricLineTransition(this)

fun AppSettingsState.showPlayerLyricLineTransition(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showPlayerLyricLineTransition(this, style)

fun AppSettingsState.showQualityBadgeStyle(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showQualityBadgeStyle(this, style)

val AppSettingsState.showArtShapeSize: Boolean
    get() = SettingsVisibility.showArtShapeSize(playerStyle)

fun AppSettingsState.showArtShapeSize(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showArtShapeSize(style)

val AppSettingsState.showClassicLayoutSection: Boolean
    get() = SettingsVisibility.showClassicLayoutSection(playerStyle)

fun AppSettingsState.showClassicLayoutSection(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showClassicLayoutSection(style)

val AppSettingsState.showActiveLyricsColorRow: Boolean
    get() = SettingsVisibility.showActiveLyricsColorRow(this)

val AppSettingsState.showActiveLyricsIntensity: Boolean
    get() = SettingsVisibility.showActiveLyricsIntensity(this)

val AppSettingsState.showLyricsFollowPlayerBackground: Boolean
    get() = SettingsVisibility.showLyricsFollowPlayerBackground(this)

val AppSettingsState.showLyricsOwnBackgroundControls: Boolean
    get() = SettingsVisibility.showLyricsOwnBackgroundControls(this)

val AppSettingsState.showLyricsGradientAnimate: Boolean
    get() = SettingsVisibility.showLyricsGradientAnimate(this)

val AppSettingsState.showLyricsBlurIntensity: Boolean
    get() = SettingsVisibility.showLyricsBlurIntensity(this)

val AppSettingsState.showLyricsDarkness: Boolean
    get() = SettingsVisibility.showLyricsDarkness(this)

val AppSettingsState.showAudioFocusSubOptions: Boolean
    get() = SettingsVisibility.showAudioFocusSubOptions(this)

val AppSettingsState.showResumeOnStartEnabled: Boolean
    get() = SettingsVisibility.showResumeOnStartEnabled(this)

val AppSettingsState.showFadeDuration: Boolean
    get() = SettingsVisibility.showFadeDuration(this)

val AppSettingsState.showCrossfadeOptions: Boolean
    get() = SettingsVisibility.showCrossfadeOptions(this)

val AppSettingsState.showOnlineCategory: Boolean
    get() = SettingsVisibility.showOnlineCategory()

val AppSettingsState.showOnlineSubOptions: Boolean
    get() = SettingsVisibility.showOnlineSubOptions(this)

val AppSettingsState.showOnlinePreloadOnMobile: Boolean
    get() = SettingsVisibility.showOnlinePreloadOnMobile(this)

val AppSettingsState.showOnlineCachePlayedOnMobile: Boolean
    get() = SettingsVisibility.showOnlineCachePlayedOnMobile(this)

val AppSettingsState.showHapticStrength: Boolean
    get() = SettingsVisibility.showHapticStrength(this)

val AppSettingsState.showUpdatesTile: Boolean
    get() = SettingsVisibility.showUpdatesTile()

val AppSettingsState.showImmersiveRow: Boolean
    get() = SettingsVisibility.showImmersiveRow(this)

fun AppSettingsState.showImmersiveRow(style: PlayerStyle = playerStyle): Boolean =
    SettingsVisibility.showImmersiveRow(this, style)

// Dart-aligned visibility aliases
val AppSettingsState.showSheetBlurSliders: Boolean
    get() = showSheetBlurIntensity

val AppSettingsState.showStatusBarBlurSlider: Boolean
    get() = showStatusBarBlurIntensity

val AppSettingsState.showHeaderBlurSlider: Boolean
    get() = showHeaderBlurIntensity

val AppSettingsState.showTabDarkness: Boolean
    get() = showBackgroundDarknessSliders

fun AppSettingsState.showPlayerBlur(
    style: PlayerStyle = playerStyle,
    ambientGlowActive: Boolean = showAnimatedArtworkSource && ambientGlow,
): Boolean = showPlayerBlurIntensity(style, ambientGlowActive)

val AppSettingsState.showLyricsBackgroundCard: Boolean
    get() = showLyricsFollowPlayerBackground

val AppSettingsState.showLyricsBlurSlider: Boolean
    get() = showLyricsBlurIntensity

// SheetBlur sigma helpers (from settings_notifier.dart SheetBlur extension)
val AppSettingsState.statusBarBlurSigma: Float
    get() = SettingsVisibility.validBlur(
        statusBarBlurIntensity,
        com.looper.music.core.defaults.AppDefaults.STATUS_BAR_BLUR_INTENSITY,
    ).coerceIn(0f, 20f)

val AppSettingsState.headerBlurSigma: Float
    get() = SettingsVisibility.validBlur(
        headerBlurIntensity,
        com.looper.music.core.defaults.AppDefaults.HEADER_BLUR_INTENSITY,
    ).coerceIn(0f, 40f)

val AppSettingsState.musicBarBlurSigma: Float
    get() = SettingsVisibility.validBlur(
        musicBarBlurIntensity,
        com.looper.music.core.defaults.AppDefaults.MUSIC_BAR_BLUR_INTENSITY,
    ).coerceIn(0f, 32f)

val AppSettingsState.navbarBlurSigma: Float
    get() = SettingsVisibility.validBlur(
        navbarBlurIntensity,
        com.looper.music.core.defaults.AppDefaults.NAVBAR_BLUR_INTENSITY,
    ).coerceIn(0f, 32f)

val AppSettingsState.sheetBlurSigma: Float
    get() = SettingsVisibility.validBlur(
        sheetBlurIntensity,
        com.looper.music.core.defaults.AppDefaults.SHEET_BLUR_INTENSITY,
    ).coerceIn(0f, 32f)

val AppSettingsState.playerBlurSigma: Float
    get() = SettingsVisibility.validBlur(
        playerBlurIntensity,
        com.looper.music.core.defaults.AppDefaults.PLAYER_BLUR_INTENSITY,
    ).coerceIn(0f, 40f)

val AppSettingsState.lyricsBlurSigma: Float
    get() = SettingsVisibility.validBlur(
        lyricsBlurIntensity,
        com.looper.music.core.defaults.AppDefaults.LYRICS_BLUR_INTENSITY,
    ).coerceIn(0f, 40f)
