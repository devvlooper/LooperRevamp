package com.looper.music.core.theme

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.svg.SvgDecoder

/**
 * Shared Coil [ImageLoader] singleton supporting SVG decoding and OkHttp network image loading.
 */
object LooperImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        instance?.let { return it }
        return synchronized(this) {
            instance ?: ImageLoader.Builder(context.applicationContext)
                .components {
                    add(SvgDecoder.Factory())
                }
                .build()
                .also { instance = it }
        }
    }
}

/**
 * Registry mapping every bundled SVG icon under `app/src/main/assets/icons/`
 * plus active-tab variants and standard icon sizes.
 */
object AppIcons {
    private const val ANDROID_BASE = "icons/android/"
    private const val APP_BASE = "icons/app/"
    private const val LAUNCHER_BASE = "icons/launcher/"
    private const val LIBRARY_BASE = "icons/library/"
    private const val PLAYER_STYLES_BASE = "icons/player_styles/"
    private const val SETTINGS_BASE = "icons/settings/"
    private const val SOCIAL_BASE = "icons/social/"

    fun assetUri(assetPath: String): String =
        if (assetPath.startsWith("file:///android_asset/")) {
            assetPath
        } else {
            "file:///android_asset/$assetPath"
        }

    // Tab icons (`assets/icons/android/`)
    const val home = "${ANDROID_BASE}home.svg"
    const val songs = "${ANDROID_BASE}songs.svg"
    const val library = "${ANDROID_BASE}library.svg"
    const val search = "${ANDROID_BASE}search.svg"
    const val settings = "${ANDROID_BASE}settings.svg"

    /** Filled/selected variant of a tab icon (`home.svg` -> `home_active.svg`). */
    fun active(tabIcon: String): String = tabIcon.replace(".svg", "_active.svg")

    // Playback controls (`assets/icons/android/`)
    const val play = "${ANDROID_BASE}play.svg"
    const val pause = "${ANDROID_BASE}pause.svg"
    const val next = "${ANDROID_BASE}next.svg"
    const val miniNext = "${ANDROID_BASE}mini_next.svg"
    const val prev = "${ANDROID_BASE}previous.svg"
    const val previous = "${ANDROID_BASE}previous.svg"
    const val shuffle = "${ANDROID_BASE}shuffle.svg"
    const val shuffleHome = "${ANDROID_BASE}shuffle_home.svg"
    const val repeat = "${ANDROID_BASE}repeat_off.svg"
    const val repeatOff = "${ANDROID_BASE}repeat_off.svg"
    const val repeatAll = "${ANDROID_BASE}repeat_all.svg"
    const val repeatOne = "${ANDROID_BASE}repeat_one.svg"
    const val queue = "${ANDROID_BASE}queue.svg"
    const val lyrics = "${ANDROID_BASE}lyrics.svg"

    // Common actions (`assets/icons/android/`)
    const val heart = "${ANDROID_BASE}heart.svg"
    const val like = heart
    const val unlike = heart
    const val more = "${ANDROID_BASE}more.svg"
    const val back = "${ANDROID_BASE}back.svg"
    const val close = "${ANDROID_BASE}close.svg"

    // App feature icons (`assets/icons/app/`)
    const val appCoffee = "${APP_BASE}coffee.svg"
    const val appDownload = "${APP_BASE}download.svg"
    const val appEqualizer = "${APP_BASE}equalizer.svg"
    const val appInfo = "${APP_BASE}info.svg"
    const val appNotification = "${APP_BASE}notification.svg"
    const val appStream = "${APP_BASE}stream.svg"
    const val supportMascotBody = "${APP_BASE}support_mascot_body.svg"
    const val supportMascotEyes = "${APP_BASE}support_mascot_eyes.svg"

    // Library icons (`assets/icons/library/`)
    const val libraryMic = "${LIBRARY_BASE}mic.svg"
    const val libraryPlaylist = "${LIBRARY_BASE}playlist.svg"
    const val libraryRecent = "${LIBRARY_BASE}recent.svg"
    const val libraryStar = "${LIBRARY_BASE}star.svg"

    // Player style icons (`assets/icons/player_styles/`)
    const val playerChevronButton = "${PLAYER_STYLES_BASE}chevron_button.svg"
    const val playerCloseButton = "${PLAYER_STYLES_BASE}close_button.svg"
    const val menuDelete = "${PLAYER_STYLES_BASE}menu_delete.svg"
    const val menuDownload = "${PLAYER_STYLES_BASE}menu_download.svg"
    const val menuEdit = "${PLAYER_STYLES_BASE}menu_edit.svg"
    const val menuEq = "${PLAYER_STYLES_BASE}menu_eq.svg"
    const val menuInfo = "${PLAYER_STYLES_BASE}menu_info.svg"
    const val menuLyrics = "${PLAYER_STYLES_BASE}menu_lyrics.svg"
    const val menuMore = "${PLAYER_STYLES_BASE}menu_more.svg"
    const val menuPlaylist = "${PLAYER_STYLES_BASE}menu_playlist.svg"
    const val menuQueue = "${PLAYER_STYLES_BASE}menu_queue.svg"
    const val menuShare = "${PLAYER_STYLES_BASE}menu_share.svg"
    const val menuSleep = "${PLAYER_STYLES_BASE}menu_sleep.svg"
    const val styleNext = "${PLAYER_STYLES_BASE}next.svg"
    const val stylePause = "${PLAYER_STYLES_BASE}pause.svg"
    const val pillMore = "${PLAYER_STYLES_BASE}pill_more.svg"
    const val pillQueue = "${PLAYER_STYLES_BASE}pill_queue.svg"
    const val pillQuote = "${PLAYER_STYLES_BASE}pill_quote.svg"
    const val stylePlay = "${PLAYER_STYLES_BASE}play.svg"
    const val queueButton = "${PLAYER_STYLES_BASE}queue_button.svg"
    const val styleRepeat = "${PLAYER_STYLES_BASE}repeat.svg"
    const val styleShuffle = "${PLAYER_STYLES_BASE}shuffle.svg"
    const val styleStar = "${PLAYER_STYLES_BASE}star.svg"
    const val studioChevron = "${PLAYER_STYLES_BASE}studio_chevron.svg"
    const val studioFullscreen = "${PLAYER_STYLES_BASE}studio_fullscreen.svg"
    const val studioMore = "${PLAYER_STYLES_BASE}studio_more.svg"
    const val studioNext = "${PLAYER_STYLES_BASE}studio_next.svg"
    const val studioPause = "${PLAYER_STYLES_BASE}studio_pause.svg"
    const val studioPlay = "${PLAYER_STYLES_BASE}studio_play.svg"
    const val studioPrev = "${PLAYER_STYLES_BASE}studio_prev.svg"
    const val studioQueue = "${PLAYER_STYLES_BASE}studio_queue.svg"
    const val studioQuote = "${PLAYER_STYLES_BASE}studio_quote.svg"
    const val studioStar = "${PLAYER_STYLES_BASE}studio_star.svg"
    const val studioVolHi = "${PLAYER_STYLES_BASE}studio_vol_hi.svg"
    const val studioVolLo = "${PLAYER_STYLES_BASE}studio_vol_lo.svg"
    const val studioVolSpk = "${PLAYER_STYLES_BASE}studio_vol_spk.svg"
    const val studioVolW1 = "${PLAYER_STYLES_BASE}studio_vol_w1.svg"
    const val studioVolW2 = "${PLAYER_STYLES_BASE}studio_vol_w2.svg"
    const val studioVolW3 = "${PLAYER_STYLES_BASE}studio_vol_w3.svg"
    const val vistaMore = "${PLAYER_STYLES_BASE}vista_more.svg"
    const val vistaNext = "${PLAYER_STYLES_BASE}vista_next.svg"
    const val vistaPause = "${PLAYER_STYLES_BASE}vista_pause.svg"
    const val vistaPrev = "${PLAYER_STYLES_BASE}vista_prev.svg"
    const val vistaQueue = "${PLAYER_STYLES_BASE}vista_queue.svg"
    const val vistaQuote = "${PLAYER_STYLES_BASE}vista_quote.svg"
    const val vistaStar = "${PLAYER_STYLES_BASE}vista_star.svg"

    // Settings icons (`assets/icons/settings/`)
    const val settingsArrow = "${SETTINGS_BASE}arrow.svg"
    const val settingsBackButton = "${SETTINGS_BASE}back_button.svg"
    const val settingsCheck = "${SETTINGS_BASE}check.svg"
    const val settingsChevron = "${SETTINGS_BASE}chevron.svg"
    const val settingsEdit = "${SETTINGS_BASE}edit.svg"
    const val settingsForward = "${SETTINGS_BASE}forward.svg"
    const val settingsGear = "${SETTINGS_BASE}gear.svg"
    const val settingsGesture = "${SETTINGS_BASE}gesture.svg"
    const val settingsHeaderGear = "${SETTINGS_BASE}header_gear.svg"
    const val settingsInfo = "${SETTINGS_BASE}info.svg"
    const val settingsMusicManage = "${SETTINGS_BASE}music_manage.svg"
    const val settingsPalette = "${SETTINGS_BASE}palette.svg"
    const val settingsSearch = "${SETTINGS_BASE}search.svg"
    const val settingsUserCircle = "${SETTINGS_BASE}user_circle.svg"

    // Social icons (`assets/icons/social/`)
    const val socialGithub = "${SOCIAL_BASE}github.svg"
    const val socialTelegram = "${SOCIAL_BASE}telegram.svg"

    // Launcher icon previews (`assets/icons/launcher/`)
    const val launcherDefaultPng = "${LAUNCHER_BASE}default.png"
    const val launcherDarkHeadphones = "${LAUNCHER_BASE}dark_headphones.svg"
    const val launcherDarkPeek = "${LAUNCHER_BASE}dark_peek.svg"
    const val launcherDarkPlay = "${LAUNCHER_BASE}dark_play.svg"
    const val launcherLightPlay = "${LAUNCHER_BASE}light_play.svg"
    const val launcherLimeHeadphones = "${LAUNCHER_BASE}lime_headphones.svg"
    const val launcherLimePeek = "${LAUNCHER_BASE}lime_peek.svg"
    const val launcherLimePlay = "${LAUNCHER_BASE}lime_play.svg"
    const val launcherRedHeadphones = "${LAUNCHER_BASE}red_headphones.svg"
    const val launcherRedPeek = "${LAUNCHER_BASE}red_peek.svg"
    const val launcherRedPlay = "${LAUNCHER_BASE}red_play.svg"
    const val launcherWhiteHeadphones = "${LAUNCHER_BASE}white_headphones.svg"
    const val launcherWhitePeek = "${LAUNCHER_BASE}white_peek.svg"

    val launcherIcons: Map<String, String> = mapOf(
        "default" to launcherDefaultPng,
        "dark_headphones" to launcherDarkHeadphones,
        "dark_peek" to launcherDarkPeek,
        "dark_play" to launcherDarkPlay,
        "light_play" to launcherLightPlay,
        "lime_headphones" to launcherLimeHeadphones,
        "lime_peek" to launcherLimePeek,
        "lime_play" to launcherLimePlay,
        "red_headphones" to launcherRedHeadphones,
        "red_peek" to launcherRedPeek,
        "red_play" to launcherRedPlay,
        "white_headphones" to launcherWhiteHeadphones,
        "white_peek" to launcherWhitePeek,
    )

    fun launcherAsset(iconId: String): String =
        launcherIcons[iconId] ?: launcherDefaultPng

    // Standard icon sizes
    val sizeTiny: Dp = 14.dp
    val sizeSmall: Dp = 18.dp
    val sizeLarge: Dp = 28.dp

    val navbarIcon: Dp = 19.dp
    val miniPlayerIcon: Dp = 20.dp
    val expandedPlayerMainControl: Dp = 28.dp
    val expandedPlayerSecondaryControl: Dp = 16.dp
    val moreButtonSize: Dp = 24.dp
    val expandedPlayerPlayPauseIcon: Dp = 28.dp
    val sidebarIcon: Dp = 17.dp
    val headerIcon: Dp = 12.dp
}

/**
 * Renders an SVG (or raster) icon from `assets/` using Coil's shared [LooperImageLoader].
 */
@Composable
fun LooperSvgIcon(
    assetPath: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = AppIcons.miniPlayerIcon,
    tint: Color? = Color.White,
    contentScale: ContentScale = ContentScale.Fit,
) {
    val context = LocalContext.current
    AsyncImage(
        model = AppIcons.assetUri(assetPath),
        contentDescription = contentDescription,
        imageLoader = LooperImageLoader.get(context),
        colorFilter = tint?.let { ColorFilter.tint(it) },
        contentScale = contentScale,
        modifier = modifier.size(size),
    )
}

@Composable
fun LooperAssetIcon(
    assetPath: String,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    size: Dp = AppIcons.miniPlayerIcon,
    tint: Color? = Color.White,
    contentScale: ContentScale = ContentScale.Fit,
) = LooperSvgIcon(
    assetPath = assetPath,
    contentDescription = contentDescription,
    modifier = modifier,
    size = size,
    tint = tint,
    contentScale = contentScale,
)
