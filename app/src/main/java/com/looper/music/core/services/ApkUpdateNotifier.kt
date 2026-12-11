package com.looper.music.core.services

import android.content.Context
import android.os.Build
import com.looper.music.BuildConfig
import com.looper.music.core.defaults.AppLinks
import com.looper.music.platform.InAppUpdater
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * State machine phases for in-app GitHub APK updates.
 */
enum class ApkUpdateStatus {
    IDLE,
    AVAILABLE,
    DOWNLOADING,
    VERIFYING,
    READY,
    INSTALLING,
    FAILED,
    UP_TO_DATE,
}

/**
 * Categorized failure causes during update download, verification, or installation.
 */
enum class ApkUpdateError {
    NETWORK,
    CHECKSUM,
    STORAGE,
    INSTALL,
}

/**
 * Outcome of checking GitHub for a newer release.
 */
enum class ApkCheckResult {
    AVAILABLE,
    UP_TO_DATE,
    FAILED,
}

/**
 * Single APK asset attached to a GitHub release or `media/<edition>/` directory.
 */
data class ApkAsset(
    val name: String,
    val url: String,
    val size: Long,
    val sha256: String? = null,
)

/**
 * Release metadata parsed from GitHub `releases/latest` or `media/<edition>/` fallback.
 */
data class GithubReleaseDetail(
    val tag: String,
    val name: String = "",
    val htmlUrl: String,
    val notes: String,
    val publishedAt: String? = null,
    val apks: List<ApkAsset> = emptyList(),
) {
    /**
     * True when the release contains the other edition's APKs (`offline` vs `online`)
     * but our edition's APKs have not been uploaded yet.
     */
    val waitingForMyApk: Boolean
        get() = apks.any { isEditionLabelled(it, "online") || isEditionLabelled(it, "offline") } &&
            apks.none { isEditionLabelled(it, APK_EDITION) }

    /**
     * Selects the best APK matching [abis] in priority order (defaulting to [Build.SUPPORTED_ABIS]
     * with `arm64-v8a` / `universal` fallback), or `null` if none match.
     */
    fun apkFor(
        abis: List<String> = Build.SUPPORTED_ABIS.toList().ifEmpty { listOf("arm64-v8a", "universal") },
    ): ApkAsset? {
        val mine = apks.filter { isEditionLabelled(it, APK_EDITION) }
        val pool = mine.ifEmpty {
            apks.filterNot { isEditionLabelled(it, "online") || isEditionLabelled(it, "offline") }
        }
        if (pool.isEmpty()) return null

        for (abi in abis) {
            val marker = "-${abi.lowercase()}-"
            pool.firstOrNull { it.name.lowercase().contains(marker) }?.let { return it }
        }
        for (abi in abis) {
            val token = abi.lowercase()
            pool.firstOrNull { it.name.lowercase().contains(token) }?.let { return it }
        }
        pool.firstOrNull { it.name.lowercase().contains("universal") }?.let { return it }
        return null
    }

    companion object {
        const val APK_EDITION = "online"
        private val MEDIA_VERSION_REGEX = Regex("""-v(\d+(?:\.\d+)+)-""")

        private fun isEditionLabelled(asset: ApkAsset, edition: String): Boolean =
            asset.name.lowercase().contains("-$edition-")

        fun fromReleaseJson(
            root: JsonObject,
            fallbackHtmlUrl: String = AppLinks.GITHUB_RELEASES_WEB,
        ): GithubReleaseDetail? {
            val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val name = root["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() } ?: fallbackHtmlUrl
            val notes = root["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val publishedAt = root["published_at"]?.jsonPrimitive?.contentOrNull?.trim()

            val apks = buildList {
                val assets = root["assets"] as? JsonArray ?: return@buildList
                for (element in assets) {
                    val obj = element as? JsonObject ?: continue
                    val assetName = obj["name"]?.jsonPrimitive?.contentOrNull ?: continue
                    val url = obj["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: continue
                    val size = obj["size"]?.jsonPrimitive?.longOrNull ?: continue
                    if (!assetName.lowercase().endsWith(".apk")) continue
                    val digest = obj["digest"]?.jsonPrimitive?.contentOrNull
                    val sha256 = if (digest != null && digest.startsWith("sha256:", ignoreCase = true)) {
                        digest.substring(7).lowercase()
                    } else {
                        null
                    }
                    add(ApkAsset(name = assetName, url = url, size = size, sha256 = sha256))
                }
            }

            if (tag.isEmpty() && apks.isEmpty()) return null
            return GithubReleaseDetail(
                tag = tag,
                name = name,
                htmlUrl = htmlUrl,
                notes = notes,
                publishedAt = publishedAt,
                apks = apks,
            )
        }

        fun fromMediaContents(
            entries: JsonArray,
            htmlUrl: String = "${AppLinks.GITHUB_MEDIA_BUILDS_WEB}/$APK_EDITION",
        ): GithubReleaseDetail {
            val apks = mutableListOf<ApkAsset>()
            var tag = ""
            for (element in entries) {
                val obj = element as? JsonObject ?: continue
                if (obj["type"]?.jsonPrimitive?.contentOrNull != "file") continue
                val assetName = obj["name"]?.jsonPrimitive?.contentOrNull ?: continue
                val url = obj["download_url"]?.jsonPrimitive?.contentOrNull ?: continue
                val size = obj["size"]?.jsonPrimitive?.longOrNull ?: continue
                if (!assetName.lowercase().endsWith(".apk")) continue
                val version = MEDIA_VERSION_REGEX.find(assetName)?.groupValues?.getOrNull(1) ?: continue

                if (tag.isNotEmpty() && isNewerVersion(version, tag)) continue
                if (tag.isEmpty() || isNewerVersion(tag, version)) {
                    apks.clear()
                }
                tag = version
                apks.add(ApkAsset(name = assetName, url = url, size = size))
            }
            return GithubReleaseDetail(
                tag = tag,
                htmlUrl = htmlUrl,
                notes = "",
                apks = apks,
            )
        }
    }
}

/**
 * Immutable UI/service state exposed by [ApkUpdateNotifier].
 */
data class ApkUpdateState(
    val status: ApkUpdateStatus = ApkUpdateStatus.IDLE,
    val release: GithubReleaseDetail? = null,
    val asset: ApkAsset? = null,
    val receivedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val progress: Float = 0f,
    val readyFile: File? = null,
    val error: ApkUpdateError? = null,
    val errorDetail: String? = null,
) {
    val hasUpdate: Boolean
        get() = release != null &&
            asset != null &&
            status != ApkUpdateStatus.UP_TO_DATE &&
            status != ApkUpdateStatus.IDLE

    val isUpToDate: Boolean
        get() = status == ApkUpdateStatus.UP_TO_DATE

    val isBusy: Boolean
        get() = status == ApkUpdateStatus.DOWNLOADING ||
            status == ApkUpdateStatus.VERIFYING ||
            status == ApkUpdateStatus.INSTALLING

    val indeterminateProgress: Boolean
        get() = status == ApkUpdateStatus.DOWNLOADING && totalBytes <= 0L
}

/**
 * Semantic version comparison matching Looper's release tag scheme (`v3.3.1`, `3.3.0-kotlin`, etc.).
 */
internal fun isNewerVersion(current: String, latest: String): Boolean {
    fun parts(version: String): List<Int> {
        val match = VERSION_START_REGEX.find(version)
        var clean = match?.groupValues?.getOrNull(1) ?: version
        clean = clean.substringBefore('+').substringBefore('-')
        clean = clean.replace(NON_DIGIT_DOT_REGEX, "")
        if (clean.isEmpty()) return emptyList()
        return clean.split('.').map { it.toIntOrNull() ?: 0 }
    }

    val currentParts = parts(current)
    val latestParts = parts(latest)
    val length = maxOf(currentParts.size, latestParts.size)
    for (i in 0 until length) {
        val c = currentParts.getOrElse(i) { 0 }
        val l = latestParts.getOrElse(i) { 0 }
        if (l > c) return true
        if (l < c) return false
    }
    return false
}

private val VERSION_START_REGEX = Regex("""^\D*(\d+\..*)""")
private val NON_DIGIT_DOT_REGEX = Regex("""[^0-9.]""")

/**
 * In-app APK updater state machine for the `github` flavor.
 *
 * Fetches the newest release (GitHub Releases API + `media/<edition>/` fallback),
 * selects the device ABI or universal APK, downloads with streaming progress (`0f..1f`),
 * verifies byte length and SHA-256 digest, and hands the verified [File] to [InAppUpdater.installApk].
 */
enum class ApkInstallStatus {
    Idle,
    Installing,
    Installed,
    Failed,
}

object ApkInstaller {
    fun canInstallPackages(context: android.content.Context): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
}

typealias ApkUpdate = ApkUpdateNotifier

@Singleton
class ApkUpdateNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    private val _state = MutableStateFlow(ApkUpdateState())
    val state: StateFlow<ApkUpdateState> = _state.asStateFlow()

    @Volatile
    private var activeCall: Call? = null

    @Volatile
    private var cancelled: Boolean = false

    /**
     * Fetches the newest release from GitHub Releases and `media/<edition>/` in parallel,
     * returning `null` if neither source is reachable.
     */
    suspend fun fetchLatestRelease(): GithubReleaseDetail? = withContext(Dispatchers.IO) {
        if (!BuildConfig.IS_GITHUB_FLAVOR) return@withContext null
        coroutineScope {
            val releaseDeferred = async { fetchReleaseApi() }
            val mediaDeferred = async { fetchMediaBuild() }
            val candidates = listOfNotNull(releaseDeferred.await(), mediaDeferred.await())
            if (candidates.isEmpty()) return@coroutineScope null
            candidates.reduce { a, b ->
                val bWins = b.tag.isNotEmpty() && (a.waitingForMyApk || isNewerVersion(a.tag, b.tag))
                if (bWins) b else a
            }
        }
    }

    /**
     * Checks GitHub for an update newer than [currentVersion] and updates [state].
     */
    suspend fun check(currentVersion: String = BuildConfig.VERSION_NAME): ApkCheckResult {
        if (!BuildConfig.IS_GITHUB_FLAVOR) return ApkCheckResult.UP_TO_DATE
        if (_state.value.isBusy) return ApkCheckResult.AVAILABLE

        val release = fetchLatestRelease()
            ?: return if (_state.value.hasUpdate) ApkCheckResult.AVAILABLE else ApkCheckResult.FAILED

        if (_state.value.isBusy) return ApkCheckResult.AVAILABLE

        val isNewer = release.tag.isNotEmpty() && isNewerVersion(currentVersion, release.tag)
        val abis = Build.SUPPORTED_ABIS.toList().ifEmpty { listOf("arm64-v8a", "universal") }
        val asset = release.apkFor(abis)

        if (!isNewer || release.waitingForMyApk) {
            clearDownloads(keepName = null)
            _state.value = ApkUpdateState(
                status = ApkUpdateStatus.UP_TO_DATE,
                release = release,
                asset = asset,
            )
            return ApkCheckResult.UP_TO_DATE
        }

        if (asset == null) {
            _state.value = ApkUpdateState(
                status = ApkUpdateStatus.AVAILABLE,
                release = release,
                asset = null,
            )
            return ApkCheckResult.AVAILABLE
        }

        clearDownloads(keepName = asset.name)
        val destFile = apkFileFor(asset)
        val current = _state.value
        val alreadyReady = current.status == ApkUpdateStatus.READY &&
            current.asset?.name == asset.name &&
            destFile.exists()

        _state.value = ApkUpdateState(
            status = if (alreadyReady) ApkUpdateStatus.READY else ApkUpdateStatus.AVAILABLE,
            release = release,
            asset = asset,
            receivedBytes = if (alreadyReady) asset.size else 0L,
            totalBytes = asset.size,
            progress = if (alreadyReady) 1f else 0f,
            readyFile = if (alreadyReady) destFile else null,
        )
        return ApkCheckResult.AVAILABLE
    }

    /**
     * Downloads and SHA-256 verifies the selected [ApkAsset].
     * When [inAppUpdater] is provided and verification succeeds, immediately hands off to [install].
     */
    suspend fun download(inAppUpdater: InAppUpdater? = null) {
        val current = _state.value
        val asset = current.asset ?: return
        if (current.isBusy) return

        val targetFile: File
        try {
            targetFile = withContext(Dispatchers.IO) { apkFileFor(asset) }
            updateState(status = ApkUpdateStatus.VERIFYING, progress = 1f)
            if (withContext(Dispatchers.IO) { matchesCachedFile(targetFile, asset) }) {
                onDownloadVerified(targetFile, inAppUpdater)
                return
            }
        } catch (e: Exception) {
            updateState(
                status = ApkUpdateStatus.FAILED,
                error = ApkUpdateError.STORAGE,
                errorDetail = e.message,
            )
            return
        }

        val partFile = File("${targetFile.path}.part")
        cancelled = false
        updateState(
            status = ApkUpdateStatus.DOWNLOADING,
            receivedBytes = 0L,
            totalBytes = asset.size,
            progress = 0f,
            readyFile = null,
            error = null,
            errorDetail = null,
        )

        var writing = false
        var out: RandomAccessFile? = null
        try {
            withContext(Dispatchers.IO) {
                val downloadClient = okHttpClient.newBuilder()
                    .readTimeout(30, TimeUnit.SECONDS)
                    .build()
                val request = Request.Builder().url(asset.url).build()
                val call = downloadClient.newCall(request)
                activeCall = call

                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Download answered ${response.code}")
                    }
                    val body = response.body ?: throw IOException("Empty APK response body")
                    val contentLength = body.contentLength()
                    val total = if (contentLength > 0L) contentLength else asset.size

                    partFile.parentFile?.mkdirs()
                    if (partFile.exists()) partFile.delete()
                    out = RandomAccessFile(partFile, "rw")

                    val digest = MessageDigest.getInstance("SHA-256")
                    val buffer = ByteArray(16 * 1024)
                    var received = 0L
                    var lastEmitMs = System.currentTimeMillis()

                    body.byteStream().use { input ->
                        while (true) {
                            if (cancelled) throw IOException("Download cancelled")
                            val read = input.read(buffer)
                            if (read == -1) break
                            writing = true
                            out?.write(buffer, 0, read)
                            writing = false
                            digest.update(buffer, 0, read)
                            received += read

                            val nowMs = System.currentTimeMillis()
                            if (nowMs - lastEmitMs >= 100L) {
                                lastEmitMs = nowMs
                                val progress = if (total > 0L) {
                                    (received.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                updateState(
                                    status = ApkUpdateStatus.DOWNLOADING,
                                    receivedBytes = received,
                                    totalBytes = total,
                                    progress = progress,
                                )
                            }
                        }
                    }

                    writing = true
                    out?.close()
                    out = null
                    writing = false

                    updateState(
                        status = ApkUpdateStatus.VERIFYING,
                        receivedBytes = received,
                        totalBytes = total,
                        progress = 1f,
                    )

                    val actualSha = digest.digest().toHexLower()
                    val sizeMismatch = asset.size > 0L && received != asset.size
                    val shaMismatch = asset.sha256 != null && !actualSha.equals(asset.sha256, ignoreCase = true)
                    if (sizeMismatch || shaMismatch) {
                        deleteQuietly(partFile)
                        updateState(
                            status = ApkUpdateStatus.FAILED,
                            error = ApkUpdateError.CHECKSUM,
                            errorDetail = if (shaMismatch) "SHA-256 digest mismatch" else "Downloaded size mismatch",
                        )
                        return@withContext
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }
                }
            }

            if (_state.value.status != ApkUpdateStatus.FAILED) {
                onDownloadVerified(targetFile, inAppUpdater)
            }
        } catch (e: Exception) {
            withContext(Dispatchers.IO) {
                runCatching { out?.close() }
                deleteQuietly(partFile)
            }
            if (cancelled) {
                updateState(
                    status = ApkUpdateStatus.AVAILABLE,
                    receivedBytes = 0L,
                    totalBytes = asset.size,
                    progress = 0f,
                    error = null,
                    errorDetail = null,
                )
            } else {
                updateState(
                    status = ApkUpdateStatus.FAILED,
                    error = if (writing) ApkUpdateError.STORAGE else ApkUpdateError.NETWORK,
                    errorDetail = e.message,
                )
            }
        } finally {
            activeCall = null
        }
    }

    /**
     * Cancels an in-flight download and returns to [ApkUpdateStatus.AVAILABLE].
     */
    fun cancel() {
        if (_state.value.status != ApkUpdateStatus.DOWNLOADING) return
        cancelled = true
        activeCall?.cancel()
    }

    /**
     * Hands the verified APK file to [InAppUpdater.installApk] when [status] is [ApkUpdateStatus.READY].
     */
    fun install(inAppUpdater: InAppUpdater) {
        val current = _state.value
        val asset = current.asset ?: return
        if (current.status != ApkUpdateStatus.READY) return

        val file = current.readyFile ?: apkFileFor(asset)
        if (!file.exists()) {
            updateState(
                status = ApkUpdateStatus.AVAILABLE,
                readyFile = null,
                progress = 0f,
                receivedBytes = 0L,
            )
            return
        }

        updateState(
            status = ApkUpdateStatus.INSTALLING,
            readyFile = file,
            error = null,
            errorDetail = null,
        )

        inAppUpdater.installApk(file) { result ->
            when (result.status) {
                "success" -> _state.value = ApkUpdateState()
                "aborted" -> updateState(
                    status = ApkUpdateStatus.READY,
                    readyFile = file,
                    progress = 1f,
                    error = null,
                    errorDetail = null,
                )
                "storage" -> updateState(
                    status = ApkUpdateStatus.FAILED,
                    readyFile = file,
                    error = ApkUpdateError.STORAGE,
                    errorDetail = result.message,
                )
                else -> updateState(
                    status = ApkUpdateStatus.FAILED,
                    readyFile = file,
                    error = ApkUpdateError.INSTALL,
                    errorDetail = result.message,
                )
            }
        }
    }

    /**
     * Retries after [ApkUpdateStatus.FAILED]. Re-invokes [install] if the verified APK is intact
     * after an install failure, otherwise restarts [download].
     */
    suspend fun retry(inAppUpdater: InAppUpdater? = null) {
        val current = _state.value
        if (current.status != ApkUpdateStatus.FAILED) return
        val ready = current.readyFile
        if (current.error == ApkUpdateError.INSTALL && ready != null && ready.exists() && inAppUpdater != null) {
            updateState(status = ApkUpdateStatus.READY, readyFile = ready, error = null, errorDetail = null)
            install(inAppUpdater)
            return
        }
        download(inAppUpdater)
    }

    fun reset() {
        cancelled = true
        activeCall?.cancel()
        _state.value = ApkUpdateState()
    }

    private fun onDownloadVerified(file: File, inAppUpdater: InAppUpdater?) {
        val total = _state.value.asset?.size ?: file.length()
        updateState(
            status = ApkUpdateStatus.READY,
            receivedBytes = total,
            totalBytes = total,
            progress = 1f,
            readyFile = file,
            error = null,
            errorDetail = null,
        )
        if (inAppUpdater != null) {
            install(inAppUpdater)
        }
    }

    private fun fetchReleaseApi(): GithubReleaseDetail? {
        val body = getText(AppLinks.GITHUB_RELEASES_API, acceptGithub = true) ?: return null
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        return GithubReleaseDetail.fromReleaseJson(root, fallbackHtmlUrl = AppLinks.GITHUB_RELEASES_WEB)
    }

    private fun fetchMediaBuild(): GithubReleaseDetail? {
        val url = "${AppLinks.GITHUB_MEDIA_BUILDS_API}/${GithubReleaseDetail.APK_EDITION}"
        val body = getText(url, acceptGithub = true) ?: return null
        val arr = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull() ?: return null
        val build = GithubReleaseDetail.fromMediaContents(
            entries = arr,
            htmlUrl = "${AppLinks.GITHUB_MEDIA_BUILDS_WEB}/${GithubReleaseDetail.APK_EDITION}",
        )
        if (build.tag.isEmpty()) return build
        val notes = getText("${AppLinks.GITHUB_MEDIA_RAW}/release-notes/${build.tag}.md")?.trim().orEmpty()
        return build.copy(notes = notes)
    }

    private fun getText(url: String, acceptGithub: Boolean = false): String? {
        val request = Request.Builder()
            .url(url)
            .apply { if (acceptGithub) header("Accept", "application/vnd.github+json") }
            .build()
        return runCatching {
            okHttpClient.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()
    }

    private fun downloadsDir(): File =
        File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }

    private fun apkFileFor(asset: ApkAsset): File {
        val safeName = File(asset.name).name.ifBlank { "looper_update.apk" }
        return File(downloadsDir(), safeName)
    }

    private fun matchesCachedFile(file: File, asset: ApkAsset): Boolean {
        if (!file.exists()) return false
        if (asset.size > 0L && file.length() != asset.size) return false
        val expectedSha = asset.sha256 ?: return true
        val actualSha = computeSha256(file) ?: return false
        return actualSha.equals(expectedSha, ignoreCase = true)
    }

    private fun computeSha256(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().toHexLower()
    }.getOrNull()

    private fun clearDownloads(keepName: String?) {
        runCatching {
            val dir = downloadsDir()
            val safeKeep = keepName?.let { File(it).name }
            dir.listFiles()?.forEach { entry ->
                if (safeKeep != null && entry.name == safeKeep) return@forEach
                entry.deleteRecursively()
            }
        }
    }

    private fun deleteQuietly(file: File) {
        runCatching {
            if (file.exists()) file.delete()
        }
    }

    private fun updateState(
        status: ApkUpdateStatus = _state.value.status,
        release: GithubReleaseDetail? = _state.value.release,
        asset: ApkAsset? = _state.value.asset,
        receivedBytes: Long = _state.value.receivedBytes,
        totalBytes: Long = _state.value.totalBytes,
        progress: Float = _state.value.progress,
        readyFile: File? = _state.value.readyFile,
        error: ApkUpdateError? = _state.value.error,
        errorDetail: String? = _state.value.errorDetail,
    ) {
        _state.value = ApkUpdateState(
            status = status,
            release = release,
            asset = asset,
            receivedBytes = receivedBytes,
            totalBytes = totalBytes,
            progress = progress,
            readyFile = readyFile,
            error = error,
            errorDetail = errorDetail,
        )
    }

    private fun ByteArray.toHexLower(): String =
        joinToString(separator = "") { "%02x".format(it) }

    companion object {
        private const val UPDATES_DIR = "updates"
    }
}
