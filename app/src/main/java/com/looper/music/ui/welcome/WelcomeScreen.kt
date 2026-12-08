package com.looper.music.ui.welcome

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import com.looper.music.BuildConfig
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.core.theme.AppAssets
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.LooperAssetIcon

enum class WelcomeStep {
    WELCOME,
    PERMISSIONS,
    COMMUNITY,
    TASTE,
    DONE,
}

private data class WelcomeLocale(val code: String?, val label: String)

private val kWelcomeLocales = listOf(
    WelcomeLocale(null, "System Default"),
    WelcomeLocale("en", "English"),
    WelcomeLocale("es", "Español"),
    WelcomeLocale("fr", "Français"),
    WelcomeLocale("de", "Deutsch"),
    WelcomeLocale("pt", "Português"),
    WelcomeLocale("ru", "Русский"),
    WelcomeLocale("it", "Italiano"),
    WelcomeLocale("zh", "中文"),
    WelcomeLocale("ja", "日本語"),
    WelcomeLocale("ko", "한국어"),
    WelcomeLocale("ar", "العربية"),
    WelcomeLocale("tr", "Türkçe"),
    WelcomeLocale("nl", "Nederlands"),
    WelcomeLocale("hi", "हिन्दी"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WelcomeScreen(
    jsonStore: AppJsonStore? = null,
    isGithubFlavor: Boolean = true,
    selectedLocaleCode: String? = null,
    onSelectLocale: (String?) -> Unit = {},
    onEnableOnlineAndScan: () -> Unit = {},
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    var step by remember { mutableStateOf(WelcomeStep.WELCOME) }
    var reverseTransition by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }

    fun goTo(next: WelcomeStep) {
        reverseTransition = next.ordinal < step.ordinal
        step = next
    }

    var notificationsGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var audioGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    var allFilesGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                true
            }
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> notificationsGranted = granted }

    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> audioGranted = granted }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    SetupExitTransition(
        exiting = exiting,
        onExited = onComplete,
        modifier = modifier,
    ) {
        SetupBackground {
            SetupSwitcher(
                targetState = step,
                reverse = reverseTransition,
                modifier = Modifier.fillMaxSize(),
            ) { currentStep ->
                when (currentStep) {
                    WelcomeStep.WELCOME -> {
                        SetupPage(
                            step = "Step 1 of 6",
                            bottom = {
                                SetupBottomBar(
                                    label = "Begin",
                                    leadingIcon = Icons.Rounded.Translate,
                                    onBack = { showLanguageSheet = true },
                                    onNext = { goTo(WelcomeStep.PERMISSIONS) },
                                )
                            },
                        ) {
                            AboutHeroCard(
                                onClick = { openUrl("https://github.com/devvlooper/looper_music") },
                            )
                        }
                    }

                    WelcomeStep.PERMISSIONS -> {
                        SetupPage(
                            step = "Step 2 of 6",
                            title = "Permissions",
                            description = "Grant access so Looper can scan your audio files and show playback controls.",
                            bottom = {
                                SetupBottomBar(
                                    label = "Continue",
                                    onBack = { goTo(WelcomeStep.WELCOME) },
                                    skipLabel = "Skip",
                                    onSkip = {
                                        onEnableOnlineAndScan()
                                        goTo(WelcomeStep.COMMUNITY)
                                    },
                                    onNext = {
                                        onEnableOnlineAndScan()
                                        goTo(WelcomeStep.COMMUNITY)
                                    },
                                )
                            },
                        ) {
                            SetupCard {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    SetupRow(
                                        title = "Notifications",
                                        description = "Playback controls & download progress",
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Notifications,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        trailing = { SetupCheck(checked = notificationsGranted) },
                                        filled = notificationsGranted,
                                        onClick = if (notificationsGranted) null else {
                                            { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                                        },
                                    )
                                }

                                SetupRow(
                                    title = "Music & Audio",
                                    description = "Scan local songs, albums, and folders",
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    trailing = { SetupCheck(checked = audioGranted) },
                                    filled = audioGranted,
                                    onClick = if (audioGranted) null else {
                                        { audioLauncher.launch(audioPermission) }
                                    },
                                )

                                if (isGithubFlavor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    SetupRow(
                                        title = "All Files Access",
                                        description = "Optional: scan custom folders & lyrics",
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Description,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        trailing = { SetupCheck(checked = allFilesGranted) },
                                        filled = allFilesGranted,
                                        onClick = if (allFilesGranted) null else {
                                            {
                                                val intent = Intent(
                                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                                    Uri.parse("package:${context.packageName}"),
                                                )
                                                runCatching { context.startActivity(intent) }
                                                allFilesGranted = Environment.isExternalStorageManager()
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    WelcomeStep.COMMUNITY -> {
                        SetupPage(
                            step = "Step 3 of 6",
                            title = "Community",
                            description = "Looper is open-source. Follow updates, report bugs, or support development.",
                            bottom = {
                                SetupBottomBar(
                                    label = "Continue",
                                    onBack = { goTo(WelcomeStep.PERMISSIONS) },
                                    onNext = { goTo(WelcomeStep.TASTE) },
                                )
                            },
                        ) {
                            SetupCard {
                                SetupRow(
                                    title = "Star on GitHub",
                                    description = "github.com/devvlooper/looper_music",
                                    trailing = {
                                        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Star,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp),
                                            )
                                        }
                                    },
                                    onClick = { openUrl("https://github.com/devvlooper/looper_music") },
                                )
                                SetupRow(
                                    title = "Join Telegram",
                                    description = "Release notes & community chat",
                                    trailing = {
                                        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    },
                                    onClick = { openUrl("https://t.me/loopermusic") },
                                )
                                SetupRow(
                                    title = "Support on Ko-fi",
                                    description = "Help keep Looper independent",
                                    trailing = {
                                        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.LocalCafe,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    },
                                    onClick = { openUrl("https://ko-fi.com/devvlooper") },
                                )
                            }
                        }
                    }

                    WelcomeStep.TASTE -> {
                        TasteSetupScreen(
                            jsonStore = jsonStore,
                            steps = "Step 4 of 6" to "Step 5 of 6",
                            onBack = { goTo(WelcomeStep.COMMUNITY) },
                            onDone = { goTo(WelcomeStep.DONE) },
                        )
                    }

                    WelcomeStep.DONE -> {
                        SetupPage(
                            step = "Step 6 of 6",
                            expand = true,
                            bottom = {
                                SetupBottomBar(
                                    label = "Start listening",
                                    onNext = { exiting = true },
                                )
                            },
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.Start,
                            ) {
                                Spacer(Modifier.weight(3f))
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SetupDoneBadge()
                                }
                                Spacer(Modifier.weight(4f))
                                Text(
                                    text = "You're all set",
                                    style = setupTitleStyle(),
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = "Your library is scanning in the background.",
                                    style = setupBody(),
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLanguageSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLanguageSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = kSetupCard,
            contentColor = Color.White,
            shape = AppRadius.sheetTop,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
            ) {
                Text(
                    text = "Language",
                    style = setupBody(size = 20f, color = Color.White),
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                ) {
                    items(kWelcomeLocales) { locale ->
                        val isSelected = locale.code == selectedLocaleCode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadius.lg))
                                .clickable {
                                    onSelectLocale(locale.code)
                                    showLanguageSheet = false
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = locale.label,
                                style = setupBody(size = 16f, color = Color.White),
                                modifier = Modifier.weight(1f),
                            )
                            SetupCheck(checked = isSelected)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutHeroCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val version = BuildConfig.VERSION_NAME
    val patternPainter = rememberAsyncImagePainter(
        model = ImageRequest.Builder(context)
            .data("file:///android_asset/${AppAssets.aboutPattern}")
            .build(),
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(212.dp)
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(
                brush = Brush.linearGradient(
                    0.128f to AppColors.Grey10,
                    0.496f to AppColors.Grey18,
                    0.872f to Color(0xFF131313),
                    start = Offset(Float.POSITIVE_INFINITY, 0f),
                    end = Offset(0f, Float.POSITIVE_INFINITY),
                ),
            )
            .clickable(onClick = onClick),
    ) {
        Image(
            painter = patternPainter,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.08f,
            modifier = Modifier
                .fillMaxSize()
                .rotate(-30.55f),
        )

        LooperAssetIcon(
            assetPath = AppAssets.aboutCurve,
            tint = Color.Unspecified,
            size = 140.dp,
            modifier = Modifier.offset(x = (-8).dp, y = (-19.64).dp),
        )

        Box(
            modifier = Modifier
                .offset(x = 26.dp, y = 135.dp)
                .size(7.dp)
                .clip(RoundedCornerShape(AppRadius.xs))
                .background(AppColors.GreyD9),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 28.dp, top = 29.dp, end = 28.dp, bottom = 26.dp),
        ) {
            LooperAssetIcon(
                assetPath = AppAssets.aboutMark,
                tint = Color.Unspecified,
                modifier = Modifier.width(46.dp).height(33.dp),
            )
            Spacer(Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 3.dp)
                        .width(2.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(0.4.dp))
                        .background(AppColors.Lime),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "Looper Music",
                    style = TextStyle(
                        fontFamily = AppFonts.family(AppFonts.JETBRAINS_MONO),
                        fontSize = 16.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.48).sp,
                        color = Color.White,
                    ),
                )
                Spacer(Modifier.weight(1f))
                if (version.isNotEmpty()) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontFamily = AppFonts.family(AppFonts.DM_SANS),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                ),
                            ) {
                                append("v")
                            }
                            withStyle(
                                SpanStyle(
                                    fontFamily = AppFonts.family(AppFonts.DM_SANS),
                                    fontSize = 40.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                ),
                            ) {
                                append(version)
                            }
                        },
                        lineHeight = 40.sp,
                    )
                }
            }
        }
    }
}
