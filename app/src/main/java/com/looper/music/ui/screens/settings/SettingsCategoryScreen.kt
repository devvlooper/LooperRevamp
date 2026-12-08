package com.looper.music.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.settings.AppSettingsState
import com.looper.music.data.settings.SettingsVisibility
import com.looper.music.ui.screens.settings.pickers.AccentColorSheet
import com.looper.music.ui.screens.settings.pickers.AppIconSheet
import com.looper.music.ui.screens.settings.pickers.ArtworkVisualizerSheet
import com.looper.music.ui.screens.settings.pickers.ContentRegionsSheet
import com.looper.music.ui.screens.settings.pickers.CustomAccentColorDialog
import com.looper.music.ui.screens.settings.pickers.FontFamilySheet
import com.looper.music.ui.screens.settings.pickers.LanguageSheet
import com.looper.music.ui.screens.settings.pickers.LyricsServicesSheet
import com.looper.music.ui.screens.settings.pickers.PlaylistImportSheet
import com.looper.music.ui.screens.settings.pickers.ProgressBarStyleSheet
import com.looper.music.ui.screens.settings.pickers.QualityBadgeSheet
import com.looper.music.ui.screens.settings.tiles.SettingsChoiceTile
import com.looper.music.ui.screens.settings.tiles.SettingsCollapsibleGroup
import com.looper.music.ui.screens.settings.tiles.SettingsNavTile
import com.looper.music.ui.screens.settings.tiles.SettingsSectionHeader
import com.looper.music.ui.screens.settings.tiles.SettingsSliderTile
import com.looper.music.ui.screens.settings.tiles.SettingsSwitchTile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsCategoryScreen(
    categoryId: String,
    categoryTitle: String,
    settings: AppSettingsState,
    currentIconId: String,
    onBack: () -> Unit,
    onDarkThemeChanged: (Boolean) -> Unit,
    onDynamicThemingChanged: (Boolean) -> Unit,
    onEnableInternetChanged: (Boolean) -> Unit,
    onFontChanged: (String) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenAccountManagement: () -> Unit,
    onOpenTasteProfiles: () -> Unit,
) {
    val context = LocalContext.current
    val assets = context.assets

    var showAppIconSheet by remember { mutableStateOf(false) }
    var showAccentSheet by remember { mutableStateOf(false) }
    var showCustomAccentDialog by remember { mutableStateOf(false) }
    var showFontSheet by remember { mutableStateOf(false) }
    var showLyricsServicesSheet by remember { mutableStateOf(false) }
    var showProgressBarSheet by remember { mutableStateOf(false) }
    var showQualityBadgeSheet by remember { mutableStateOf(false) }
    var showVisualizerSheet by remember { mutableStateOf(false) }
    var showRegionsSheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showPlaylistImportSheet by remember { mutableStateOf(false) }

    var accentArgb by remember { mutableIntStateOf(0xFF6C5CE7.toInt()) }
    var homeDarkness by remember { mutableFloatStateOf(0.35f) }
    var songsDarkness by remember { mutableFloatStateOf(0.72f) }
    var libraryDarkness by remember { mutableFloatStateOf(0.72f) }
    var sheetBlur by remember { mutableFloatStateOf(16f) }
    var headerBlur by remember { mutableFloatStateOf(24f) }
    var statusBarBlur by remember { mutableFloatStateOf(3f) }
    var highRefreshRate by remember { mutableStateOf(true) }
    var groupArtistByAlbum by remember { mutableStateOf(true) }
    var showAlbumNextToArtist by remember { mutableStateOf(true) }
    var showArtistsRow by remember { mutableStateOf(true) }
    var showAlbumsRow by remember { mutableStateOf(true) }
    var showGenresRow by remember { mutableStateOf(true) }
    var showRecentRow by remember { mutableStateOf(true) }
    var showPlaylistsRow by remember { mutableStateOf(true) }

    var regionCode by remember { mutableStateOf("US") }
    var localeCode by remember { mutableStateOf("") }
    var progressBarStyle by remember { mutableStateOf("Wavy") }
    var showQualityBadge by remember { mutableStateOf(true) }
    var qualityBadgeLook by remember { mutableStateOf("Pill") }
    var visualizerEnabled by remember { mutableStateOf(false) }
    var visualizerIntensity by remember { mutableFloatStateOf(0.6f) }
    var visualizerSyncMs by remember { mutableIntStateOf(120) }
    var lyricsServices by remember { mutableStateOf(listOf("LrcLib", "Musixmatch", "Apple Music", "Genius")) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = categoryTitle,
                        style = AppFonts.settingsTextStyle(assets, fontSize = 18.sp, fontWeight = FontWeight.Bold),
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
            when (categoryId) {
                "theme" -> {
                    SettingsSectionHeader("App Icon")
                    SettingsChoiceTile(
                        title = "App Icon",
                        subtitle = "Choose from 13 launcher icon aliases",
                        currentValue = currentIconId,
                        onClick = { showAppIconSheet = true },
                    )
                    SettingsSectionHeader("Colors")
                    SettingsSwitchTile(
                        title = "Dark Theme",
                        subtitle = "Pure dark surface palette",
                        checked = settings.darkTheme,
                        onCheckedChange = onDarkThemeChanged,
                    )
                    SettingsSwitchTile(
                        title = "Dynamic Accent Color",
                        subtitle = "Derive accent from current track artwork",
                        checked = settings.enableDynamicTheming,
                        onCheckedChange = onDynamicThemingChanged,
                    )
                    if (SettingsVisibility.showAnimateBackgroundGradient(settings)) {
                        SettingsSwitchTile(
                            title = "Animate Background Gradient",
                            subtitle = "Subtle ambient motion on gradient surfaces",
                            checked = settings.animateBackgroundGradient,
                            onCheckedChange = {},
                        )
                    }
                    if (!settings.enableDynamicTheming) {
                        SettingsChoiceTile(
                            title = "Accent Color",
                            subtitle = "Preset palette or custom HSV color",
                            currentValue = "#${Integer.toHexString(accentArgb).uppercase().takeLast(6)}",
                            onClick = { showAccentSheet = true },
                        )
                    }
                    if (SettingsVisibility.showBackgroundDarknessSliders(settings)) {
                        SettingsSliderTile(
                            title = "Home Darkness",
                            value = homeDarkness,
                            onValueChange = { homeDarkness = it },
                            valueRange = 0f..1f,
                        )
                        SettingsSliderTile(
                            title = "Songs Darkness",
                            value = songsDarkness,
                            onValueChange = { songsDarkness = it },
                            valueRange = 0f..1f,
                        )
                        SettingsSliderTile(
                            title = "Library Darkness",
                            value = libraryDarkness,
                            onValueChange = { libraryDarkness = it },
                            valueRange = 0f..1f,
                        )
                    }
                    SettingsSectionHeader("Music Bar & Navbar")
                    SettingsChoiceTile(
                        title = "Music Bar Style",
                        subtitle = "Pill, Sections, Art Glow, or Bare",
                        currentValue = settings.musicBarStyle.label,
                        onClick = {},
                    )
                    if (SettingsVisibility.showFrostedMusicBar(settings)) {
                        SettingsSwitchTile(
                            title = "Frosted Music Bar",
                            checked = settings.frostedMusicBar,
                            onCheckedChange = {},
                        )
                    }
                    SettingsChoiceTile(
                        title = "Navbar Style",
                        subtitle = "Premium, Classic, Capsule, Minimal, or Dock",
                        currentValue = settings.navbarStyle.label,
                        onClick = {},
                    )
                    SettingsSectionHeader("Blur & Backgrounds")
                    if (SettingsVisibility.showDisableBlur(settings)) {
                        SettingsSwitchTile(
                            title = "Disable Blur Effects",
                            subtitle = "Turn off live blur across sheets and bars",
                            checked = settings.disableBlur,
                            onCheckedChange = {},
                        )
                    } else {
                        SettingsSwitchTile(
                            title = "Always Blur Sheets",
                            checked = settings.alwaysBlurSheets,
                            onCheckedChange = {},
                        )
                    }
                    if (SettingsVisibility.showSheetBlurIntensity(settings)) {
                        SettingsSliderTile(
                            title = "Sheet Blur Intensity",
                            value = sheetBlur,
                            onValueChange = { sheetBlur = it },
                            valueRange = 0f..40f,
                            valueFormatter = { "${it.toInt()}dp" },
                        )
                    }
                    SettingsSwitchTile(
                        title = "Page Header Blur",
                        checked = settings.pageHeaderBlur,
                        onCheckedChange = {},
                    )
                    if (SettingsVisibility.showHeaderBlurIntensity(settings)) {
                        SettingsSliderTile(
                            title = "Header Blur Intensity",
                            value = headerBlur,
                            onValueChange = { headerBlur = it },
                            valueRange = 0f..40f,
                            valueFormatter = { "${it.toInt()}dp" },
                        )
                    }
                    SettingsSwitchTile(
                        title = "Status Bar Blur",
                        checked = settings.statusBarBlur,
                        onCheckedChange = {},
                    )
                    if (SettingsVisibility.showStatusBarBlurIntensity(settings)) {
                        SettingsSliderTile(
                            title = "Status Bar Blur Intensity",
                            value = statusBarBlur,
                            onValueChange = { statusBarBlur = it },
                            valueRange = 0f..20f,
                            valueFormatter = { "${it.toInt()}dp" },
                        )
                    }
                    SettingsSectionHeader("Display")
                    SettingsSwitchTile(
                        title = "High Refresh Rate (120Hz)",
                        subtitle = "Prefer 120Hz frame rate when supported",
                        checked = highRefreshRate,
                        onCheckedChange = { highRefreshRate = it },
                    )
                    SettingsSwitchTile(
                        title = "Group Artist by Album",
                        checked = groupArtistByAlbum,
                        onCheckedChange = { groupArtistByAlbum = it },
                    )
                    SettingsSwitchTile(
                        title = "Show Album Next to Artist",
                        checked = showAlbumNextToArtist,
                        onCheckedChange = { showAlbumNextToArtist = it },
                    )
                    if (SettingsVisibility.showAlbumInQuickPicks(settings)) {
                        SettingsSwitchTile(
                            title = "Show Album in Quick Picks",
                            checked = settings.showAlbumInQuickPicks,
                            onCheckedChange = {},
                        )
                    }
                    SettingsCollapsibleGroup(title = "Home Rows", subtitle = "Toggle dashboard sections") {
                        SettingsSwitchTile("Show Artists Row", showArtistsRow, { showArtistsRow = it })
                        SettingsSwitchTile("Show Albums Row", showAlbumsRow, { showAlbumsRow = it })
                        SettingsSwitchTile("Show Genres Row", showGenresRow, { showGenresRow = it })
                        SettingsSwitchTile("Show Recent Row", showRecentRow, { showRecentRow = it })
                        SettingsSwitchTile("Show Playlists Row", showPlaylistsRow, { showPlaylistsRow = it })
                    }
                    SettingsCollapsibleGroup(title = "Fonts", subtitle = "8 selectable font families") {
                        SettingsChoiceTile(
                            title = "Font Family",
                            currentValue = settings.customFontFamily,
                            onClick = { showFontSheet = true },
                        )
                    }
                }

                "now_playing" -> {
                    SettingsSectionHeader("Layout & Background")
                    SettingsChoiceTile(
                        title = "Player Style",
                        subtitle = "14 portrait & landscape layouts",
                        currentValue = settings.playerStyle.label,
                        onClick = {},
                    )
                    if (SettingsVisibility.showPlayerGradient(settings)) {
                        SettingsSwitchTile(
                            title = "Enable Player Gradient",
                            checked = settings.enablePlayerGradient,
                            onCheckedChange = {},
                        )
                    }
                    if (SettingsVisibility.showAnimatePlayerGradient(settings)) {
                        SettingsSwitchTile(
                            title = "Animate Player Gradient",
                            checked = settings.animatePlayerGradient,
                            onCheckedChange = {},
                        )
                    }
                    if (SettingsVisibility.showAnimatedArtworkSettings(settings)) {
                        SettingsSectionHeader("Animated Artworks")
                        SettingsChoiceTile(
                            title = "Animated Artwork Mode",
                            currentValue = settings.animatedArtworkMode.label,
                            onClick = {},
                        )
                        if (SettingsVisibility.showAnimatedArtworkSource(settings)) {
                            SettingsChoiceTile(
                                title = "Animated Artwork Source",
                                currentValue = settings.animatedArtworkSource.label,
                                onClick = {},
                            )
                        }
                    }
                    SettingsSectionHeader("Player Controls")
                    if (SettingsVisibility.showPlayerLyricLine(settings.playerStyle)) {
                        SettingsSwitchTile(
                            title = "Player Lyric Line",
                            subtitle = "Show synced lyric line under controls",
                            checked = settings.playerLyricLine,
                            onCheckedChange = {},
                        )
                    }
                    SettingsChoiceTile(
                        title = "Progress Bar Style",
                        currentValue = progressBarStyle,
                        onClick = { showProgressBarSheet = true },
                    )
                    SettingsChoiceTile(
                        title = "Quality Badge",
                        subtitle = "Look, icon, colors, and technical metadata",
                        currentValue = if (showQualityBadge) qualityBadgeLook else "Hidden",
                        onClick = { showQualityBadgeSheet = true },
                    )
                    SettingsChoiceTile(
                        title = "Artwork Visualizer",
                        subtitle = "Type, intensity, and audio sync offset",
                        currentValue = if (visualizerEnabled) "On" else "Off",
                        onClick = { showVisualizerSheet = true },
                    )
                    SettingsSwitchTile(
                        title = "Keep Screen Awake",
                        subtitle = "Prevent display sleep on Now Playing",
                        checked = settings.keepScreenAwake,
                        onCheckedChange = {},
                    )
                }

                "lyrics" -> {
                    SettingsSectionHeader("Look")
                    SettingsChoiceTile(
                        title = "Lyrics Style",
                        subtitle = "12 visual styles including Arc & Spatial",
                        currentValue = settings.lyricsStyle.label,
                        onClick = {},
                    )
                    SettingsSectionHeader("Sources")
                    SettingsNavTile(
                        title = "Lyrics Providers",
                        subtitle = "${lyricsServices.size} of 21 providers enabled",
                        onClick = { showLyricsServicesSheet = true },
                    )
                }

                "audio_playback" -> {
                    SettingsSectionHeader("Interruptions")
                    SettingsSwitchTile(
                        title = "Resume on Bluetooth Connect",
                        checked = settings.resumeOnBluetoothConnect,
                        onCheckedChange = {},
                    )
                    SettingsSwitchTile(
                        title = "Resume on Start",
                        enabled = SettingsVisibility.showResumeOnStartEnabled(settings),
                        checked = settings.resumeOnStart,
                        onCheckedChange = {},
                    )
                    SettingsSectionHeader("Sound")
                    SettingsNavTile(
                        title = "Equalizer & Effects",
                        subtitle = "18-band EQ, AutoEQ, bass boost, virtualizer, reverb",
                        onClick = onOpenEqualizer,
                    )
                    SettingsSectionHeader("Queue")
                    SettingsSwitchTile(
                        title = "Persist Queue",
                        checked = settings.persistQueue,
                        onCheckedChange = {},
                    )
                    SettingsSwitchTile(
                        title = "Keep Song Progress",
                        checked = settings.keepSongProgress,
                        onCheckedChange = {},
                    )
                }

                "online" -> {
                    SettingsSectionHeader("Online & Sources")
                    SettingsSwitchTile(
                        title = "Enable Internet & Streaming",
                        subtitle = "InnerTube, external sources, and artwork fetching",
                        checked = settings.enableInternet,
                        onCheckedChange = onEnableInternetChanged,
                    )
                    SettingsNavTile(
                        title = "Music Sources",
                        subtitle = "YouTube, Monochrome, JioSaavn, Addon, Jellyfin, Subsonic",
                        onClick = onOpenSources,
                    )
                    SettingsNavTile(
                        title = "Account Management",
                        subtitle = "YouTube Music sign-in & library sync",
                        onClick = onOpenAccountManagement,
                    )
                    SettingsNavTile(
                        title = "Taste Profiles",
                        subtitle = "View active taste snapshot, clusters, and traits",
                        onClick = onOpenTasteProfiles,
                    )
                    SettingsChoiceTile(
                        title = "Content Region",
                        subtitle = "46 supported InnerTube countries",
                        currentValue = regionCode,
                        onClick = { showRegionsSheet = true },
                    )
                }

                "library" -> {
                    SettingsSectionHeader("Playlists & Folders")
                    SettingsNavTile(
                        title = "Import Playlist",
                        subtitle = "M3U, M3U8, PLS, XSPF, CUE, and 6 more formats",
                        onClick = { showPlaylistImportSheet = true },
                    )
                }

                "playback" -> {
                    SettingsSectionHeader("General")
                    SettingsChoiceTile(
                        title = "Language",
                        subtitle = "14 languages + System Default",
                        currentValue = if (localeCode.isEmpty()) "System" else localeCode.uppercase(),
                        onClick = { showLanguageSheet = true },
                    )
                }

                "about" -> {
                    AboutCategoryContent(
                        onOpenUrl = { url ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                    )
                }

                "support_us" -> {
                    Column(
                        modifier = Modifier.padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Support Looper",
                            style = AppFonts.settingsTextStyle(assets, fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Looper is free and open-source. You can support development on Ko-fi or by starring the GitHub repository.",
                            style = AppFonts.settingsTextStyle(
                                assets,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp,
                            ),
                        )
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com")))
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Favorite, contentDescription = null)
                            Spacer(modifier = Modifier.padding(4.dp))
                            Text("Support on Ko-fi", style = AppFonts.settingsTextStyle(assets, fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.xl))
        }
    }

    if (showAppIconSheet) {
        AppIconSheet(
            currentIconId = currentIconId,
            onSelect = { /* handled by platform LauncherIcons */ },
            onDismiss = { showAppIconSheet = false },
        )
    }
    if (showAccentSheet) {
        AccentColorSheet(
            currentColorArgb = accentArgb,
            onSelectColor = { accentArgb = it },
            onOpenCustomPicker = { showCustomAccentDialog = true },
            onDismiss = { showAccentSheet = false },
        )
    }
    if (showCustomAccentDialog) {
        CustomAccentColorDialog(
            initialColorArgb = accentArgb,
            onConfirm = {
                accentArgb = it
                showCustomAccentDialog = false
            },
            onDismiss = { showCustomAccentDialog = false },
        )
    }
    if (showFontSheet) {
        FontFamilySheet(
            currentFont = settings.customFontFamily,
            onSelect = onFontChanged,
            onDismiss = { showFontSheet = false },
        )
    }
    if (showLyricsServicesSheet) {
        LyricsServicesSheet(
            enabledServices = lyricsServices,
            onSave = { lyricsServices = it },
            onDismiss = { showLyricsServicesSheet = false },
        )
    }
    if (showProgressBarSheet) {
        ProgressBarStyleSheet(
            currentStyle = progressBarStyle,
            onSelect = { progressBarStyle = it },
            onDismiss = { showProgressBarSheet = false },
        )
    }
    if (showQualityBadgeSheet) {
        QualityBadgeSheet(
            showBadge = showQualityBadge,
            currentLook = qualityBadgeLook,
            onToggleShow = { showQualityBadge = it },
            onSelectLook = { qualityBadgeLook = it },
            onDismiss = { showQualityBadgeSheet = false },
        )
    }
    if (showVisualizerSheet) {
        ArtworkVisualizerSheet(
            enabled = visualizerEnabled,
            intensity = visualizerIntensity,
            syncMs = visualizerSyncMs,
            onToggle = { visualizerEnabled = it },
            onIntensityChange = { visualizerIntensity = it },
            onSyncMsChange = { visualizerSyncMs = it },
            onDismiss = { showVisualizerSheet = false },
        )
    }
    if (showRegionsSheet) {
        ContentRegionsSheet(
            currentRegionCode = regionCode,
            onSelect = { regionCode = it },
            onDismiss = { showRegionsSheet = false },
        )
    }
    if (showLanguageSheet) {
        LanguageSheet(
            currentLocale = localeCode,
            onSelect = { localeCode = it },
            onDismiss = { showLanguageSheet = false },
        )
    }
    if (showPlaylistImportSheet) {
        PlaylistImportSheet(
            onPickFile = { /* SAF picker */ },
            onDismiss = { showPlaylistImportSheet = false },
        )
    }
}

@Composable
private fun AboutCategoryContent(
    onOpenUrl: (String) -> Unit,
) {
    val assets = LocalContext.current.assets
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(AppRadius.lg),
        ) {
            Column(modifier = Modifier.padding(AppSpacing.md)) {
                Text("Looper Music", style = AppFonts.settingsTextStyle(assets, fontSize = 20.sp, fontWeight = FontWeight.Bold))
                Text(
                    "High-craft local & online music player for Android.",
                    style = AppFonts.settingsTextStyle(assets, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp),
                )
            }
        }
        SettingsNavTile(
            title = "Maintainers & Contributors",
            subtitle = "Built by the Looper community",
            icon = Icons.Rounded.Info,
            onClick = { onOpenUrl("https://github.com") },
        )
        SettingsNavTile(
            title = "GitHub Repository",
            subtitle = "Star the project, report issues, or contribute",
            icon = Icons.Rounded.Code,
            onClick = { onOpenUrl("https://github.com") },
        )
        SettingsNavTile(
            title = "Socials & Community",
            subtitle = "Discord, Telegram, and updates",
            icon = Icons.Rounded.Public,
            onClick = { onOpenUrl("https://github.com") },
        )
        SettingsNavTile(
            title = "Support on Ko-fi",
            subtitle = "Buy the maintainers a coffee",
            icon = Icons.Rounded.Favorite,
            onClick = { onOpenUrl("https://ko-fi.com") },
        )
        SettingsNavTile(
            title = "Check for Updates",
            subtitle = "In-app GitHub release updater",
            icon = Icons.Rounded.SystemUpdate,
            onClick = { },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppRadius.md))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .padding(AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Privacy, Permissions, Lyrics & Online Credits, and Open Source Licenses",
                style = AppFonts.settingsTextStyle(assets, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp),
            )
        }
    }
}
