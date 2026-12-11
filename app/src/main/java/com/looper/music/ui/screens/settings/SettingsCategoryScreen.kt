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
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ListItem
import androidx.compose.material3.ModalBottomSheet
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
import com.looper.music.core.defaults.AnimatedArtworkMode
import com.looper.music.core.defaults.AnimatedArtworkSource
import com.looper.music.core.defaults.ArtworkVisualizerIntensity
import com.looper.music.core.defaults.ArtworkVisualizerType
import com.looper.music.core.defaults.MusicBarStyle
import com.looper.music.core.defaults.NavbarStyle
import com.looper.music.core.defaults.ProgressBarStyle
import com.looper.music.core.defaults.ProgressThumbStyle
import com.looper.music.core.defaults.QualityBadgeLook
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.settings.AppSettingsState
import com.looper.music.data.settings.SettingsVisibility
import com.looper.music.ui.MainViewModel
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
    onOpenPlayerStylePicker: () -> Unit = {},
    onOpenLyricsStylePicker: () -> Unit = {},
    viewModel: MainViewModel? = null,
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
    var showMusicBarStyleSheet by remember { mutableStateOf(false) }
    var showNavbarStyleSheet by remember { mutableStateOf(false) }
    var showAnimatedModeSheet by remember { mutableStateOf(false) }
    var showAnimatedSourceSheet by remember { mutableStateOf(false) }

    val update: (suspend com.looper.music.data.settings.SettingsRepository.() -> Unit) -> Unit = { block ->
        viewModel?.updateSettings(block)
    }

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
                            onCheckedChange = { v -> update { updateAnimateBackgroundGradient(v) } },
                        )
                    }
                    if (!settings.enableDynamicTheming) {
                        SettingsChoiceTile(
                            title = "Accent Color",
                            subtitle = "Preset palette or custom HSV color",
                            currentValue = "#${Integer.toHexString(settings.accentColor).uppercase().takeLast(6)}",
                            onClick = { showAccentSheet = true },
                        )
                    }
                    if (SettingsVisibility.showBackgroundDarknessSliders(settings)) {
                        SettingsSliderTile(
                            title = "Home Darkness",
                            value = settings.homeDarkness,
                            onValueChange = { v -> update { updateHomeDarkness(v) } },
                            valueRange = 0f..1f,
                        )
                        SettingsSliderTile(
                            title = "Songs Darkness",
                            value = settings.songsDarkness,
                            onValueChange = { v -> update { updateSongsDarkness(v) } },
                            valueRange = 0f..1f,
                        )
                        SettingsSliderTile(
                            title = "Library Darkness",
                            value = settings.libraryDarkness,
                            onValueChange = { v -> update { updateLibraryDarkness(v) } },
                            valueRange = 0f..1f,
                        )
                    }
                    SettingsSectionHeader("Music Bar & Navbar")
                    SettingsChoiceTile(
                        title = "Music Bar Style",
                        subtitle = "Pill, Sections, Art Glow, or Bare",
                        currentValue = settings.musicBarStyle.label,
                        onClick = { showMusicBarStyleSheet = true },
                    )
                    if (SettingsVisibility.showFrostedMusicBar(settings)) {
                        SettingsSwitchTile(
                            title = "Frosted Music Bar",
                            checked = settings.frostedMusicBar,
                            onCheckedChange = { v -> update { updateFrostedMusicBar(v) } },
                        )
                    }
                    SettingsChoiceTile(
                        title = "Navbar Style",
                        subtitle = "Premium, Classic, Capsule, Minimal, or Dock",
                        currentValue = settings.navbarStyle.label,
                        onClick = { showNavbarStyleSheet = true },
                    )
                    SettingsSectionHeader("Blur & Backgrounds")
                    if (SettingsVisibility.showDisableBlur(settings)) {
                        SettingsSwitchTile(
                            title = "Disable Blur Effects",
                            subtitle = "Turn off live blur across sheets and bars",
                            checked = settings.disableBlur,
                            onCheckedChange = { v -> update { updateDisableBlur(v) } },
                        )
                    } else {
                        SettingsSwitchTile(
                            title = "Always Blur Sheets",
                            checked = settings.alwaysBlurSheets,
                            onCheckedChange = { v -> update { updateAlwaysBlurSheets(v) } },
                        )
                    }
                    if (SettingsVisibility.showSheetBlurIntensity(settings)) {
                        SettingsSliderTile(
                            title = "Sheet Blur Intensity",
                            value = settings.sheetBlurIntensity,
                            onValueChange = { v -> update { updateSheetBlurIntensity(v) } },
                            valueRange = 0f..32f,
                            valueFormatter = { "${it.toInt()}dp" },
                        )
                    }
                    SettingsSwitchTile(
                        title = "Page Header Blur",
                        checked = settings.pageHeaderBlur,
                        onCheckedChange = { v -> update { updatePageHeaderBlur(v) } },
                    )
                    if (SettingsVisibility.showHeaderBlurIntensity(settings)) {
                        SettingsSliderTile(
                            title = "Header Blur Intensity",
                            value = settings.headerBlurIntensity,
                            onValueChange = { v -> update { updateHeaderBlurIntensity(v) } },
                            valueRange = 0f..40f,
                            valueFormatter = { "${it.toInt()}dp" },
                        )
                    }
                    SettingsSwitchTile(
                        title = "Status Bar Blur",
                        checked = settings.statusBarBlur,
                        onCheckedChange = { v -> update { updateStatusBarBlur(v) } },
                    )
                    if (SettingsVisibility.showStatusBarBlurIntensity(settings)) {
                        SettingsSliderTile(
                            title = "Status Bar Blur Intensity",
                            value = settings.statusBarBlurIntensity,
                            onValueChange = { v -> update { updateStatusBarBlurIntensity(v) } },
                            valueRange = 0f..20f,
                            valueFormatter = { "${it.toInt()}dp" },
                        )
                    }
                    SettingsSectionHeader("Display")
                    SettingsSwitchTile(
                        title = "High Refresh Rate (120Hz)",
                        subtitle = "Prefer 120Hz frame rate when supported",
                        checked = settings.forceHighRefreshRate,
                        onCheckedChange = { v -> update { updateForceHighRefreshRate(v) } },
                    )
                    SettingsSwitchTile(
                        title = "Group Artist by Album",
                        checked = settings.artistGroupByAlbum,
                        onCheckedChange = { v -> update { updateArtistGroupByAlbum(v) } },
                    )
                    SettingsSwitchTile(
                        title = "Show Album Next to Artist",
                        checked = settings.showAlbumNextToArtist,
                        onCheckedChange = { v -> update { updateShowAlbumNextToArtist(v) } },
                    )
                    if (SettingsVisibility.showAlbumInQuickPicks(settings)) {
                        SettingsSwitchTile(
                            title = "Show Album in Quick Picks",
                            checked = settings.showAlbumInQuickPicks,
                            onCheckedChange = { v -> update { updateShowAlbumInQuickPicks(v) } },
                        )
                    }
                    SettingsCollapsibleGroup(title = "Home Rows", subtitle = "Toggle dashboard sections") {
                        SettingsSwitchTile("Show Artists Row", settings.showHomeArtists, { v -> update { updateShowHomeArtists(v) } })
                        SettingsSwitchTile("Show Albums Row", settings.showHomeAlbums, { v -> update { updateShowHomeAlbums(v) } })
                        SettingsSwitchTile("Show Genres Row", settings.showHomeGenres, { v -> update { updateShowHomeGenres(v) } })
                        SettingsSwitchTile("Show Recent Row", settings.showHomeRecent, { v -> update { updateShowHomeRecent(v) } })
                        SettingsSwitchTile("Show Playlists Row", settings.showHomePlaylists, { v -> update { updateShowHomePlaylists(v) } })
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
                        onClick = onOpenPlayerStylePicker,
                    )
                    if (SettingsVisibility.showPlayerGradient(settings)) {
                        SettingsSwitchTile(
                            title = "Enable Player Gradient",
                            checked = settings.enablePlayerGradient,
                            onCheckedChange = { v -> update { updateEnablePlayerGradient(v) } },
                        )
                    }
                    if (SettingsVisibility.showAnimatePlayerGradient(settings)) {
                        SettingsSwitchTile(
                            title = "Animate Player Gradient",
                            checked = settings.animatePlayerGradient,
                            onCheckedChange = { v -> update { updateAnimatePlayerGradient(v) } },
                        )
                    }
                    if (SettingsVisibility.showAnimatedArtworkSettings(settings)) {
                        SettingsSectionHeader("Animated Artworks")
                        SettingsChoiceTile(
                            title = "Animated Artwork Mode",
                            currentValue = settings.animatedArtworkMode.label,
                            onClick = { showAnimatedModeSheet = true },
                        )
                        if (SettingsVisibility.showAnimatedArtworkSource(settings)) {
                            SettingsChoiceTile(
                                title = "Animated Artwork Source",
                                currentValue = settings.animatedArtworkSource.label,
                                onClick = { showAnimatedSourceSheet = true },
                            )
                        }
                    }
                    SettingsSectionHeader("Player Controls")
                    if (SettingsVisibility.showPlayerLyricLine(settings.playerStyle)) {
                        SettingsSwitchTile(
                            title = "Player Lyric Line",
                            subtitle = "Show synced lyric line under controls",
                            checked = settings.playerLyricLine,
                            onCheckedChange = { v -> update { updatePlayerLyricLine(v) } },
                        )
                    }
                    SettingsChoiceTile(
                        title = "Progress Bar Style",
                        currentValue = settings.progressBarStyle.thumbStyle.name,
                        onClick = { showProgressBarSheet = true },
                    )
                    SettingsChoiceTile(
                        title = "Quality Badge",
                        subtitle = "Look, icon, colors, and technical metadata",
                        currentValue = if (settings.showQualityBadge) "On" else "Hidden",
                        onClick = { showQualityBadgeSheet = true },
                    )
                    SettingsChoiceTile(
                        title = "Artwork Visualizer",
                        subtitle = "Type, intensity, and audio sync offset",
                        currentValue = if (settings.artworkVisualizerType > 0) "On" else "Off",
                        onClick = { showVisualizerSheet = true },
                    )
                    SettingsSwitchTile(
                        title = "Keep Screen Awake",
                        subtitle = "Prevent display sleep on Now Playing",
                        checked = settings.keepScreenAwake,
                        onCheckedChange = { v -> update { updateKeepScreenAwake(v) } },
                    )
                }

                "lyrics" -> {
                    SettingsSectionHeader("Look")
                    SettingsChoiceTile(
                        title = "Lyrics Style",
                        subtitle = "12 visual styles including Arc & Spatial",
                        currentValue = settings.lyricsStyle.label,
                        onClick = onOpenLyricsStylePicker,
                    )
                    SettingsSectionHeader("Sources")
                    SettingsNavTile(
                        title = "Lyrics Providers",
                        subtitle = "${settings.lyricsProviderOrder.size} providers configured",
                        onClick = { showLyricsServicesSheet = true },
                    )
                }

                "audio_playback" -> {
                    SettingsSectionHeader("Interruptions")
                    SettingsSwitchTile(
                        title = "Resume on Bluetooth Connect",
                        checked = settings.resumeOnBluetoothConnect,
                        onCheckedChange = { v -> update { updateResumeOnBluetoothConnect(v) } },
                    )
                    SettingsSwitchTile(
                        title = "Resume on Start",
                        enabled = SettingsVisibility.showResumeOnStartEnabled(settings),
                        checked = settings.resumeOnStart,
                        onCheckedChange = { v -> update { updateResumeOnStart(v) } },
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
                        onCheckedChange = { v -> update { updatePersistQueue(v) } },
                    )
                    SettingsSwitchTile(
                        title = "Keep Song Progress",
                        checked = settings.keepSongProgress,
                        onCheckedChange = { v -> update { updateKeepSongProgress(v) } },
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
                        currentValue = settings.contentRegion ?: "US",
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
                        currentValue = if (settings.language.isEmpty()) "System" else settings.language.uppercase(),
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
            onSelect = { id -> viewModel?.setLauncherIcon(id) },
            onDismiss = { showAppIconSheet = false },
        )
    }
    if (showAccentSheet) {
        AccentColorSheet(
            currentColorArgb = settings.accentColor,
            onSelectColor = { argb -> update { updateAccentColor(argb) } },
            onOpenCustomPicker = { showCustomAccentDialog = true },
            onDismiss = { showAccentSheet = false },
        )
    }
    if (showCustomAccentDialog) {
        CustomAccentColorDialog(
            initialColorArgb = settings.accentColor,
            onConfirm = { argb ->
                update { updateAccentColor(argb) }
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
            enabledServices = settings.lyricsProviderOrder,
            onSave = { order -> update { updateLyricsProviderOrder(order) } },
            onDismiss = { showLyricsServicesSheet = false },
        )
    }
    if (showProgressBarSheet) {
        ProgressBarStyleSheet(
            currentStyle = settings.progressBarStyle.thumbStyle.name,
            onSelect = { styleName ->
                val thumb = ProgressThumbStyle.entries.firstOrNull { it.name.equals(styleName, ignoreCase = true) }
                    ?: settings.progressBarStyle.thumbStyle
                update { updateProgressBarStyle(settings.progressBarStyle.copy(thumbStyle = thumb)) }
            },
            onDismiss = { showProgressBarSheet = false },
        )
    }
    if (showQualityBadgeSheet) {
        QualityBadgeSheet(
            showBadge = settings.showQualityBadge,
            currentLook = settings.qualityBadgeLook.toString(),
            onToggleShow = { show -> update { updateShowQualityBadge(show) } },
            onSelectLook = { look ->
                val lookEnum = QualityBadgeLook.entries.firstOrNull {
                    it.name.equals(look, ignoreCase = true) || it.ordinal == look.toIntOrNull()
                } ?: settings.qualityBadgeConfig.look
                update { updateQualityBadgeConfig(settings.qualityBadgeConfig.copy(look = lookEnum)) }
            },
            onDismiss = { showQualityBadgeSheet = false },
        )
    }
    if (showVisualizerSheet) {
        ArtworkVisualizerSheet(
            enabled = settings.artworkVisualizerType > 0,
            intensity = (settings.artworkVisualizerIntensity / 2f).coerceIn(0f, 1f),
            syncMs = settings.artworkVisualizerSyncMs,
            onToggle = { enabled ->
                update {
                    updateArtworkVisualizerConfig(
                        settings.artworkVisualizerConfig.copy(
                            type = if (enabled) ArtworkVisualizerType.Aura else ArtworkVisualizerType.None,
                        ),
                    )
                }
            },
            onIntensityChange = { intensity ->
                val mapped = when {
                    intensity < 0.33f -> ArtworkVisualizerIntensity.Subtle
                    intensity < 0.67f -> ArtworkVisualizerIntensity.Normal
                    else -> ArtworkVisualizerIntensity.Strong
                }
                update {
                    updateArtworkVisualizerConfig(
                        settings.artworkVisualizerConfig.copy(intensity = mapped),
                    )
                }
            },
            onSyncMsChange = { syncMs ->
                update {
                    updateArtworkVisualizerConfig(
                        settings.artworkVisualizerConfig.copy(syncMs = syncMs),
                    )
                }
            },
            onDismiss = { showVisualizerSheet = false },
        )
    }
    if (showRegionsSheet) {
        ContentRegionsSheet(
            currentRegionCode = settings.contentRegion ?: "US",
            onSelect = { code -> update { updateContentRegion(code) } },
            onDismiss = { showRegionsSheet = false },
        )
    }
    if (showLanguageSheet) {
        LanguageSheet(
            currentLocale = settings.language,
            onSelect = { lang -> update { updateLanguage(lang) } },
            onDismiss = { showLanguageSheet = false },
        )
    }
    if (showPlaylistImportSheet) {
        PlaylistImportSheet(
            onPickFile = { /* SAF picker */ },
            onDismiss = { showPlaylistImportSheet = false },
        )
    }
    if (showMusicBarStyleSheet) {
        ModalBottomSheet(onDismissRequest = { showMusicBarStyleSheet = false }) {
            Column(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                MusicBarStyle.entries.forEach { style ->
                    ListItem(
                        headlineContent = { Text(style.label) },
                        trailingContent = {
                            if (style == settings.musicBarStyle) {
                                Icon(Icons.Rounded.Check, contentDescription = null)
                            }
                        },
                        modifier = Modifier.clickable {
                            update { updateMusicBarStyle(style) }
                            showMusicBarStyleSheet = false
                        },
                    )
                }
            }
        }
    }
    if (showNavbarStyleSheet) {
        ModalBottomSheet(onDismissRequest = { showNavbarStyleSheet = false }) {
            Column(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                NavbarStyle.entries.forEach { style ->
                    ListItem(
                        headlineContent = { Text(style.label) },
                        trailingContent = {
                            if (style == settings.navbarStyle) {
                                Icon(Icons.Rounded.Check, contentDescription = null)
                            }
                        },
                        modifier = Modifier.clickable {
                            update { updateNavbarStyle(style) }
                            showNavbarStyleSheet = false
                        },
                    )
                }
            }
        }
    }
    if (showAnimatedModeSheet) {
        ModalBottomSheet(onDismissRequest = { showAnimatedModeSheet = false }) {
            Column(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                AnimatedArtworkMode.entries.forEach { mode ->
                    ListItem(
                        headlineContent = { Text(mode.label) },
                        trailingContent = {
                            if (mode == settings.animatedArtworkMode) {
                                Icon(Icons.Rounded.Check, contentDescription = null)
                            }
                        },
                        modifier = Modifier.clickable {
                            update { updateAnimatedArtworkMode(mode) }
                            showAnimatedModeSheet = false
                        },
                    )
                }
            }
        }
    }
    if (showAnimatedSourceSheet) {
        ModalBottomSheet(onDismissRequest = { showAnimatedSourceSheet = false }) {
            Column(modifier = Modifier.padding(bottom = AppSpacing.lg)) {
                AnimatedArtworkSource.entries.forEach { source ->
                    ListItem(
                        headlineContent = { Text(source.label) },
                        trailingContent = {
                            if (source == settings.animatedArtworkSource) {
                                Icon(Icons.Rounded.Check, contentDescription = null)
                            }
                        },
                        modifier = Modifier.clickable {
                            update { updateAnimatedArtworkSource(source) }
                            showAnimatedSourceSheet = false
                        },
                    )
                }
            }
        }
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
            icon = Icons.Rounded.Info,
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
