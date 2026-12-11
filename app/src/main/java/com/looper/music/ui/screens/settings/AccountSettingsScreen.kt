package com.looper.music.ui.screens.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.looper.music.BuildConfig
import com.looper.music.R
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.platform.TouchHaptics
import com.looper.music.ui.components.ScrollingText
import com.looper.music.ui.screens.settings.pickers.AvatarPickerSheet
import com.looper.music.ui.screens.settings.tiles.SettingsNavTile
import com.looper.music.ui.screens.settings.tiles.SettingsSectionHeader
import com.looper.music.ui.screens.settings.tiles.SettingsSwitchTile
import com.looper.music.ui.welcome.SetupBackground
import java.io.File

@Composable
fun AccountView(
    displayName: String,
    photoPath: String? = null,
    todayListenedMs: Long = 0L,
    onBack: () -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onOpenAnalyze: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAccountSettings: () -> Unit = {},
) {
    val view = LocalView.current
    val assets = LocalContext.current.assets
    val resolvedName = displayName.ifBlank { stringResource(R.string.accountDefaultName) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var draftName by remember(displayName) { mutableStateOf(displayName) }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text(stringResource(R.string.accountEditName)) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.accountNameHint)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDisplayNameChange(draftName.trim())
                        showEditNameDialog = false
                    },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    val cardColor = AppColors.Grey16
    val totalMinutes = (todayListenedMs / 60_000L).coerceAtLeast(0L)
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        SetupBackground(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(
                    start = AppSpacing.s22,
                    top = AppSpacing.s12,
                    end = AppSpacing.s22,
                    bottom = 140.dp,
                ),
            ) {
                item(key = "header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        IconButton(
                            onClick = {
                                TouchHaptics.light(view)
                                onBack()
                            },
                        ) {
                            AsyncImage(
                                model = "file:///android_asset/${AppIcons.settingsArrow}",
                                contentDescription = stringResource(R.string.back),
                                modifier = Modifier
                                    .size(13.dp)
                                    .rotate(-135f),
                            )
                        }
                        Spacer(Modifier.width(AppSpacing.s4))
                        Text(
                            text = stringResource(R.string.account),
                            style = AppFonts.settingsTextStyle(
                                assets = assets,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                            ).copy(letterSpacing = (-0.32).sp),
                        )
                    }
                    Spacer(Modifier.height(AppSpacing.s24))
                }

                item(key = "hero_card") {
                    val tag = "${stringResource(R.string.accountLooperTag, resolvedName)} • "
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(128.dp)
                            .clip(RoundedCornerShape(AppRadius.ml))
                            .background(cardColor),
                    ) {
                        // Tilted watermark
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .rotate(-30f),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            repeat(6) {
                                Text(
                                    text = "Looper Music   Looper Music   Looper Music",
                                    maxLines = 1,
                                    style = AppFonts.settingsTextStyle(
                                        assets = assets,
                                        color = Color.White.copy(alpha = 0.02f),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }

                        // Greeting row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 22.dp, top = 22.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ProfilePhoto(
                                photoPath = photoPath,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clickable {
                                        TouchHaptics.light(view)
                                        onOpenAccountSettings()
                                    },
                            )
                            Spacer(Modifier.width(AppSpacing.s14))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.accountHello),
                                    style = AppFonts.settingsTextStyle(
                                        assets = assets,
                                        color = Color.White.copy(alpha = 0.20f),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    ).copy(letterSpacing = (-0.6).sp),
                                )
                                Text(
                                    text = "$resolvedName!",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = AppFonts.settingsTextStyle(
                                        assets = assets,
                                        color = Color.White,
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 33.sp,
                                    ).copy(letterSpacing = (-0.6).sp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    TouchHaptics.light(view)
                                    draftName = displayName
                                    showEditNameDialog = true
                                },
                            ) {
                                AsyncImage(
                                    model = "file:///android_asset/${AppIcons.settingsEdit}",
                                    contentDescription = stringResource(R.string.accountEditName),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        // Bottom lime marquee strip
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(24.dp)
                                .background(AppColors.lime),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            ScrollingText(
                                text = tag.repeat(8),
                                style = AppFonts.settingsTextStyle(
                                    assets = assets,
                                    color = Color.Black.copy(alpha = 0.15f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                ).copy(letterSpacing = (-0.28).sp),
                            )
                        }
                    }
                    Spacer(Modifier.height(AppSpacing.s17))
                }

                item(key = "stats_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(128.dp),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s15),
                    ) {
                        AccountStatCard(
                            label = "${stringResource(R.string.accountViewStats)} >",
                            cardColor = cardColor,
                            onClick = {
                                TouchHaptics.light(view)
                                onOpenAnalyze()
                            },
                            modifier = Modifier
                                .weight(144f)
                                .fillMaxHeight(),
                        ) {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color.White)) {
                                        append("$hours")
                                    }
                                    withStyle(SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)) {
                                        append("h ")
                                    }
                                    withStyle(SpanStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color.White)) {
                                        append("$mins")
                                    }
                                    withStyle(SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)) {
                                        append("m")
                                    }
                                },
                                maxLines = 1,
                            )
                        }
                        AccountStatCard(
                            label = "${stringResource(R.string.accountVersionAbout)} >",
                            cardColor = cardColor,
                            onClick = {
                                TouchHaptics.light(view)
                                onOpenAbout()
                            },
                            modifier = Modifier
                                .weight(198f)
                                .fillMaxHeight(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = BuildConfig.VERSION_NAME,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = AppFonts.settingsTextStyle(
                                        assets = assets,
                                        color = Color.White,
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 36.sp,
                                    ),
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Spacer(Modifier.width(AppSpacing.s12))
                                AsyncImage(
                                    model = "file:///android_asset/${AppIcons.settingsForward}",
                                    contentDescription = null,
                                    modifier = Modifier.size(width = 38.dp, height = 27.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(26.dp))
                }

                item(key = "settings_title") {
                    Text(
                        text = stringResource(R.string.settings),
                        style = AppFonts.settingsTextStyle(
                            assets = assets,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        ).copy(letterSpacing = (-0.32).sp),
                        modifier = Modifier.padding(start = 1.dp, bottom = AppSpacing.s12),
                    )
                }

                item(key = "open_settings") {
                    AccountNavRow(
                        title = "${stringResource(R.string.accountOpenSettings)} >",
                        svgAsset = AppIcons.settingsGear,
                        cardColor = cardColor,
                        onClick = {
                            TouchHaptics.light(view)
                            onOpenSettings()
                        },
                    )
                    Spacer(Modifier.height(AppSpacing.s12))
                }

                item(key = "account_settings") {
                    AccountNavRow(
                        title = "${stringResource(R.string.accountSettings)} >",
                        svgAsset = AppIcons.settingsUserCircle,
                        cardColor = cardColor,
                        onClick = {
                            TouchHaptics.light(view)
                            onOpenAccountSettings()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountStatCard(
    label: String,
    cardColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val assets = LocalContext.current.assets
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(AppRadius.ml))
            .background(cardColor)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AppFonts.settingsTextStyle(
                assets = assets,
                color = Color.White.copy(alpha = 0.30f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
            modifier = Modifier.padding(
                start = AppSpacing.s18,
                top = AppSpacing.s16,
                end = AppSpacing.s12,
                bottom = AppSpacing.s14,
            ),
        )
        HorizontalDivider(thickness = 1.dp, color = AppColors.White5)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s18),
            contentAlignment = Alignment.CenterStart,
        ) {
            content()
        }
    }
}

@Composable
private fun AccountNavRow(
    title: String,
    svgAsset: String,
    cardColor: Color,
    onClick: () -> Unit,
) {
    val assets = LocalContext.current.assets
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(AppRadius.ml))
            .background(cardColor)
            .clickable(onClick = onClick)
            .padding(start = AppSpacing.s18, end = AppSpacing.s16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AppFonts.settingsTextStyle(
                assets = assets,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ).copy(letterSpacing = (-0.32).sp),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(AppSpacing.s12))
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(AppRadius.sm))
                .background(AppColors.White8),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = "file:///android_asset/$svgAsset",
                contentDescription = null,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
fun ProfilePhoto(
    photoPath: String?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(RoundedCornerShape(AppRadius.sm))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (!photoPath.isNullOrBlank()) {
            val model: Any = if (photoPath.startsWith("http")) photoPath else File(photoPath)
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.White)
        }
    }
}

@Composable
fun ProfilePhotoTile(
    photoPath: String?,
    onClick: () -> Unit,
) {
    com.looper.music.ui.screens.settings.tiles.SettingsNavTile(
        title = "Profile photo",
        subtitle = "Pick any image from your device",
        icon = Icons.Rounded.Person,
        onClick = onClick,
    )
}

@Composable
fun HeaderProfilePhotoTile(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    com.looper.music.ui.screens.settings.tiles.SettingsSwitchTile(
        title = "Photo in Top Bars",
        subtitle = "Show your profile photo on Home, Songs and Library",
        checked = checked,
        onCheckedChange = onCheckedChange,
    )
}

@Composable
fun AccountNameTile(
    userName: String,
    onClick: () -> Unit,
) {
    com.looper.music.ui.screens.settings.tiles.SettingsNavTile(
        title = "Your name",
        subtitle = userName.ifBlank { "Shown on your account screen" },
        icon = Icons.Rounded.Edit,
        onClick = onClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSettingsScreen(
    displayName: String,
    avatarId: String,
    avatarDynamicColor: Boolean,
    headerProfilePhoto: Boolean,
    onBack: () -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onAvatarChange: (String) -> Unit,
    onAvatarDynamicColorChange: (Boolean) -> Unit,
    onHeaderProfilePhotoChange: (Boolean) -> Unit,
    onOpenAccountManagement: () -> Unit,
) {
    val assets = LocalContext.current.assets
    var showAvatarSheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Account",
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                        .clickable { showAvatarSheet = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = "Avatar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp),
                    )
                }
                Text(
                    text = "Tap to change avatar ($avatarId)",
                    style = AppFonts.settingsTextStyle(
                        assets,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = onDisplayNameChange,
                    label = { Text("Display Name", style = AppFonts.settingsTextStyle(assets, fontSize = 12.sp)) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    singleLine = true,
                    textStyle = AppFonts.settingsTextStyle(assets, fontSize = 15.sp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            SettingsSectionHeader("Header & Avatar")
            SettingsSwitchTile(
                title = "Show Profile Photo in Header",
                subtitle = "Display your avatar in the top-right corner of Home",
                icon = Icons.Rounded.AccountCircle,
                checked = headerProfilePhoto,
                onCheckedChange = onHeaderProfilePhotoChange,
            )
            SettingsNavTile(
                title = "Choose Avatar",
                subtitle = "10 built-in avatars with optional dynamic accent color",
                icon = Icons.Rounded.Person,
                onClick = { showAvatarSheet = true },
            )

            SettingsSectionHeader("YouTube Music & Sync")
            SettingsNavTile(
                title = "Account Management",
                subtitle = "Sign in with Google / MicroG, sync library & playlists",
                icon = Icons.Rounded.ManageAccounts,
                onClick = onOpenAccountManagement,
            )
            Spacer(modifier = Modifier.height(AppSpacing.xl))
        }
    }

    if (showAvatarSheet) {
        AvatarPickerSheet(
            currentAvatarId = avatarId,
            avatarDynamicColor = avatarDynamicColor,
            onSelectAvatar = onAvatarChange,
            onToggleDynamicColor = onAvatarDynamicColorChange,
            onDismiss = { showAvatarSheet = false },
        )
    }
}
