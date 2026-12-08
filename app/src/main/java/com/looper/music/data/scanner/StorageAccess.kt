package com.looper.music.data.scanner

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import com.looper.music.BuildConfig
import com.looper.music.core.preferences.AppJsonStore
import java.io.File

/**
 * Storage root discovery, supported audio extensions, and path exclusion rules
 * matching Flutter's `StorageAccess` and `scan_paths.dart`.
 */
object StorageAccess {
    const val EXCLUDED_FOLDERS_KEY = "excluded_folders"

    /** 16 supported audio file extensions (lowercase, without leading dot). */
    val SUPPORTED_EXTENSIONS: Set<String> = setOf(
        "mp3",
        "flac",
        "wav",
        "m4a",
        "aac",
        "ogg",
        "opus",
        "wma",
        "alac",
        "aiff",
        "aif",
        "wv",
        "mpc",
        "ape",
        "dsf",
        "dff",
    )

    val SUPPORTED_DOT_EXTENSIONS: Set<String> =
        SUPPORTED_EXTENSIONS.map { ".$it" }.toSet()

    /** 12 default public storage directories scanned when All Files Access is not granted. */
    val DEFAULT_SCAN_ROOTS: List<String> = listOf(
        "/storage/emulated/0/Music",
        "/storage/emulated/0/Download",
        "/storage/emulated/0/Documents",
        "/storage/emulated/0/Audiobooks",
        "/storage/emulated/0/Podcasts",
        "/storage/emulated/0/Recordings",
        "/storage/emulated/0/Ringtones",
        "/storage/emulated/0/Alarms",
        "/storage/emulated/0/Notifications",
        "/storage/emulated/0/DCIM",
        "/storage/emulated/0/Pictures",
        "/storage/emulated/0/Movies",
    )

    private val SYSTEM_AUDIO_SEGMENTS = setOf(
        "ringtones",
        "ringtone",
        "notifications",
        "notification",
        "alarms",
        "alarm",
    )

    private val MESSAGING_AUDIO_SEGMENTS = setOf(
        "whatsapp",
        "whatsapp business",
        "whatsapp voice notes",
        "whatsapp audio",
        "telegram audio",
        "telegram voice",
    )

    fun isSupportedExtension(pathOrName: String): Boolean {
        val ext = pathOrName.substringAfterLast('.', "").lowercase()
        return ext.isNotEmpty() && ext in SUPPORTED_EXTENSIONS
    }

    fun isRemotePath(path: String): Boolean =
        path.startsWith("yt:") || path.startsWith("src:")

    fun isManageExternalStorageDeclared(context: Context): Boolean {
        if (!BuildConfig.IS_GITHUB_FLAVOR) return false
        return runCatching {
            @Suppress("DEPRECATION")
            val pkgInfo = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS,
            )
            pkgInfo.requestedPermissions?.contains(Manifest.permission.MANAGE_EXTERNAL_STORAGE) == true
        }.getOrDefault(false)
    }

    fun canOfferAllFilesAccess(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && isManageExternalStorageDeclared(context)

    fun hasAllFilesAccess(context: Context): Boolean {
        if (!isManageExternalStorageDeclared(context)) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Whole-storage roots when `MANAGE_EXTERNAL_STORAGE` is granted:
     * `/storage/emulated/0` plus every mounted removable SD / USB volume under `/storage`.
     */
    fun wholeStorageRoots(): List<String> {
        val roots = mutableListOf("/storage/emulated/0")
        runCatching {
            val storageDir = File("/storage")
            if (storageDir.exists() && storageDir.isDirectory) {
                storageDir.listFiles()?.forEach { child ->
                    val name = child.name
                    if (child.isDirectory &&
                        name != "emulated" &&
                        name != "self" &&
                        name != "knox-emulated" &&
                        child.absolutePath !in roots
                    ) {
                        roots.add(child.absolutePath)
                    }
                }
            }
        }
        return roots
    }

    fun isCoarseStorageRoot(path: String): Boolean {
        val clean = path.trimEnd('/')
        if (clean == "/storage/emulated/0" || clean == "/storage") return true
        val parts = clean.split('/').filter { it.isNotEmpty() }
        // e.g. /storage/XXXX-XXXX
        return parts.size == 2 && parts[0] == "storage"
    }

    fun isUnderExcludedFolder(filePath: String, excludedFolders: List<String>): Boolean {
        for (folder in excludedFolders) {
            if (folder.isEmpty()) continue
            val normalized = if (folder.endsWith('/')) folder else "$folder/"
            if (filePath == folder || filePath.startsWith(normalized)) return true
        }
        return false
    }

    fun isIgnoredScanPath(
        targetPath: String,
        includeSystemAndMessagingAudio: Boolean = false,
    ): Boolean {
        if (isRemotePath(targetPath)) return false
        val lower = targetPath.lowercase()
        val file = File(lower)
        val baseName = file.name
        val segments = lower.split('/').filter { it.isNotEmpty() }

        if (baseName.startsWith('.') && baseName != ".") return true
        if (lower.contains("/android/data/") ||
            lower.endsWith("/android/data") ||
            lower.contains("/android/obb/") ||
            lower.endsWith("/android/obb") ||
            ".cache" in segments ||
            baseName == ".nomedia"
        ) {
            return true
        }

        if (includeSystemAndMessagingAudio) return false

        if (segments.any { it in SYSTEM_AUDIO_SEGMENTS } || lower.contains("/system/media/audio")) {
            return true
        }

        if (segments.any { it in MESSAGING_AUDIO_SEGMENTS }) {
            return true
        }

        if (baseName.startsWith("ptt-") || baseName.startsWith("aud-")) {
            return true
        }

        return false
    }

    /**
     * Direct filesystem directory traversal matching `_isolatedDirectoryTraversal`.
     */
    fun walkDirectory(
        rootPath: String,
        includeSystemAndMessagingAudio: Boolean = false,
        minSizeBytes: Long = 0L,
        excludedFolders: List<String> = emptyList(),
    ): List<String> {
        val root = File(rootPath)
        if (!root.exists() || !root.isDirectory) return emptyList()

        val validFiles = mutableListOf<String>()
        val visitedDirs = HashSet<String>()
        val stack = ArrayDeque<File>()
        stack.add(root)

        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val path = current.absolutePath
            if (isIgnoredScanPath(path, includeSystemAndMessagingAudio) ||
                isUnderExcludedFolder(path, excludedFolders)
            ) {
                continue
            }
            val canonical = runCatching { current.canonicalPath }.getOrDefault(path)
            if (!visitedDirs.add(canonical)) continue

            val children = runCatching { current.listFiles() }.getOrNull() ?: continue
            for (child in children) {
                val childPath = child.absolutePath
                if (isIgnoredScanPath(childPath, includeSystemAndMessagingAudio) ||
                    isUnderExcludedFolder(childPath, excludedFolders)
                ) {
                    continue
                }
                if (child.isDirectory) {
                    stack.add(child)
                } else if (child.isFile && isSupportedExtension(childPath)) {
                    val len = runCatching { child.length() }.getOrDefault(0L)
                    if (len >= minSizeBytes) {
                        validFiles.add(childPath)
                    }
                }
            }
        }
        return validFiles
    }

    suspend fun loadExcludedFolders(store: AppJsonStore): List<String> =
        store.getJson<List<String>>(EXCLUDED_FOLDERS_KEY) ?: emptyList()

    suspend fun saveExcludedFolders(store: AppJsonStore, folders: List<String>) {
        store.putJson(EXCLUDED_FOLDERS_KEY, folders.distinct())
    }
}
