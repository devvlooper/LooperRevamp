package com.looper.music.ui.screens.settings.tiles

import androidx.compose.runtime.Composable

/**
 * Named settings tile & slider composables matching `lib/features/settings/presentation/widgets/tiles` (`doc 27`).
 */

// About tiles
@Composable fun LooperVersionTile(version: String, onClick: () -> Unit = {}) = SettingsNavTile(title = "Version $version", onClick = onClick)
@Composable fun LyricsProviderTile(onClick: () -> Unit) = SettingsNavTile(title = "Lyrics services", onClick = onClick)
@Composable fun OpenSourceLicensesTile(onClick: () -> Unit) = SettingsNavTile(title = "Open Source Licenses", subtitle = "Third-party libraries used in this app", onClick = onClick)
@Composable fun GitHubStarTile(onClick: () -> Unit) = SettingsNavTile(title = "Give Star on GitHub", subtitle = "Support the project and show some love!", onClick = onClick)
@Composable fun CheckForUpdatesTile(onClick: () -> Unit) = SettingsNavTile(title = "Check for Updates", onClick = onClick)
@Composable fun InfoSubTile(title: String, subtitle: String? = null, onClick: () -> Unit = {}) = SettingsNavTile(title = title, subtitle = subtitle, onClick = onClick)

// Audio / Playback tiles
@Composable fun EqualizerTile(onClick: () -> Unit) = SettingsNavTile(title = "Equalizer", onClick = onClick)
@Composable fun CrossfadeTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Crossmix", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun CrossfadeDurationSlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Transition Duration", value = value, valueRange = 1f..12f, onValueChange = onValueChange)
@Composable fun BeatMixingTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Beat Mixing", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun SmartTransitionsTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Smart Transitions", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun FadePlayPauseStopTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Fade on Play/Pause/Stop", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun FadeDurationSlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Fade Duration", value = value, valueRange = 0f..1000f, onValueChange = onValueChange)
@Composable fun ManageAudioFocusTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Manage Audio Focus", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun IncludeSystemAndMessagingAudioTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Include System & Messaging Audio", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ResumeAfterCallTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Resume After Call", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ResumeOnBluetoothConnectTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Resume on Bluetooth Connect", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ResumeOnStartTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Resume on Start", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun PersistQueueTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Persist Last Queue", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun KeepSongProgressTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Keep Song Progress", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun SearchPlaysOnlySongTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Search Plays Only That Song", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ShuffleTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Shuffle", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ShowRemainingTimeTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Show Remaining Time", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun StopServiceTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Stop Service on Task Removed", checked = checked, onCheckedChange = onCheckedChange)

// Backup & Logs tiles
@Composable fun ExportBackupTile(onClick: () -> Unit) = SettingsNavTile(title = "Export Backup", onClick = onClick)
@Composable fun ImportBackupTile(onClick: () -> Unit) = SettingsNavTile(title = "Import Backup", onClick = onClick)
@Composable fun ExportLogsTile(onClick: () -> Unit) = SettingsNavTile(title = "Export Logs", onClick = onClick)
@Composable fun ClearLogsTile(onClick: () -> Unit) = SettingsNavTile(title = "Clear Logs", onClick = onClick)
@Composable fun ClearLyricsCacheTile(onClick: () -> Unit) = SettingsNavTile(title = "Clear Lyrics Cache", onClick = onClick)

// Dashboard tiles
@Composable fun ReorderDashboardSectionsTile(onClick: () -> Unit) = SettingsNavTile(title = "Reorder Home Sections", onClick = onClick)
@Composable fun ShowRecentRowTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Show Recently Played", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ShowPlaylistsRowTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Show Playlists", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ShowAlbumsRowTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Show Albums", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ShowArtistsRowTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Show Artists", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ShowGenresRowTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Show Genres", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ShowCachedSongsTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Show Cached Songs", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ShowAlbumInQuickPicksTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Show Album in Quick Picks", checked = checked, onCheckedChange = onCheckedChange)

// Library tiles
@Composable fun AddFolderTile(onClick: () -> Unit) = SettingsNavTile(title = "Add Folder", onClick = onClick)
@Composable fun ExcludedFoldersTile(onClick: () -> Unit) = SettingsNavTile(title = "Excluded Folders", onClick = onClick)
@Composable fun RescanLibraryTile(onClick: () -> Unit) = SettingsNavTile(title = "Rescan Library", onClick = onClick)
@Composable fun ResetLibraryTile(onClick: () -> Unit) = SettingsNavTile(title = "Reset Library", onClick = onClick)
@Composable fun DownloadMissingArtworkTile(onClick: () -> Unit) = SettingsNavTile(title = "Download Missing Artwork", onClick = onClick)
@Composable fun ImportM3uPlaylistTile(onClick: () -> Unit) = SettingsNavTile(title = "Import Playlist", onClick = onClick)
@Composable fun GroupArtistByAlbumTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Group Artist by Album", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ShowAlbumNextToArtistTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Show Album Next to Artist", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun InternetModeTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Online Features", checked = checked, onCheckedChange = onCheckedChange)

// Theme / Appearance tiles
@Composable fun AccentColorTile(onClick: () -> Unit) = SettingsNavTile(title = "Accent Color", onClick = onClick)
@Composable fun CustomAccentColorTile(onClick: () -> Unit) = SettingsNavTile(title = "Custom Accent Color", onClick = onClick)
@Composable fun DynamicAccentColorTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Dynamic Accent Color", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun AccentVibrancyTile(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Accent Vibrancy", value = value, valueRange = 0f..1f, onValueChange = onValueChange)
@Composable fun AppBackgroundTile(onClick: () -> Unit) = SettingsNavTile(title = "App Background", onClick = onClick)
@Composable fun AppBlurStyleTile(onClick: () -> Unit) = SettingsNavTile(title = "Blur Style", onClick = onClick)
@Composable fun AppIconTile(onClick: () -> Unit) = SettingsNavTile(title = "App Icon", onClick = onClick)
@Composable fun SelectAvatarsTile(onClick: () -> Unit) = SettingsNavTile(title = "Avatar", onClick = onClick)
@Composable fun LanguageTile(onClick: () -> Unit) = SettingsNavTile(title = "Language", onClick = onClick)
@Composable fun UiScaleTile(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "UI Scale", value = value, valueRange = 0.8f..1.3f, onValueChange = onValueChange)
@Composable fun DisableBlurTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Disable Blur", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun AlwaysBlurSheetsTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Blur Bottom Sheets", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun BlurMusicBarTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Blur Music Bar", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun FrostedMusicBarTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Frosted Music Bar", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun FluidPlayerTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Slide Gesture", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun HapticFeedbackTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Haptic Feedback", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun HighRefreshRateTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "High Refresh Rate", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun KeepScreenAwakeTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Keep Screen Awake", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun MusicBarStyleTile(onClick: () -> Unit) = SettingsNavTile(title = "Music Bar Style", onClick = onClick)
@Composable fun NavbarStyleTile(onClick: () -> Unit) = SettingsNavTile(title = "Navigation Bar Style", onClick = onClick)
@Composable fun PageHeaderBlurTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Page Header Blur", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun StatusBarBlurTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Status Bar Blur", checked = checked, onCheckedChange = onCheckedChange)

// Blur & Darkness sliders
@Composable fun HeaderBlurIntensitySlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Header Blur", value = value, valueRange = 0f..50f, onValueChange = onValueChange)
@Composable fun LyricsBlurIntensitySlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Lyrics Blur", value = value, valueRange = 0f..50f, onValueChange = onValueChange)
@Composable fun MusicBarBlurIntensitySlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Music Bar Blur", value = value, valueRange = 0f..50f, onValueChange = onValueChange)
@Composable fun NavbarBlurIntensitySlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Navbar Blur", value = value, valueRange = 0f..50f, onValueChange = onValueChange)
@Composable fun PlayerBlurIntensitySlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Player Blur", value = value, valueRange = 0f..50f, onValueChange = onValueChange)
@Composable fun SheetBlurIntensitySlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Sheet Blur", value = value, valueRange = 0f..50f, onValueChange = onValueChange)
@Composable fun StatusBarBlurIntensitySlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Status Bar Blur", value = value, valueRange = 0f..50f, onValueChange = onValueChange)
@Composable fun HomeDarknessSlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Home Darkness", value = value, valueRange = 0f..1f, onValueChange = onValueChange)
@Composable fun LibraryDarknessSlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Library Darkness", value = value, valueRange = 0f..1f, onValueChange = onValueChange)
@Composable fun LyricsDarknessSlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Lyrics Darkness", value = value, valueRange = 0f..1f, onValueChange = onValueChange)
@Composable fun MusicDarknessSlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Music Darkness", value = value, valueRange = 0f..1f, onValueChange = onValueChange)
@Composable fun SongsDarknessSlider(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Songs Darkness", value = value, valueRange = 0f..1f, onValueChange = onValueChange)

// Font tiles
@Composable fun FontFamilySelectionTile(onClick: () -> Unit) = SettingsNavTile(title = "App Font", onClick = onClick)
@Composable fun FontWeightSelectionTile(onClick: () -> Unit) = SettingsNavTile(title = "Font Weight", onClick = onClick)
@Composable fun LetterSpacingTile(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Letter Spacing", value = value, valueRange = -10f..10f, onValueChange = onValueChange)
@Composable fun UseNewFontTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Use Custom Font", checked = checked, onCheckedChange = onCheckedChange)

// Lyrics appearance tiles
@Composable fun ActiveLyricsIntensityTile(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Active Lyrics Intensity", value = value, valueRange = 0f..1f, onValueChange = onValueChange)
@Composable fun DynamicColorActiveLyricsTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Dynamic Color Active Lyrics", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun InactiveLyricsOpacityTile(value: Float, onValueChange: (Float) -> Unit) = SettingsSliderTile(title = "Inactive Lyrics Opacity", value = value, valueRange = 0.1f..0.8f, onValueChange = onValueChange)
@Composable fun LyricsAlignmentTile(onClick: () -> Unit) = SettingsNavTile(title = "Lyrics Alignment", onClick = onClick)
@Composable fun LyricsBackgroundTile(onClick: () -> Unit) = SettingsNavTile(title = "Lyrics Background", onClick = onClick)
@Composable fun LyricsFollowPlayerBackgroundTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Follow Player Background", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun LyricsLineGroupingTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Group Lyrics Lines", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun LyricsRomanizationTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Lyrics Romanization", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun LyricsStyleTile(onClick: () -> Unit) = SettingsNavTile(title = "Lyrics Style", onClick = onClick)
@Composable fun LyricsTextPanelTile(onClick: () -> Unit) = SettingsNavTile(title = "Lyrics Text Panel", onClick = onClick)
@Composable fun LyricsTranslationTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Lyrics Translation", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun PlainTimestampsTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Show Plain Timestamps", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun SyncLyricsOfflineTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Sync Lyrics Offline", checked = checked, onCheckedChange = onCheckedChange)

// Player appearance tiles
@Composable fun AnimateBackgroundGradientTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Animated Background", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun AnimatePlayerGradientTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Animated Gradient", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ArtworkVisualizerTile(onClick: () -> Unit) = SettingsNavTile(title = "Artwork Visualizer", onClick = onClick)
@Composable fun EnablePlayerGradientTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Music Screen Gradient", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun LikeCelebrationAnimationTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Like Celebration", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun PlayerBackgroundTile(onClick: () -> Unit) = SettingsNavTile(title = "Player Background", onClick = onClick)
@Composable fun PlayerBlurStyleTile(onClick: () -> Unit) = SettingsNavTile(title = "Player Blur Style", onClick = onClick)
@Composable fun PlayerDynamicBackgroundTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Dynamic Background", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun PlayerLyricLineTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Lyrics Line Under Artwork", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun PlayerLyricLineTransitionTile(onClick: () -> Unit) = SettingsNavTile(title = "Line Change Animation", onClick = onClick)
@Composable fun PlayerStyleTile(onClick: () -> Unit) = SettingsNavTile(title = "Player Style", onClick = onClick)
@Composable fun ProgressBarStyleTile(onClick: () -> Unit) = SettingsNavTile(title = "Progress Bar Style", onClick = onClick)
@Composable fun QualityBadgeStyleTile(onClick: () -> Unit) = SettingsNavTile(title = "Quality Badge Style", onClick = onClick)
@Composable fun SegmentedUtilityButtonsTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Segmented Player Buttons", checked = checked, onCheckedChange = onCheckedChange)
@Composable fun ShowQualityBadgeTile(checked: Boolean, onCheckedChange: (Boolean) -> Unit) = SettingsSwitchTile(title = "Show Quality Badge", checked = checked, onCheckedChange = onCheckedChange)
