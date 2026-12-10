package com.looper.music.ui.welcome

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.looper.music.BuildConfig
import com.looper.music.ForceWelcome
import com.looper.music.R
import com.looper.music.core.defaults.AppLinks
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.core.theme.AppAssets
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppIcons
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperAssetIcon
import com.looper.music.core.theme.rememberReducedMotion
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import com.looper.music.data.scanner.LibraryScanner
import com.looper.music.data.scanner.StorageAccess
import com.looper.music.data.settings.SettingsRepository
import com.looper.music.features.online.OnlineApi
import com.looper.music.ui.sheets.AppBottomSheet
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WelcomeEntryPoint {
    fun jsonStore(): AppJsonStore
    fun songDao(): SongDao
    fun onlineApi(): OnlineApi
    fun settingsRepository(): SettingsRepository
    fun libraryScanner(): LibraryScanner
    fun forceWelcome(): ForceWelcome
}

/**
 * Determines whether first-run welcome onboarding can be bypassed on startup.
 * Skips [WelcomeScreen] only when `!forceWelcome` and any of:
 * - `onlineSettings.enabled == true` / `welcomeCompleted == true`
 * - `settings.libraryFolders.isNotEmpty()`
 * - Up to 5 existing [SongEntity] paths exist on disk.
 */
class WelcomeBypassed(initialValue: Boolean = false) {
    private val _state = MutableStateFlow(initialValue)
    val state: StateFlow<Boolean> = _state.asStateFlow()

    val value: Boolean get() = _state.value

    fun set(value: Boolean) {
        _state.value = value
    }

    companion object {
        fun evaluate(
            forceWelcome: Boolean,
            welcomeCompleted: Boolean = false,
            onlineEnabled: Boolean = false,
            libraryFolders: List<String> = emptyList(),
            songs: List<SongEntity> = emptyList(),
        ): Boolean {
            if (forceWelcome) return false
            if (welcomeCompleted || onlineEnabled) return true
            if (songs.isEmpty()) return libraryFolders.isNotEmpty()
            return runCatching {
                val checkCount = min(songs.size, 5)
                for (i in 0 until checkCount) {
                    if (File(songs[i].path).exists()) return true
                }
                false
            }.getOrDefault(false)
        }
    }
}

enum class WelcomeStep {
    WELCOME,
    PERMISSIONS,
    COMMUNITY,
    TASTE,
    DONE,
}

private data class WelcomeLocale(val code: String, val label: String?)

private val kWelcomeLocales = listOf(
    WelcomeLocale("", null),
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

private val welcomeJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * First-run setup: welcome, permissions, community, taste (genres + artists),
 * done. The library scan runs quietly in the background from the moment
 * permissions are granted, so there is no loading screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WelcomeScreen(
    jsonStore: AppJsonStore? = null,
    isGithubFlavor: Boolean = BuildConfig.IS_GITHUB_FLAVOR,
    selectedLocaleCode: String? = null,
    onSelectLocale: ((String?) -> Unit)? = null,
    onEnableOnlineAndScan: (() -> Unit)? = null,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val entryPoint = remember(context.applicationContext) {
        runCatching {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                WelcomeEntryPoint::class.java,
            )
        }.getOrNull()
    }
    val resolvedJsonStore = jsonStore ?: entryPoint?.jsonStore()
    val settingsRepo = entryPoint?.settingsRepository()
    val libraryScanner = entryPoint?.libraryScanner()
    val forceWelcome = entryPoint?.forceWelcome()

    val persistedSettings = settingsRepo?.settings?.collectAsState(initial = null)?.value
    val activeLocaleCode = selectedLocaleCode ?: persistedSettings?.language ?: ""

    var step by remember { mutableStateOf(WelcomeStep.WELCOME) }
    var reverseTransition by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var scanStarted by remember { mutableStateOf(false) }

    fun goTo(next: WelcomeStep) {
        reverseTransition = next.ordinal < step.ordinal
        step = next
    }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    fun isNotificationGranted(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun isAudioGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED

    fun isAllFilesGranted(): Boolean = StorageAccess.hasAllFilesAccess(context)

    val canOfferAllFiles = isGithubFlavor && StorageAccess.canOfferAllFilesAccess(context)

    var notificationsGranted by remember { mutableStateOf(isNotificationGranted()) }
    var audioGranted by remember { mutableStateOf(isAudioGranted()) }
    var allFilesGranted by remember { mutableStateOf(isAllFilesGranted()) }
    val permissionGranted = audioGranted || allFilesGranted

    fun checkPermissionStatus() {
        notificationsGranted = isNotificationGranted()
        audioGranted = isAudioGranted()
        allFilesGranted = isAllFilesGranted()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                checkPermissionStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var pendingNotifDeferred by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    var pendingAudioDeferred by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsGranted = granted
        pendingNotifDeferred?.complete(granted)
        pendingNotifDeferred = null
    }

    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        audioGranted = granted
        pendingAudioDeferred?.complete(granted)
        pendingAudioDeferred = null
    }

    suspend fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            notificationsGranted = true
            return
        }
        val deferred = CompletableDeferred<Boolean>()
        pendingNotifDeferred = deferred
        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        val granted = deferred.await()
        if (!granted) {
            val activity = context as? Activity
            val canShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.POST_NOTIFICATIONS,
                )
            if (!canShowRationale) {
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}"),
                        ),
                    )
                }
            }
        }
        checkPermissionStatus()
    }

    suspend fun requestAudioPermission() {
        val deferred = CompletableDeferred<Boolean>()
        pendingAudioDeferred = deferred
        audioLauncher.launch(audioPermission)
        deferred.await()
        checkPermissionStatus()
    }

    fun requestAllFilesPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val perApp = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            )
            val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            runCatching { context.startActivity(perApp) }
                .onFailure { runCatching { context.startActivity(fallback) } }
        }
        checkPermissionStatus()
    }

    suspend fun enableOnline() {
        forceWelcome?.set(true)
        if (settingsRepo != null) {
            settingsRepo.updateEnableInternet(true)
            settingsRepo.updateOnlineEnabled(true)
        }
        onEnableOnlineAndScan?.invoke()
    }

    fun triggerDetachedScan() {
        if (scanStarted) return
        scanStarted = true
        scope.launch {
            libraryScanner?.scanDeviceLibrary()
        }
    }

    suspend fun continueFromPermissions() {
        if (!permissionGranted) {
            requestAudioPermission()
        }
        if (!notificationsGranted) {
            requestNotificationPermission()
            if (!notificationsGranted) {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    context.getString(R.string.notificationPermissionRequired),
                )
                return
            }
        }
        if (audioGranted || allFilesGranted) {
            triggerDetachedScan()
        }
        enableOnline()
        goTo(WelcomeStep.COMMUNITY)
    }

    suspend fun skipPermissions() {
        if (audioGranted || allFilesGranted) {
            triggerDetachedScan()
        }
        enableOnline()
        goTo(WelcomeStep.COMMUNITY)
    }

    fun finish() {
        if (exiting) return
        scope.launch {
            val store = resolvedJsonStore
            if (store != null) {
                val raw = store.getString(AppJsonStore.Keys.ONLINE_TASTE)
                val existing = if (!raw.isNullOrBlank()) {
                    runCatching { welcomeJson.decodeFromString<OnlineTasteProfile>(raw) }.getOrNull()
                } else {
                    null
                } ?: OnlineTasteProfile()
                if (!existing.seen) {
                    store.putString(
                        AppJsonStore.Keys.ONLINE_TASTE,
                        welcomeJson.encodeToString(existing.copy(seen = true)),
                    )
                }
            }
            exiting = true
        }
    }

    fun openUrl(url: String) {
        if (url.isEmpty()) return
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    BackHandler(enabled = step != WelcomeStep.WELCOME && step != WelcomeStep.TASTE) {
        goTo(WelcomeStep.entries[step.ordinal - 1])
    }

    SetupExitTransition(
        exiting = exiting,
        onExited = {
            forceWelcome?.set(false)
            onComplete()
        },
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            SetupBackground {
                SetupSwitcher(
                    targetState = step,
                    reverse = reverseTransition,
                    modifier = Modifier.fillMaxSize(),
                ) { currentStep ->
                    when (currentStep) {
                        WelcomeStep.WELCOME -> {
                            SetupPage(
                                step = stringResource(R.string.setupStep, 1),
                                bottom = {
                                    SetupBottomBar(
                                        label = stringResource(R.string.setupBegin),
                                        leadingIcon = Icons.Rounded.Translate,
                                        onBack = { showLanguageSheet = true },
                                        onNext = { goTo(WelcomeStep.PERMISSIONS) },
                                    )
                                },
                            ) {
                                AboutHeroCard(
                                    onClick = { openUrl(AppLinks.GITHUB_REPO) },
                                )
                            }
                        }

                        WelcomeStep.PERMISSIONS -> {
                            SetupPage(
                                step = stringResource(R.string.setupStep, 2),
                                title = stringResource(R.string.setupPermissionsTitle),
                                description = stringResource(R.string.setupPermissionsDesc),
                                bottom = {
                                    SetupBottomBar(
                                        label = stringResource(R.string.setupContinue),
                                        onBack = { goTo(WelcomeStep.WELCOME) },
                                        skipLabel = stringResource(R.string.tasteSkip),
                                        onSkip = { scope.launch { skipPermissions() } },
                                        onNext = { scope.launch { continueFromPermissions() } },
                                    )
                                },
                            ) {
                                SetupCard {
                                    SetupRow(
                                        title = stringResource(R.string.setupNotifications),
                                        description = stringResource(R.string.welcomeNotificationDesc),
                                        icon = {
                                            LooperAssetIcon(
                                                assetPath = AppIcons.appNotification,
                                                size = 16.dp,
                                                tint = Color.White,
                                            )
                                        },
                                        trailing = { SetupCheck(checked = notificationsGranted) },
                                        filled = notificationsGranted,
                                        onClick = if (notificationsGranted) null else {
                                            { scope.launch { requestNotificationPermission() } }
                                        },
                                    )

                                    SetupRow(
                                        title = stringResource(R.string.setupMusicAudio),
                                        description = stringResource(R.string.welcomeMusicAudioDesc),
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
                                            { scope.launch { requestAudioPermission() } }
                                        },
                                    )

                                    if (canOfferAllFiles) {
                                        SetupRow(
                                            title = stringResource(R.string.setupAllFiles),
                                            description = stringResource(R.string.welcomeAllFilesDesc),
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
                                                { requestAllFilesPermission() }
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        WelcomeStep.COMMUNITY -> {
                            SetupPage(
                                step = stringResource(R.string.setupStep, 3),
                                title = stringResource(R.string.setupCommunityTitle),
                                description = stringResource(R.string.setupCommunityDesc),
                                bottom = {
                                    SetupBottomBar(
                                        label = stringResource(R.string.setupContinue),
                                        onBack = { goTo(WelcomeStep.PERMISSIONS) },
                                        onNext = { goTo(WelcomeStep.TASTE) },
                                    )
                                },
                            ) {
                                SetupCard {
                                    SetupRow(
                                        title = stringResource(R.string.setupStarGithub),
                                        description = stringResource(R.string.setupStarGithubDesc),
                                        trailing = {
                                            Box(Modifier.width(AppSpacing.s24), contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Star,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(24.dp),
                                                )
                                            }
                                        },
                                        onClick = { openUrl(AppLinks.GITHUB_REPO) },
                                    )
                                    SetupRow(
                                        title = stringResource(R.string.setupTelegram),
                                        description = stringResource(R.string.setupTelegramDesc),
                                        trailing = {
                                            Box(Modifier.width(AppSpacing.s24), contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        },
                                        onClick = { openUrl(AppLinks.SOCIAL_TELEGRAM) },
                                    )
                                    if (AppLinks.UPI.isNotEmpty()) {
                                        SetupRow(
                                            title = stringResource(R.string.setupUpi),
                                            description = stringResource(R.string.setupUpiDesc),
                                            trailing = {
                                                Box(Modifier.width(AppSpacing.s24), contentAlignment = Alignment.Center) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(AppRadius.xxs))
                                                            .background(Color.White)
                                                            .padding(horizontal = AppSpacing.s3, vertical = 1.dp),
                                                    ) {
                                                        Text(
                                                            text = "UPI",
                                                            style = TextStyle(
                                                                fontSize = 8.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = Color.Black,
                                                            ),
                                                        )
                                                    }
                                                }
                                            },
                                            onClick = { openUrl(AppLinks.UPI) },
                                        )
                                    }
                                    SetupRow(
                                        title = stringResource(R.string.setupKofi),
                                        description = stringResource(R.string.setupKofiDesc),
                                        trailing = {
                                            Box(Modifier.width(AppSpacing.s24), contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.LocalCafe,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        },
                                        onClick = { openUrl(AppLinks.KO_FI) },
                                    )
                                }
                            }
                        }

                        WelcomeStep.TASTE -> {
                            TasteSetupScreen(
                                jsonStore = resolvedJsonStore,
                                steps = stringResource(R.string.setupStep, 4) to stringResource(R.string.setupStep, 5),
                                startOnArtists = reverseTransition,
                                onBack = { goTo(WelcomeStep.COMMUNITY) },
                                onDone = { goTo(WelcomeStep.DONE) },
                            )
                        }

                        WelcomeStep.DONE -> {
                            SetupPage(
                                step = stringResource(R.string.setupStep, 6),
                                expand = true,
                                bottom = {
                                    SetupBottomBar(
                                        label = stringResource(R.string.setupStartListening),
                                        onNext = { finish() },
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
                                        text = stringResource(R.string.setupDoneTitle),
                                        style = setupTitleStyle(),
                                        modifier = Modifier.padding(horizontal = AppSpacing.s12),
                                    )
                                    Spacer(Modifier.height(AppSpacing.s14))
                                    Text(
                                        text = stringResource(R.string.setupDoneDesc),
                                        style = setupBody(),
                                        modifier = Modifier.padding(horizontal = AppSpacing.s12),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 104.dp),
            )
        }
    }

    if (showLanguageSheet) {
        val screenHeight = LocalConfiguration.current.screenHeightDp.dp
        AppBottomSheet(
            onDismissRequest = { showLanguageSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = kSetupCard,
            showDragHandle = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.7f)
                    .padding(
                        start = AppSpacing.s12,
                        top = AppSpacing.s20,
                        end = AppSpacing.s12,
                        bottom = AppSpacing.s24,
                    ),
            ) {
                Text(
                    text = stringResource(R.string.language),
                    style = setupBody(size = 20f, color = Color.White),
                    modifier = Modifier.padding(
                        start = AppSpacing.s12,
                        end = AppSpacing.s12,
                        bottom = AppSpacing.s12,
                    ),
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(kWelcomeLocales) { locale ->
                        val isSelected = locale.code == activeLocaleCode
                        val label = locale.label ?: stringResource(R.string.systemDefault)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadius.lg))
                                .clickable {
                                    if (onSelectLocale != null) {
                                        onSelectLocale(locale.code.ifEmpty { null })
                                    }
                                    if (settingsRepo != null) {
                                        scope.launch { settingsRepo.updateLanguage(locale.code) }
                                    }
                                    showLanguageSheet = false
                                }
                                .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s14),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = label,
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
    val version = BuildConfig.VERSION_NAME

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(212.dp)
            .clip(RoundedCornerShape(AppRadius.xl))
            .drawWithCache {
                val gradient = Brush.linearGradient(
                    0.128f to AppColors.Grey10,
                    0.496f to AppColors.Grey18,
                    0.872f to Color(0xFF131313),
                    start = Offset(size.width, 0f),
                    end = Offset(0f, size.height),
                )
                onDrawBehind {
                    drawRect(brush = gradient)
                }
            }
            .clickable(onClick = onClick),
    ) {
        AboutScrollingPattern(modifier = Modifier.fillMaxSize())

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
                .padding(start = AppSpacing.s28, top = 29.dp, end = AppSpacing.s28, bottom = 26.dp),
        ) {
            LooperAssetIcon(
                assetPath = AppAssets.aboutMark,
                tint = Color.Unspecified,
                modifier = Modifier
                    .width(46.dp)
                    .height(33.dp),
            )
            Spacer(Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = AppSpacing.s3)
                        .width(2.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(0.4.dp))
                        .background(AppColors.Lime),
                )
                Spacer(Modifier.width(AppSpacing.s3))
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

/**
 * Animated alternating diagonal marquee texture for [AboutHeroCard]
 * (`about_pattern.png` tiled in alternating forward/backward rows rotated `-30.55` deg).
 */
@Composable
private fun AboutScrollingPattern(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val reducedMotion = rememberReducedMotion()

    val bitmap = remember(context) {
        runCatching {
            context.assets.open(AppAssets.aboutPattern).use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.getOrNull()
    } ?: return

    val progress by if (reducedMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val transition = rememberInfiniteTransition(label = "aboutPatternMarquee")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "marqueeProgress",
        )
    }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val rad = 30.55 * PI / 180.0
        val cosT = cos(rad).toFloat()
        val sinT = sin(rad).toFloat()
        val w = maxWidth.value
        val h = maxHeight.value
        val boxW = (w * cosT + h * sinT) + 60f
        val boxH = (w * sinT + h * cosT) + 60f

        val patternScale = 1.064089f * density.density
        val tileWidthPx = 114f * patternScale
        val rowHeightPx = 20f * patternScale
        val staggerPx = 37f * patternScale
        val srcOffset = IntOffset(38, 0)
        val srcSize = IntSize(114, 20)

        Canvas(
            modifier = Modifier
                .requiredSize(boxW.dp, boxH.dp)
                .graphicsLayer { rotationZ = -30.55f },
        ) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val rowCount = ceil(size.height / rowHeightPx).toInt() + 1
            for (i in 0 until rowCount) {
                val y = i * rowHeightPx
                val dx = if (i % 2 == 0) {
                    (progress * tileWidthPx) % tileWidthPx
                } else {
                    val raw = (staggerPx - progress * tileWidthPx) % tileWidthPx
                    if (raw < 0f) raw + tileWidthPx else raw
                }
                var x = dx - tileWidthPx
                while (x < size.width + tileWidthPx) {
                    drawImage(
                        image = bitmap,
                        srcOffset = srcOffset,
                        srcSize = srcSize,
                        dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                        dstSize = IntSize((tileWidthPx + 0.5f).roundToInt(), (rowHeightPx + 0.5f).roundToInt()),
                        alpha = 0.035f,
                    )
                    x += tileWidthPx
                }
            }
        }
    }
}
