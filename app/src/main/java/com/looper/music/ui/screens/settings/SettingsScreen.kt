package com.looper.music.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.looper.music.R
import com.looper.music.core.services.GithubReleaseInfo
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.data.settings.AppSettingsState
import com.looper.music.platform.AudioSystemInfo
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.MainViewModel
import com.looper.music.ui.components.InfoCircleButton

object SupportUsSheetVisible {
    var shownThisSession: Boolean = false
}

private data class SettingsCategoryEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val svgAsset: String? = null,
)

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
    onOpenCategory: ((String, String) -> Unit)? = null,
    viewModel: MainViewModel? = null,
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
        onOpenCategory = onOpenCategory,
        viewModel = viewModel,
    )
}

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
    onOpenCategory: ((String, String) -> Unit)? = null,
    viewModel: MainViewModel? = null,
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
    var searchQuery by remember { mutableStateOf("") }
    var showDescriptions by remember { mutableStateOf(false) }
    var activeCategory by remember { mutableStateOf<Pair<String, String>?>(null) }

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
            viewModel = viewModel,
        )
        return
    }

    val openCat: (String, String) -> Unit = { id, title ->
        if (onOpenCategory != null) {
            onOpenCategory(id, title)
        } else {
            activeCategory = id to title
        }
    }

    val groups = listOf(
        listOf(
            SettingsCategoryEntry(
                id = "theme",
                title = stringResource(R.string.catPlayerInterface),
                subtitle = stringResource(R.string.catPlayerInterfaceDesc),
                icon = Icons.Rounded.Palette,
                svgAsset = AppIcons.settingsPalette,
            ),
            SettingsCategoryEntry(
                id = "now_playing",
                title = stringResource(R.string.nowPlaying),
                subtitle = stringResource(R.string.nowPlayingSettingsDesc),
                icon = Icons.Rounded.PlayCircleOutline,
            ),
            SettingsCategoryEntry(
                id = "lyrics",
                title = stringResource(R.string.lyrics),
                subtitle = stringResource(R.string.lyricsSettingsDesc),
                icon = Icons.Rounded.Mic,
            ),
        ),
        listOf(
            SettingsCategoryEntry(
                id = "audio_playback",
                title = stringResource(R.string.playbackAndAudio),
                subtitle = stringResource(R.string.playbackAudioSettingsDesc),
                icon = Icons.Rounded.GraphicEq,
            ),
            SettingsCategoryEntry(
                id = "online",
                title = stringResource(R.string.catNetwork),
                subtitle = stringResource(R.string.catNetworkDesc),
                icon = Icons.Rounded.Cloud,
            ),
            SettingsCategoryEntry(
                id = "library",
                title = stringResource(R.string.catMusicManagement),
                subtitle = stringResource(R.string.catMusicManagementDesc),
                icon = Icons.Rounded.LibraryMusic,
                svgAsset = AppIcons.settingsMusicManage,
            ),
        ),
        listOf(
            SettingsCategoryEntry(
                id = "playback",
                title = stringResource(R.string.catMisc),
                subtitle = stringResource(R.string.catMiscDesc),
                icon = Icons.Rounded.Tune,
                svgAsset = AppIcons.settingsGesture,
            ),
            SettingsCategoryEntry(
                id = "about",
                title = stringResource(R.string.catAbout),
                subtitle = latestRelease?.tag?.let { "Latest: $it" } ?: stringResource(R.string.catAboutDesc),
                icon = Icons.Rounded.Info,
                svgAsset = AppIcons.settingsInfo,
            ),
            SettingsCategoryEntry(
                id = "support_us",
                title = stringResource(R.string.supportUs),
                subtitle = stringResource(R.string.supportUsDesc),
                icon = Icons.Rounded.FavoriteBorder,
            ),
        ),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
        ) {
            // Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.s22,
                        top = AppSpacing.s12,
                        end = AppSpacing.s22,
                        bottom = AppSpacing.s12,
                    ),
            ) {
                IconButton(
                    onClick = {
                        TouchHaptics.light(view)
                        if (searchQuery.isNotBlank()) {
                            searchQuery = ""
                        } else {
                            onBack()
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterStart),
                ) {
                    AsyncImage(
                        model = "file:///android_asset/${AppIcons.settingsArrow}",
                        contentDescription = stringResource(R.string.back),
                        modifier = Modifier
                            .size(13.dp)
                            .rotate(-135f),
                    )
                }

                Text(
                    text = stringResource(R.string.settings),
                    style = AppFonts.settingsTextStyle(
                        assets = assets,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    ).copy(letterSpacing = (-0.36).sp),
                    modifier = Modifier.align(Alignment.Center),
                )

                InfoCircleButton(
                    onTap = {
                        TouchHaptics.light(view)
                        showDescriptions = !showDescriptions
                    },
                    tooltip = "Show descriptions",
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }

            // Search bar (height 55.dp, AppRadius.xl, AppColors.grey16)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s22)
                    .height(55.dp)
                    .clip(RoundedCornerShape(AppRadius.xl))
                    .background(AppColors.Grey16)
                    .padding(start = AppSpacing.s21, end = AppSpacing.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.settingsSearchShort),
                            style = AppFonts.settingsTextStyle(
                                assets = assets,
                                color = Color.White.copy(alpha = 0.20f),
                                fontSize = 16.sp,
                            ),
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        cursorBrush = SolidColor(Color.White),
                        textStyle = AppFonts.settingsTextStyle(
                            assets = assets,
                            color = Color.White,
                            fontSize = 16.sp,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                IconButton(
                    onClick = {
                        TouchHaptics.light(view)
                        if (searchQuery.isNotEmpty()) searchQuery = ""
                    },
                ) {
                    if (searchQuery.isEmpty()) {
                        AsyncImage(
                            model = "file:///android_asset/${AppIcons.settingsSearch}",
                            contentDescription = stringResource(R.string.search),
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.40f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(AppSpacing.s15))

            if (searchQuery.isNotBlank()) {
                SettingsSearchResultsList(
                    query = searchQuery,
                    settings = settings,
                    onResultClick = { result ->
                        openCat(result.categoryId, result.categoryTitle)
                    },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AppSpacing.s22,
                        end = AppSpacing.s22,
                        bottom = 140.dp,
                    ),
                ) {
                    items(groups.size) { groupIdx ->
                        val group = groups[groupIdx]
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = AppSpacing.s11)
                                .clip(RoundedCornerShape(AppRadius.xl))
                                .background(AppColors.Grey16),
                        ) {
                            group.forEachIndexed { idx, entry ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = AppColors.White5,
                                        modifier = Modifier.padding(horizontal = AppSpacing.s16),
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            TouchHaptics.light(view)
                                            openCat(entry.id, entry.title)
                                        }
                                        .padding(
                                            horizontal = AppSpacing.s18,
                                            vertical = if (showDescriptions) AppSpacing.s14 else 16.dp,
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (entry.svgAsset != null) {
                                        AsyncImage(
                                            model = "file:///android_asset/${entry.svgAsset}",
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = entry.icon,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(AppSpacing.s14))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = AppFonts.settingsTextStyle(
                                                assets = assets,
                                                color = Color.White,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                        )
                                        if (showDescriptions) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = entry.subtitle,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                style = AppFonts.settingsTextStyle(
                                                    assets = assets,
                                                    color = Color.White.copy(alpha = 0.45f),
                                                    fontSize = 12.sp,
                                                ),
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.35f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
