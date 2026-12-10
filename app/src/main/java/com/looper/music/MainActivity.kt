package com.looper.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.looper.music.core.services.OrientationPolicy
import com.looper.music.data.scanner.MediaStoreWriteService
import com.looper.music.platform.InAppUpdater
import com.looper.music.platform.MicrogAuth
import com.looper.music.playback.PlaybackActionDispatcher
import com.looper.music.ui.MainViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var mediaStoreWriteService: MediaStoreWriteService
    private val viewModel: MainViewModel by viewModels()
    private var hasAudioPermission by mutableStateOf(false)

    private lateinit var inAppUpdater: InAppUpdater
    private lateinit var microgAuth: MicrogAuth

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasAudioPermission = granted
        if (granted) viewModel.refreshLibrary()
    }

    private val safTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.refreshLibrary()
        }
    }

    private val mediaStoreConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val granted = result.resultCode == RESULT_OK
        mediaStoreWriteService.onConsentResult(granted)
        if (granted) {
            viewModel.refreshLibrary()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        OrientationPolicy.init(this)
        ActivityLog.attachToWindow(window)
        preferHighestRefreshRate()

        inAppUpdater = InAppUpdater(this) {}
        microgAuth = MicrogAuth(this)

        runCatching { startService(Intent(this, LooperTaskService::class.java)) }

        hasAudioPermission = checkAudioPermission()
        if (hasAudioPermission) {
            viewModel.refreshLibrary()
        }

        lifecycleScope.launch {
            mediaStoreWriteService.consentRequests.collect { sender ->
                mediaStoreConsentLauncher.launch(IntentSenderRequest.Builder(sender).build())
            }
        }

        lifecycleScope.launch {
            viewModel.settings.collect { cfg ->
                LooperTaskService.stopOnTaskRemoved = cfg.stopOnTaskRemoved
                if (cfg.keepScreenAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }

        handleWidgetIntent(intent)

        setContent {
            MyApp(
                viewModel = viewModel,
                hasAudioPermission = hasAudioPermission,
                onRequestAudioPermission = {
                    permissionLauncher.launch(audioPermissionName())
                },
            )
        }
    }

    private fun preferHighestRefreshRate() {
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return
            val bestMode = activeDisplay.supportedModes.maxByOrNull { it.refreshRate } ?: return
            val attrs = window.attributes
            if (attrs.preferredDisplayModeId != bestMode.modeId) {
                attrs.preferredDisplayModeId = bestMode.modeId
                window.attributes = attrs
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleWidgetIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        hasAudioPermission = checkAudioPermission()
        inAppUpdater.onResume()
    }

    override fun onDestroy() {
        inAppUpdater.onDestroy()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (inAppUpdater.onActivityResult(requestCode, resultCode)) return
        if (microgAuth.onActivityResult(requestCode, resultCode, data)) return
        super.onActivityResult(requestCode, resultCode, data)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        val action = intent?.getStringExtra("widget_action") ?: return
        if (PlaybackActionDispatcher.isSupportedAction(action)) {
            PlaybackActionDispatcher.dispatch(this, action)
        }
    }

    private fun audioPermissionName(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun checkAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, audioPermissionName()) == PackageManager.PERMISSION_GRANTED
}
