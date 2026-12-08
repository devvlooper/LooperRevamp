package com.looper.music.ui.screens

import androidx.compose.runtime.Composable
import com.looper.music.core.defaults.LyricsStyle
import com.looper.music.core.defaults.PlayerStyle
import com.looper.music.core.services.GithubReleaseInfo
import com.looper.music.data.settings.AppSettingsState
import com.looper.music.platform.AudioSystemInfo
import com.looper.music.ui.screens.settings.SettingsRootScreen

@Suppress("UNUSED_PARAMETER")
@Composable
fun SettingsScreen(
    settings: AppSettingsState,
    audioSystemInfo: AudioSystemInfo?,
    currentIconId: String,
    latestRelease: GithubReleaseInfo?,
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenAnalyze: () -> Unit,
    onDarkThemeChanged: (Boolean) -> Unit,
    onDynamicThemingChanged: (Boolean) -> Unit,
    onEnableInternetChanged: (Boolean) -> Unit,
    onFontChanged: (String) -> Unit,
    onPlayerStyleChanged: (PlayerStyle) -> Unit,
    onLyricsStyleChanged: (LyricsStyle) -> Unit,
    onStopOnTaskRemovedChanged: (Boolean) -> Unit,
    onSelectLauncherIcon: (String) -> Unit,
    onExportBackup: () -> Unit,
    onCheckUpdates: () -> Unit,
) {
    SettingsRootScreen(
        settings = settings,
        audioSystemInfo = audioSystemInfo,
        currentIconId = currentIconId,
        latestRelease = latestRelease,
        onBack = onBack,
        onOpenEqualizer = onOpenEqualizer,
        onOpenAnalyze = onOpenAnalyze,
        onDarkThemeChanged = onDarkThemeChanged,
        onDynamicThemingChanged = onDynamicThemingChanged,
        onEnableInternetChanged = onEnableInternetChanged,
        onFontChanged = onFontChanged,
    )
}
