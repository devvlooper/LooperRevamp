package com.looper.music.ui.screens.settings

import com.looper.music.core.services.GithubReleaseInfo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.settings.AppSettingsState
import com.looper.music.platform.AudioSystemInfo
import com.looper.music.ui.screens.settings.tiles.SettingsNavTile
import com.looper.music.ui.screens.settings.tiles.SettingsSectionHeader

object SupportUsSheetVisible {
    var shownThisSession: Boolean = false
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsView(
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
    onOpenSources: () -> Unit = {},
    onOpenAccountManagement: () -> Unit = {},
    onOpenTasteProfiles: () -> Unit = {},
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
        onOpenSources = onOpenSources,
        onOpenAccountManagement = onOpenAccountManagement,
        onOpenTasteProfiles = onOpenTasteProfiles,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRootScreen(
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
    onOpenSources: () -> Unit = {},
    onOpenAccountManagement: () -> Unit = {},
    onOpenTasteProfiles: () -> Unit = {},
) {
    val assets = LocalContext.current.assets
    var searchQuery by remember { mutableStateOf("") }
    var activeCategory by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showAccountScreen by remember { mutableStateOf(false) }

    var displayName by remember { mutableStateOf("Looper User") }
    var avatarId by remember { mutableStateOf("avatar_1") }
    var avatarDynamicColor by remember { mutableStateOf(true) }
    var headerProfilePhoto by remember { mutableStateOf(true) }

    if (showAccountScreen) {
        AccountSettingsScreen(
            displayName = displayName,
            avatarId = avatarId,
            avatarDynamicColor = avatarDynamicColor,
            headerProfilePhoto = headerProfilePhoto,
            onBack = { showAccountScreen = false },
            onDisplayNameChange = { displayName = it },
            onAvatarChange = { avatarId = it },
            onAvatarDynamicColorChange = { avatarDynamicColor = it },
            onHeaderProfilePhotoChange = { headerProfilePhoto = it },
            onOpenAccountManagement = onOpenAccountManagement,
        )
        return
    }

    val category = activeCategory
    if (category != null) {
        SettingsCategoryScreen(
            categoryId = category.first,
            categoryTitle = category.second,
            settings = settings,
            currentIconId = currentIconId,
            onBack = { activeCategory = null },
            onDarkThemeChanged = onDarkThemeChanged,
            onDynamicThemingChanged = onDynamicThemingChanged,
            onEnableInternetChanged = onEnableInternetChanged,
            onFontChanged = onFontChanged,
            onOpenEqualizer = onOpenEqualizer,
            onOpenSources = onOpenSources,
            onOpenAccountManagement = onOpenAccountManagement,
            onOpenTasteProfiles = onOpenTasteProfiles,
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = AppFonts.settingsTextStyle(assets, fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            SettingsSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
            )

            if (searchQuery.isNotBlank()) {
                SettingsSearchResultsList(
                    query = searchQuery,
                    settings = settings,
                    onResultClick = { result ->
                        activeCategory = result.categoryId to result.categoryTitle
                    },
                )
            } else {
                // Account
                SettingsNavTile(
                    title = "Account",
                    subtitle = "$displayName • Profile, avatar & YTM sync",
                    icon = Icons.Rounded.AccountCircle,
                    onClick = { showAccountScreen = true },
                )

                // Group 1 — Appearance
                SettingsSectionHeader("Appearance")
                SettingsNavTile(
                    title = "Player Interface",
                    subtitle = "App icon, colors, music bar, navbar, blur & fonts",
                    icon = Icons.Rounded.Palette,
                    onClick = { activeCategory = "theme" to "Player Interface" },
                )
                SettingsNavTile(
                    title = "Now Playing",
                    subtitle = "Player styles, background, animated artwork & controls",
                    icon = Icons.Rounded.PlayCircle,
                    onClick = { activeCategory = "now_playing" to "Now Playing" },
                )
                SettingsNavTile(
                    title = "Lyrics",
                    subtitle = "12 styles, active glow, typography & 21 providers",
                    icon = Icons.Rounded.Lyrics,
                    onClick = { activeCategory = "lyrics" to "Lyrics" },
                )

                // Group 2 — Audio & Sources
                SettingsSectionHeader("Audio & Sources")
                SettingsNavTile(
                    title = "Playback & Audio",
                    subtitle = "Audio focus, equalizer, crossfade, beat mixing & queue",
                    icon = Icons.Rounded.Equalizer,
                    onClick = { activeCategory = "audio_playback" to "Playback & Audio" },
                )
                SettingsNavTile(
                    title = "Network & Internet",
                    subtitle = "Streaming, sources, regions, taste profiles & cache",
                    icon = Icons.Rounded.Public,
                    onClick = { activeCategory = "online" to "Network & Internet" },
                )
                SettingsNavTile(
                    title = "Music Management",
                    subtitle = "Downloads, library folders, rescan & playlist import",
                    icon = Icons.Rounded.Folder,
                    onClick = { activeCategory = "library" to "Music Management" },
                )
                SettingsNavTile(
                    title = "Analyze Audio",
                    subtitle = "Inspect spectrum, loudness & track technical info",
                    icon = Icons.Rounded.GraphicEq,
                    onClick = onOpenAnalyze,
                )

                // Group 3 — Misc, Info & Support
                SettingsSectionHeader("Misc, Info & Support")
                SettingsNavTile(
                    title = "Misc",
                    subtitle = "Haptics, language, storage, backup & logs",
                    icon = Icons.Rounded.Tune,
                    onClick = { activeCategory = "playback" to "Misc" },
                )
                SettingsNavTile(
                    title = "About",
                    subtitle = latestRelease?.tag?.let { "Latest: $it" } ?: "Maintainers, socials, updates & licenses",
                    icon = Icons.Rounded.Info,
                    onClick = { activeCategory = "about" to "About" },
                )
                SettingsNavTile(
                    title = "Support Us",
                    subtitle = "Ko-fi & GitHub",
                    icon = Icons.Rounded.Favorite,
                    onClick = { activeCategory = "support_us" to "Support Us" },
                )
                Spacer(modifier = Modifier.height(AppSpacing.xl))
            }
        }
    }
}
