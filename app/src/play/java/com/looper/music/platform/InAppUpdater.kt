package com.looper.music.platform

import android.app.Activity
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import java.io.File

data class UpdateCheckResult(val status: String, val versionCode: Int = 0)
data class ApkInstallResult(val status: String, val message: String? = null)

class InAppUpdater(
    private val activity: Activity,
    private val onDownloaded: () -> Unit,
) {
    private companion object {
        const val REQUEST_CODE = 9276
    }

    private val manager: AppUpdateManager = AppUpdateManagerFactory.create(activity.applicationContext)
    private var pendingCallback: ((UpdateCheckResult) -> Unit)? = null
    private var pendingVersionCode = 0

    private val installListener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) onDownloaded()
    }

    init {
        manager.registerListener(installListener)
    }

    fun checkAndStart(onResult: (UpdateCheckResult) -> Unit) {
        manager.appUpdateInfo
            .addOnSuccessListener { info ->
                val code = info.availableVersionCode()
                when {
                    info.installStatus() == InstallStatus.DOWNLOADED ->
                        onResult(UpdateCheckResult("downloaded", code))
                    info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE ->
                        onResult(UpdateCheckResult("none", code))
                    !info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) ->
                        onResult(UpdateCheckResult("notAllowed", code))
                    else -> {
                        pendingCallback?.invoke(UpdateCheckResult("none", code))
                        pendingCallback = onResult
                        pendingVersionCode = code
                        try {
                            manager.startUpdateFlowForResult(
                                info,
                                activity,
                                AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build(),
                                REQUEST_CODE,
                            )
                        } catch (_: Exception) {
                            pendingCallback = null
                            onResult(UpdateCheckResult("failed", code))
                        }
                    }
                }
            }
            .addOnFailureListener { onResult(UpdateCheckResult("none", 0)) }
    }

    fun completeUpdate() {
        manager.completeUpdate()
    }

    @Suppress("UNUSED_PARAMETER")
    fun installApk(apk: File, onResult: (ApkInstallResult) -> Unit) {
        onResult(ApkInstallResult("unsupported", "APK sideloading is disabled in Play builds"))
    }

    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != REQUEST_CODE) return false
        val cb = pendingCallback ?: return true
        pendingCallback = null
        val status = when (resultCode) {
            Activity.RESULT_OK -> "accepted"
            Activity.RESULT_CANCELED -> "declined"
            else -> "failed"
        }
        cb(UpdateCheckResult(status, pendingVersionCode))
        return true
    }

    fun onResume() {
        manager.appUpdateInfo.addOnSuccessListener { info ->
            if (info.installStatus() == InstallStatus.DOWNLOADED) onDownloaded()
        }
    }

    fun onDestroy() {
        manager.unregisterListener(installListener)
        pendingCallback = null
    }
}
