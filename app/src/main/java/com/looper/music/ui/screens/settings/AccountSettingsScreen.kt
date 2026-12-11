package com.looper.music.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppSpacing
import com.looper.music.ui.screens.settings.pickers.AvatarPickerSheet
import com.looper.music.ui.screens.settings.tiles.SettingsNavTile
import com.looper.music.ui.screens.settings.tiles.SettingsSectionHeader
import com.looper.music.ui.screens.settings.tiles.SettingsSwitchTile

@Composable
fun AccountView(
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
    AccountSettingsScreen(
        displayName = displayName,
        avatarId = avatarId,
        avatarDynamicColor = avatarDynamicColor,
        headerProfilePhoto = headerProfilePhoto,
        onBack = onBack,
        onDisplayNameChange = onDisplayNameChange,
        onAvatarChange = onAvatarChange,
        onAvatarDynamicColorChange = onAvatarDynamicColorChange,
        onHeaderProfilePhotoChange = onHeaderProfilePhotoChange,
        onOpenAccountManagement = onOpenAccountManagement,
    )
}

@Composable
fun ProfilePhoto(
    photoPath: String?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Person, contentDescription = null)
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
