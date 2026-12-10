package com.looper.music.ui.shell

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.looper.music.core.defaults.AppDefaults
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.defaults.NavbarStyle

const val kNavbarBlurIntensity: Float = AppDefaults.NAVBAR_BLUR_INTENSITY

fun supportsPlatformBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun isCompactShellHeight(): Boolean {
    return LocalConfiguration.current.screenHeightDp < 640
}

fun navbarHeight(style: NavbarStyle, compact: Boolean): Dp = when (style) {
    NavbarStyle.Premium -> if (compact) 52.dp else 76.dp
    NavbarStyle.Classic -> if (compact) 66.dp else 90.dp
    NavbarStyle.Capsule -> if (compact) 76.dp else 92.dp
    NavbarStyle.Minimal -> if (compact) 60.dp else 82.dp
    NavbarStyle.Dock -> if (compact) 78.dp else 107.dp
}

fun musicBarHeight(style: MusicBarStyle, compact: Boolean): Dp = when (style) {
    MusicBarStyle.Bare -> if (compact) 48.dp else 56.dp
    else -> if (compact) 56.dp else 66.dp
}

fun navbarShouldBlur(style: NavbarStyle, blurEnabled: Boolean): Boolean =
    blurEnabled && style != NavbarStyle.Premium

fun shellBottomScrimHeight(
    navbarStyle: NavbarStyle,
    musicBarStyle: MusicBarStyle,
    compact: Boolean,
): Dp {
    if (navbarStyle == NavbarStyle.Classic) return 180.dp
    val navH = navbarHeight(navbarStyle, compact)
    val barH = musicBarHeight(musicBarStyle, compact)
    return if (musicBarStyle == MusicBarStyle.Bare) {
        navH + 90.dp
    } else {
        navH + 4.dp + (barH / 2f) + 8.dp
    }
}
