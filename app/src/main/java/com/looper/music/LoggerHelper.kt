package com.looper.music

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The app log: one file per launch under `filesDir/logs/`, keeping the last [KEEP_SESSIONS]
 * sessions. Exporting joins them into one file, so a shared log covers what happened over
 * the last few sessions (with [ActivityLog]'s taps and screens).
 */
object LoggerHelper {
    private const val TAG = "LooperLogger"
    private const val KEEP_SESSIONS = 4
    private const val SESSION_CAP = 8L * 1024L * 1024L

    @OptIn(ExperimentalCoroutinesApi::class)
    private val fileDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + fileDispatcher)

    @Volatile
    private var logFile: File? = null

    @Volatile
    private var logsDir: File? = null

    @Volatile
    private var initialized = false

    @Volatile
    private var bytesWritten = 0L

    @Volatile
    private var capped = false

    @Volatile
    private var appContext: Context? = null

    private fun nowIso(): String =
        DateTimeFormatter.ISO_INSTANT.format(Instant.now())

    private fun fileStamp(): String =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss.SSS'Z'")
            .withZone(ZoneOffset.UTC)
            .format(Instant.now())

    suspend fun init(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext
        appContext = appCtx
        withContext(fileDispatcher) {
            if (initialized) return@withContext
            try {
                val supportDir = appCtx.filesDir
                val dir = File(supportDir, "logs").also { it.mkdirs() }
                logsDir = dir

                // Clean up single-file logs from older versions.
                for (old in listOf("app_logs.txt", "app_logs_old.txt")) {
                    val f = File(supportDir, old)
                    if (f.exists()) f.delete()
                }

                val existing = sessionsLocked()
                val toDelete = (existing.size - (KEEP_SESSIONS - 1)).coerceAtLeast(0)
                for (f in existing.take(toDelete)) {
                    f.delete()
                }

                val sessionFile = File(dir, "session_${fileStamp()}.txt")
                logFile = sessionFile
                bytesWritten = 0L
                capped = false
                initialized = true

                appendLocked(buildHeader(appCtx), important = true)
            } catch (t: Throwable) {
                if (BuildConfig.DEBUG) {
                    Log.e(TAG, "Failed to initialize LoggerHelper", t)
                }
            }
        }
    }

    private fun sessionsLocked(): List<File> {
        val dir = logsDir ?: return emptyList()
        if (!dir.exists()) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.contains("session_") }
            ?.sortedBy { it.name }
            ?: emptyList()
    }

    private fun buildHeader(context: Context): String {
        val metrics = context.resources.displayMetrics
        val density = metrics.density.takeIf { it > 0f } ?: 1f
        val widthDp = (metrics.widthPixels / density).toInt()
        val heightDp = (metrics.heightPixels / density).toInt()
        val version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${context.packageName}"
        return buildString {
            appendLine("===== Session started ${nowIso()} =====")
            appendLine("App: $version")
            appendLine("OS: Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Screen: ${widthDp}x${heightDp} dp @${density}x")
            appendLine("Locale: ${Locale.getDefault()}")
            appendLine("=====================================")
        }
    }

    private fun append(text: String, important: Boolean = false) {
        if (!initialized || logFile == null) return
        if (capped && !important) return
        scope.launch {
            appendLocked(text, important)
        }
    }

    private fun appendLocked(text: String, important: Boolean) {
        val file = logFile ?: return
        if (capped && !important) return
        var payload = text
        bytesWritten += payload.length
        if (bytesWritten > SESSION_CAP && !capped) {
            capped = true
            payload += "[${nowIso()}] --- log cap reached: only errors from here ---\n"
        }
        try {
            FileOutputStream(file, true).use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        } catch (t: Throwable) {
            if (BuildConfig.DEBUG) {
                Log.e(TAG, "Failed to write log", t)
            }
        }
    }

    fun write(
        message: String,
        error: Throwable? = null,
        stackTrace: String? = error?.stackTraceToString(),
    ) {
        writeInternal(message, error, stackTrace, reportRemotely = true)
    }

    /**
     * Writes an error locally when another crash handler already reports it.
     */
    fun writeLocal(
        message: String,
        error: Throwable? = null,
        stackTrace: String? = error?.stackTraceToString(),
    ) {
        writeInternal(message, error, stackTrace, reportRemotely = false)
    }

    private fun writeInternal(
        message: String,
        error: Throwable?,
        stackTrace: String?,
        reportRemotely: Boolean,
    ) {
        val timestamp = nowIso()
        val logLine = buildString {
            append("[$timestamp] $message")
            if (error != null) append("\nError: $error")
            if (!stackTrace.isNullOrBlank()) append("\nStacktrace:\n$stackTrace")
            append("\n")
        }

        if (BuildConfig.DEBUG) {
            Log.d(TAG, logLine.trimEnd())
        }

        append(logLine, important = error != null)

        if (reportRemotely && (error != null || !stackTrace.isNullOrBlank())) {
            scope.launch {
                AppAmbitReporter.reportError(
                    message = message,
                    exception = error,
                    stackTrace = stackTrace,
                )
            }
        }
    }

    /**
     * A line for the log file only: never printed to logcat, never reported remotely
     * (used by [ActivityLog] for taps and screen transitions).
     */
    fun record(message: String) {
        append("[${nowIso()}] $message\n")
    }

    suspend fun getLogFile(context: Context? = appContext): File? {
        if (!initialized && context != null) {
            init(context)
        }
        return withContext(fileDispatcher) { logFile }
    }

    /**
     * Joins the last sessions' logs (oldest first) into one file and shares it.
     */
    suspend fun exportLogs(context: Context) {
        try {
            if (!initialized) init(context)
            val combined = withContext(fileDispatcher) {
                val buffer = StringBuilder()
                for (f in sessionsLocked()) {
                    buffer.append("##### ").append(f.name).append(" #####\n")
                    buffer.append(runCatching { f.readText() }.getOrDefault(""))
                    buffer.append("\n")
                }
                buffer.toString()
            }
            val outFile = withContext(Dispatchers.IO) {
                File(context.cacheDir, "looper_logs_${fileStamp()}.txt").apply {
                    writeText(combined, Charsets.UTF_8)
                }
            }
            shareFile(context, outFile, "Looper Music Diagnostic Logs")
        } catch (t: Throwable) {
            write("Failed to export logs", t)
        }
    }

    /**
     * Deletes earlier sessions and empties the current session file.
     */
    suspend fun clearLogs(context: Context? = appContext) {
        try {
            val current = getLogFile(context)
            withContext(fileDispatcher) {
                for (f in sessionsLocked()) {
                    if (f.absolutePath != current?.absolutePath) {
                        f.delete()
                    }
                }
                if (current != null && current.exists()) {
                    current.writeText("", Charsets.UTF_8)
                    bytesWritten = 0L
                    capped = false
                }
            }
            write("--- Logs Cleared ---")
        } catch (t: Throwable) {
            write("Failed to clear logs", t)
        }
    }

    suspend fun saveCrashLog(
        context: Context,
        error: String,
        stackTrace: String?,
    ): String = withContext(Dispatchers.IO) {
        val timestamp = nowIso()
        val crashContent = buildString {
            appendLine("=== LOOPER PLAYER CRASH REPORT ===")
            appendLine("Timestamp: $timestamp")
            appendLine("OS: Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Error: $error")
            appendLine("Stacktrace:")
            appendLine(stackTrace ?: "")
            appendLine("==================================")
        }

        // Target 1: Public Downloads folder
        runCatching {
            @Suppress("DEPRECATION")
            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (downloadDir != null && downloadDir.exists()) {
                val file = File(downloadDir, "looper_player_crash-logs.txt")
                file.writeText(crashContent, Charsets.UTF_8)
                return@withContext file.absolutePath
            }
        }

        // Target 2: App-specific external storage
        runCatching {
            val dir = context.getExternalFilesDir(null)
            if (dir != null) {
                val file = File(dir, "looper_player_crash-logs.txt")
                file.writeText(crashContent, Charsets.UTF_8)
                return@withContext file.absolutePath
            }
        }

        // Target 3: App support directory (private, always works)
        return@withContext runCatching {
            val file = File(context.filesDir, "looper_player_crash-logs.txt")
            file.writeText(crashContent, Charsets.UTF_8)
            file.absolutePath
        }.getOrDefault("")
    }

    fun saveCrashLogBlocking(context: Context, error: String, stackTrace: String?): String =
        runCatching {
            runBlocking { saveCrashLog(context, error, stackTrace) }
        }.getOrDefault("")

    fun shareCrashLog(context: Context, path: String) {
        try {
            val file = File(path)
            if (file.exists()) {
                shareFile(context, file, "Looper Music Crash Log")
            }
        } catch (t: Throwable) {
            write("Failed to share crash log", t)
        }
    }

    private fun shareFile(context: Context, file: File, subject: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val chooser = Intent.createChooser(intent, subject).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }
}
