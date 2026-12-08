package com.looper.music.data.scanner

import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.looper.music.core.preferences.AppJsonStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages persisted Storage Access Framework (SAF) document tree permissions,
 * resolves `com.android.externalstorage.documents` tree IDs to filesystem paths,
 * and traverses granted trees with a 15-second cache.
 */
@Singleton
class SafFolderService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val jsonStore: AppJsonStore,
) {
    private val cacheMutex = Mutex()
    private var cachedFiles: List<String>? = null
    private var cachedAtMs: Long = 0L

    fun invalidateCache() {
        cachedFiles = null
        cachedAtMs = 0L
    }

    /**
     * Takes persistable read/write permissions for [treeUri], resolves its
     * filesystem path, records the URI in [AppJsonStore], and triggers MediaScanner.
     *
     * Returns the resolved absolute path, or null if the URI is from an unsupported
     * (e.g. cloud) provider.
     */
    suspend fun persistTreeUri(treeUri: Uri): String? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val readWriteFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val persistedWrite = runCatching {
            resolver.takePersistableUriPermission(treeUri, readWriteFlags)
        }.isSuccess
        if (!persistedWrite) {
            runCatching {
                resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val resolvedPath = resolveTreeUriToPath(treeUri)
        if (resolvedPath == null) {
            runCatching {
                resolver.releasePersistableUriPermission(treeUri, readWriteFlags)
            }
            runCatching {
                resolver.releasePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            return@withContext null
        }

        val existing = loadPersistedUriStrings().toMutableSet()
        if (existing.add(treeUri.toString())) {
            jsonStore.putJson(SAF_URIS_KEY, existing.toList())
        }
        invalidateCache()

        runCatching {
            MediaScannerConnection.scanFile(context, arrayOf(resolvedPath), null) { _, _ -> }
        }
        resolvedPath
    }

    /**
     * Resolves a SAF tree [Uri] from `com.android.externalstorage.documents` to
     * its real filesystem path (`primary:...` -> `/storage/emulated/0/...`,
     * `<volId>:...` -> `/storage/<volId>/...`). Returns null for other providers.
     */
    fun resolveTreeUriToPath(treeUri: Uri): String? {
        if (treeUri.authority != EXTERNAL_STORAGE_AUTHORITY) return null
        val docId = runCatching {
            DocumentsContract.getTreeDocumentId(treeUri)
        }.getOrNull() ?: return null

        val split = docId.split(":", limit = 2)
        val volumeId = split.getOrNull(0)?.takeIf { it.isNotEmpty() } ?: return null
        val relativePath = split.getOrNull(1) ?: ""
        val root = if (volumeId.equals("primary", ignoreCase = true)) {
            "/storage/emulated/0"
        } else {
            "/storage/$volumeId"
        }
        return if (relativePath.isEmpty()) root else "$root/${relativePath.trimStart('/')}"
    }

    /**
     * Returns all resolved filesystem folder paths for currently persisted SAF grants.
     */
    suspend fun getPersistedFolders(): List<String> = withContext(Dispatchers.IO) {
        collectActiveTreeUris()
            .mapNotNull { resolveTreeUriToPath(it) }
            .distinct()
    }

    /**
     * Recursively lists audio files matching [extensions] across all persisted SAF trees,
     * cached for 15 seconds.
     */
    suspend fun listAudioFiles(
        extensions: Set<String> = StorageAccess.SUPPORTED_DOT_EXTENSIONS,
    ): List<String> = cacheMutex.withLock {
        val now = System.currentTimeMillis()
        val cached = cachedFiles
        if (cached != null && (now - cachedAtMs) < CACHE_TTL_MS) {
            return@withLock cached
        }

        val lowerExtensions = extensions.map {
            val lower = it.lowercase()
            if (lower.startsWith('.')) lower else ".$lower"
        }.toSet()

        val files = withContext(Dispatchers.IO) {
            val results = mutableListOf<String>()
            val seenPaths = HashSet<String>()
            for (treeUri in collectActiveTreeUris()) {
                val rootPath = resolveTreeUriToPath(treeUri) ?: continue
                val rootDocId = runCatching {
                    DocumentsContract.getTreeDocumentId(treeUri)
                }.getOrNull() ?: continue
                walkSafTree(treeUri, rootDocId, rootPath, lowerExtensions, seenPaths, results)
            }
            results
        }
        cachedFiles = files
        cachedAtMs = System.currentTimeMillis()
        files
    }

    /**
     * Releases any persisted SAF grant whose resolved root matches, contains,
     * or is contained by [path].
     */
    suspend fun releaseFolder(path: String) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val normalized = path.trimEnd('/')
        val kept = mutableListOf<String>()
        val storedUris = loadPersistedUriStrings()

        for (perm in resolver.persistedUriPermissions) {
            val treeUri = perm.uri
            val rootPath = resolveTreeUriToPath(treeUri)?.trimEnd('/') ?: continue
            if (rootPath == normalized ||
                normalized.startsWith("$rootPath/") ||
                rootPath.startsWith("$normalized/")
            ) {
                runCatching {
                    resolver.releasePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
                runCatching {
                    resolver.releasePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
        }

        for (uriStr in storedUris) {
            val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: continue
            val rootPath = resolveTreeUriToPath(uri)?.trimEnd('/')
            val shouldRelease = rootPath != null && (
                rootPath == normalized ||
                    normalized.startsWith("$rootPath/") ||
                    rootPath.startsWith("$normalized/")
                )
            if (!shouldRelease) kept += uriStr
        }

        jsonStore.putJson(SAF_URIS_KEY, kept)
        invalidateCache()
    }

    private suspend fun loadPersistedUriStrings(): List<String> =
        jsonStore.getJson<List<String>>(SAF_URIS_KEY) ?: emptyList()

    private suspend fun collectActiveTreeUris(): List<Uri> {
        val resolverPerms = context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri }
        val activeSet = resolverPerms.map { it.toString() }.toSet()
        val stored = loadPersistedUriStrings()
        // Keep AppJsonStore synced with OS persisted permissions
        if (resolverPerms.isNotEmpty()) {
            val merged = (stored + activeSet).distinct()
            if (merged.size != stored.size) {
                jsonStore.putJson(SAF_URIS_KEY, merged)
            }
        }
        return resolverPerms.ifEmpty {
            stored.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
        }
    }

    private fun walkSafTree(
        treeUri: Uri,
        parentDocId: String,
        parentPath: String,
        lowerExtensions: Set<String>,
        seenPaths: MutableSet<String>,
        results: MutableList<String>,
    ) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = if (idCol != -1) cursor.getString(idCol) else null
                    val name = if (nameCol != -1) cursor.getString(nameCol) else null
                    if (docId.isNullOrEmpty() || name.isNullOrEmpty()) continue
                    val mime = if (mimeCol != -1) cursor.getString(mimeCol) else null
                    val childPath = if (parentPath.endsWith('/')) "$parentPath$name" else "$parentPath/$name"

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (name.startsWith('.')) continue
                        walkSafTree(treeUri, docId, childPath, lowerExtensions, seenPaths, results)
                    } else {
                        val ext = name.substringAfterLast('.', "")
                        if (ext.isNotEmpty() && ".${ext.lowercase()}" in lowerExtensions) {
                            if (seenPaths.add(childPath)) {
                                results.add(childPath)
                            }
                        }
                    }
                }
            }
        }.onFailure { e ->
            Log.e(TAG, "Error walking SAF tree at $parentPath", e)
        }
    }

    companion object {
        private const val TAG = "SafFolderService"
        private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
        private const val SAF_URIS_KEY = "saf_persisted_tree_uris"
        private const val CACHE_TTL_MS = 15_000L
    }
}
