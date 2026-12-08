package com.looper.music.platform

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import com.looper.music.MainActivity
import com.looper.music.R
import java.util.Locale

/**
 * Notification channels and rich builders for in-app APK update availability
 * (`ApkUpdateSheet` deep link), download progress, verification, ready-to-install,
 * and failure notifications.
 */
object UpdateNotifier {
    const val CHANNEL_ID = "app_updates"
    const val CHANNEL_PROGRESS_ID = "app_updates_progress"

    const val NOTIFICATION_ID = 4201
    const val PROGRESS_NOTIFICATION_ID = 4202

    const val ACTION_OPEN_APK_UPDATE = "com.looper.music.ACTION_OPEN_APK_UPDATE"
    const val EXTRA_OPEN_APK_UPDATE_SHEET = "open_apk_update_sheet"
    const val EXTRA_UPDATE_VERSION_TAG = "update_version_tag"
    const val EXTRA_UPDATE_RELEASE_URL = "update_release_url"
    const val EXTRA_UPDATE_CHANGELOG = "update_changelog"

    fun ensureChannels(context: Context): NotificationManager {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "App updates",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Tells you when a new version of Looper Music is available"
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_PROGRESS_ID,
                "Update downloads",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows progress while downloading a Looper Music update"
                setSound(null, null)
                enableVibration(false)
            },
        )
        return manager
    }

    fun canPostNotifications(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return true
    }

    /**
     * Builds a [PendingIntent] that launches [MainActivity] and deep-links straight
     * into `ApkUpdateSheet`.
     */
    fun createApkUpdateSheetPendingIntent(
        context: Context,
        versionTag: String? = null,
        releaseUrl: String? = null,
        changelog: String? = null,
        requestCode: Int = 4201,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_APK_UPDATE
            putExtra(EXTRA_OPEN_APK_UPDATE_SHEET, true)
            if (!versionTag.isNullOrBlank()) putExtra(EXTRA_UPDATE_VERSION_TAG, versionTag)
            if (!releaseUrl.isNullOrBlank()) putExtra(EXTRA_UPDATE_RELEASE_URL, releaseUrl)
            if (!changelog.isNullOrBlank()) putExtra(EXTRA_UPDATE_CHANGELOG, changelog)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun buildAvailableUpdateNotification(
        context: Context,
        title: String,
        body: String,
        versionTag: String? = null,
        releaseUrl: String? = null,
        changelog: String? = null,
    ): Notification {
        ensureChannels(context)
        val sheetIntent = createApkUpdateSheetPendingIntent(
            context = context,
            versionTag = versionTag,
            releaseUrl = releaseUrl,
            changelog = changelog,
            requestCode = NOTIFICATION_ID,
        )

        val expandedText = buildString {
            append(body)
            if (!changelog.isNullOrBlank()) {
                append("\n\n")
                append(changelog.trim().take(600))
            }
        }

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_session)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(expandedText))
            .setContentIntent(sheetIntent)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_RECOMMENDATION)

        val updateAction = Notification.Action.Builder(
            null,
            "Update",
            sheetIntent,
        ).build()
        builder.addAction(updateAction)

        if (!releaseUrl.isNullOrBlank()) {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val browserPendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID + 10,
                viewIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                Notification.Action.Builder(null, "Release notes", browserPendingIntent).build(),
            )
        }

        return builder.build()
    }

    fun buildDownloadProgressNotification(
        context: Context,
        title: String,
        subtitle: String,
        bytesDownloaded: Long,
        totalBytes: Long,
        indeterminate: Boolean = totalBytes <= 0L,
        versionTag: String? = null,
    ): Notification {
        ensureChannels(context)
        val sheetIntent = createApkUpdateSheetPendingIntent(
            context = context,
            versionTag = versionTag,
            requestCode = PROGRESS_NOTIFICATION_ID,
        )

        val progressPercent = if (!indeterminate && totalBytes > 0L) {
            ((bytesDownloaded.coerceAtLeast(0L) * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }

        val progressText = if (!indeterminate && totalBytes > 0L) {
            "${formatMb(bytesDownloaded)} / ${formatMb(totalBytes)} MB ($progressPercent%)"
        } else {
            subtitle
        }

        return Notification.Builder(context, CHANNEL_PROGRESS_ID)
            .setSmallIcon(R.drawable.ic_notification_session)
            .setContentTitle(title)
            .setContentText(progressText)
            .setSubText(if (!indeterminate && totalBytes > 0L) subtitle else null)
            .setProgress(100, progressPercent, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(sheetIntent)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .build()
    }

    fun show(context: Context, title: String, body: String, url: String): Boolean =
        showAvailableUpdate(
            context = context,
            title = title,
            body = body,
            releaseUrl = url,
        )

    fun showAvailableUpdate(
        context: Context,
        title: String,
        body: String,
        versionTag: String? = null,
        releaseUrl: String? = null,
        changelog: String? = null,
    ): Boolean {
        if (!canPostNotifications(context)) return false
        val manager = ensureChannels(context)
        val notification = buildAvailableUpdateNotification(
            context = context,
            title = title,
            body = body,
            versionTag = versionTag,
            releaseUrl = releaseUrl,
            changelog = changelog,
        )
        manager.notify(NOTIFICATION_ID, notification)
        return true
    }

    fun showDownloadProgress(
        context: Context,
        title: String,
        subtitle: String = "Downloading update…",
        bytesDownloaded: Long,
        totalBytes: Long,
        versionTag: String? = null,
    ): Boolean {
        if (!canPostNotifications(context)) return false
        val manager = ensureChannels(context)
        val notification = buildDownloadProgressNotification(
            context = context,
            title = title,
            subtitle = subtitle,
            bytesDownloaded = bytesDownloaded,
            totalBytes = totalBytes,
            indeterminate = totalBytes <= 0L,
            versionTag = versionTag,
        )
        manager.notify(PROGRESS_NOTIFICATION_ID, notification)
        return true
    }

    fun showVerifying(context: Context, versionTag: String? = null): Boolean {
        if (!canPostNotifications(context)) return false
        val manager = ensureChannels(context)
        val title = if (!versionTag.isNullOrBlank()) "Verifying Looper $versionTag" else "Verifying update"
        val notification = buildDownloadProgressNotification(
            context = context,
            title = title,
            subtitle = "Checking SHA-256 signature…",
            bytesDownloaded = 0L,
            totalBytes = 0L,
            indeterminate = true,
            versionTag = versionTag,
        )
        manager.notify(PROGRESS_NOTIFICATION_ID, notification)
        return true
    }

    fun showReadyToInstall(context: Context, versionTag: String? = null): Boolean {
        if (!canPostNotifications(context)) return false
        val manager = ensureChannels(context)
        manager.cancel(PROGRESS_NOTIFICATION_ID)
        val sheetIntent = createApkUpdateSheetPendingIntent(
            context = context,
            versionTag = versionTag,
            requestCode = NOTIFICATION_ID,
        )
        val title = if (!versionTag.isNullOrBlank()) "Looper $versionTag ready to install" else "Update ready to install"
        val body = "Tap to open the update sheet and install."
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_session)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(sheetIntent)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, "Install", sheetIntent).build())
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        return true
    }

    fun showUpdateFailed(
        context: Context,
        title: String = "Update failed",
        message: String,
        releaseUrl: String? = null,
    ): Boolean {
        if (!canPostNotifications(context)) return false
        val manager = ensureChannels(context)
        manager.cancel(PROGRESS_NOTIFICATION_ID)
        val sheetIntent = createApkUpdateSheetPendingIntent(
            context = context,
            releaseUrl = releaseUrl,
            requestCode = NOTIFICATION_ID,
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_session)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setContentIntent(sheetIntent)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, "Retry", sheetIntent).build())
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        return true
    }

    fun cancelProgress(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(PROGRESS_NOTIFICATION_ID)
    }

    fun cancelAll(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.apply {
            cancel(NOTIFICATION_ID)
            cancel(PROGRESS_NOTIFICATION_ID)
        }
    }

    private fun formatMb(bytes: Long): String =
        String.format(Locale.US, "%.1f", bytes.coerceAtLeast(0L) / (1024.0 * 1024.0))
}
