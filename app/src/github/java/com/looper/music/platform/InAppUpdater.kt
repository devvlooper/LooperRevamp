package com.looper.music.platform

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.File

data class UpdateCheckResult(val status: String, val versionCode: Int = 0)
data class ApkInstallResult(val status: String, val message: String? = null)

@Suppress("UNUSED_PARAMETER")
class InAppUpdater(private val activity: Activity, onDownloaded: () -> Unit) {
    private companion object {
        const val TAG = "LooperApkInstall"
        const val ACTION_INSTALL_STATUS = "com.looper.music.APK_INSTALL_STATUS"
    }

    private var pendingCallback: ((ApkInstallResult) -> Unit)? = null
    @Volatile
    private var sessionId = -1
    private var receiverRegistered = false

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
            if (id != sessionId) return
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    val confirm = if (Build.VERSION.SDK_INT >= 33) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    try {
                        activity.startActivity(confirm)
                    } catch (e: Exception) {
                        Log.e(TAG, "Could not open install confirmation", e)
                        abandonSession()
                        finish("failed", e.message)
                    }
                }
                PackageInstaller.STATUS_SUCCESS -> finish("success", null)
                PackageInstaller.STATUS_FAILURE_ABORTED -> finish("aborted", message)
                PackageInstaller.STATUS_FAILURE_STORAGE -> finish("storage", message)
                else -> finish("failed", message)
            }
        }
    }

    fun checkAndStart(onResult: (UpdateCheckResult) -> Unit) {
        onResult(UpdateCheckResult("unsupported", 0))
    }

    fun completeUpdate() = Unit

    fun installApk(apk: File, onResult: (ApkInstallResult) -> Unit) {
        finish("aborted", null)
        abandonSession()
        pendingCallback = onResult
        registerReceiver()

        val installer = activity.packageManager.packageInstaller
        Thread {
            var id = -1
            try {
                installer.mySessions.forEach { stale ->
                    runCatching { installer.abandonSession(stale.sessionId) }
                }
                val length = apk.length()
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(activity.packageName)
                    setSize(length)
                }
                id = installer.createSession(params)
                sessionId = id
                installer.openSession(id).use { session ->
                    session.openWrite("update.apk", 0, length).use { out ->
                        apk.inputStream().use { it.copyTo(out, 1 shl 16) }
                        session.fsync(out)
                    }
                    val intent = Intent(ACTION_INSTALL_STATUS).setPackage(activity.packageName)
                    var flags = PendingIntent.FLAG_UPDATE_CURRENT
                    if (Build.VERSION.SDK_INT >= 31) flags = flags or PendingIntent.FLAG_MUTABLE
                    val callback = PendingIntent.getBroadcast(activity, id, intent, flags)
                    session.commit(callback.intentSender)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Could not stage update", e)
                val failed = id
                activity.runOnUiThread {
                    if (failed != -1 && failed == sessionId) abandonSession()
                    if (pendingCallback === onResult) finish("failed", e.message)
                }
            }
        }.start()
    }

    private fun finish(status: String, message: String?) {
        val cb = pendingCallback ?: return
        pendingCallback = null
        cb(ApkInstallResult(status, message))
    }

    private fun abandonSession() {
        val id = sessionId
        sessionId = -1
        if (id != -1) runCatching { activity.packageManager.packageInstaller.abandonSession(id) }
    }

    private fun registerReceiver() {
        if (receiverRegistered) return
        ContextCompat.registerReceiver(
            activity,
            statusReceiver,
            IntentFilter(ACTION_INSTALL_STATUS),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }

    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean = false

    fun onResume() {
        val id = sessionId
        if (pendingCallback == null || id == -1) return
        val info = runCatching { activity.packageManager.packageInstaller.getSessionInfo(id) }.getOrNull()
        if (info == null) {
            sessionId = -1
            finish("aborted", null)
        }
    }

    fun onDestroy() {
        if (receiverRegistered) {
            runCatching { activity.unregisterReceiver(statusReceiver) }
            receiverRegistered = false
        }
        pendingCallback = null
    }
}
