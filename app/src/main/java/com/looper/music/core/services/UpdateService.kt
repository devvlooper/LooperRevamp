package com.looper.music.core.services

import android.content.Context
import com.looper.music.BuildConfig
import com.looper.music.core.defaults.AppLinks
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.platform.InAppUpdater
import com.looper.music.platform.UpdateNotifier
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates in-app update checks across `github` and `play` build flavors,
 * deduplicates update notifications via [AppJsonStore] (`update_notified_version`),
 * and drives the `ApkUpdateSheet` / Play restart prompt visibility state.
 */
@Singleton
class UpdateService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val githubUpdateChecker: GithubUpdateChecker,
    private val apkUpdateNotifier: ApkUpdateNotifier,
    private val appJsonStore: AppJsonStore,
) {
    val apkUpdateState: StateFlow<ApkUpdateState> = apkUpdateNotifier.state

    private val _showUpdateSheet = MutableStateFlow(false)
    val showUpdateSheet: StateFlow<Boolean> = _showUpdateSheet.asStateFlow()

    private val _showPlayRestartPrompt = MutableStateFlow(false)
    val showPlayRestartPrompt: StateFlow<Boolean> = _showPlayRestartPrompt.asStateFlow()

    private val _latestReleaseInfo = MutableStateFlow<GithubReleaseInfo?>(null)
    val latestReleaseInfo: StateFlow<GithubReleaseInfo?> = _latestReleaseInfo.asStateFlow()

    /**
     * Launch-time update check for the `github` flavor.
     * Opens [showUpdateSheet] when a newer release with a matching APK is available
     * and the user has not dismissed that release tag.
     */
    suspend fun checkOnLaunch(notifyIfNoApk: Boolean = true): Boolean {
        if (!BuildConfig.IS_GITHUB_FLAVOR) return false

        val result = apkUpdateNotifier.check()
        if (result != ApkCheckResult.AVAILABLE) return false

        val state = apkUpdateNotifier.state.value
        val release = state.release ?: return false
        syncLegacyReleaseInfo(release, state.asset)

        if (state.asset == null) {
            if (notifyIfNoApk) {
                announceOnce(
                    key = release.tag,
                    title = "Update available",
                    body = "Looper Music ${release.tag} is available on GitHub.",
                    url = release.htmlUrl,
                )
            }
            return false
        }

        val dismissed = readStoredString(KEY_DISMISSED_VERSION)
        if (dismissed == release.tag) return false

        _showUpdateSheet.value = true
        return true
    }

    /**
     * User-initiated check from Settings > About.
     * Opens [showUpdateSheet] for both [ApkCheckResult.AVAILABLE] and [ApkCheckResult.UP_TO_DATE]
     * so the user sees release notes or the up-to-date state.
     */
    suspend fun checkForUpdates(): ApkCheckResult {
        if (!BuildConfig.IS_GITHUB_FLAVOR) return ApkCheckResult.UP_TO_DATE
        val result = apkUpdateNotifier.check()
        val state = apkUpdateNotifier.state.value
        state.release?.let { syncLegacyReleaseInfo(it, state.asset) }

        if (result == ApkCheckResult.AVAILABLE || result == ApkCheckResult.UP_TO_DATE) {
            _showUpdateSheet.value = true
        }
        return result
    }

    /**
     * Silent background check that posts a single system notification per release tag
     * via [UpdateNotifier.show] when notifications are enabled.
     */
    suspend fun checkAndNotify(): GithubReleaseDetail? {
        if (!BuildConfig.IS_GITHUB_FLAVOR) return null
        val result = apkUpdateNotifier.check()
        if (result != ApkCheckResult.AVAILABLE) return null
        val state = apkUpdateNotifier.state.value
        val release = state.release ?: return null
        syncLegacyReleaseInfo(release, state.asset)

        announceOnce(
            key = release.tag,
            title = "Update available",
            body = "Looper Music ${release.tag} is available on GitHub.",
            url = release.htmlUrl,
        )
        return release
    }

    /**
     * Direct GitHub release lookup via [GithubUpdateChecker] for callers consuming [GithubReleaseInfo].
     */
    suspend fun fetchLatestGithubReleaseInfo(): GithubReleaseInfo? {
        if (!BuildConfig.IS_GITHUB_FLAVOR) return null
        val info = githubUpdateChecker.checkLatestRelease()
        _latestReleaseInfo.value = info
        return info
    }

    /**
     * Posts an update notification once per [key] using `update_notified_version` in [AppJsonStore].
     */
    suspend fun announceOnce(
        key: String,
        title: String,
        body: String,
        url: String,
    ): Boolean {
        if (key.isBlank()) return false
        val alreadyNotified = readStoredString(KEY_NOTIFIED_VERSION)
        if (alreadyNotified == key) return false

        val posted = UpdateNotifier.show(
            context = context,
            title = title,
            body = body,
            url = url,
        )
        if (posted) {
            appJsonStore.putJson(KEY_NOTIFIED_VERSION, key)
        }
        return posted
    }

    /**
     * Runs Google Play's flexible in-app update check on `play` builds.
     */
    suspend fun checkPlayUpdate(inAppUpdater: InAppUpdater) {
        if (BuildConfig.IS_GITHUB_FLAVOR) return
        inAppUpdater.checkAndStart { result ->
            when (result.status) {
                "downloaded" -> _showPlayRestartPrompt.value = true
                "notAllowed", "failed" -> {
                    val key = "play:${result.versionCode}"
                    if (readStoredStringSync(KEY_NOTIFIED_VERSION) != key) {
                        UpdateNotifier.show(
                            context = context,
                            title = "Update available",
                            body = "A new version of Looper Music is available on Google Play.",
                            url = AppLinks.PLAY_STORE_WEB,
                        )
                    }
                }
            }
        }
    }

    fun onPlayUpdateDownloaded() {
        _showPlayRestartPrompt.value = true
    }

    fun completePlayUpdate(inAppUpdater: InAppUpdater) {
        _showPlayRestartPrompt.value = false
        inAppUpdater.completeUpdate()
    }

    fun dismissPlayRestartPrompt() {
        _showPlayRestartPrompt.value = false
    }

    fun openUpdateSheet() {
        _showUpdateSheet.value = true
    }

    fun hideUpdateSheet() {
        _showUpdateSheet.value = false
    }

    /**
     * Records "No thanks" / "Later" for the currently offered release tag and closes the sheet.
     */
    suspend fun dismissCurrentRelease() {
        val tag = apkUpdateNotifier.state.value.release?.tag
        if (!tag.isNullOrBlank()) {
            appJsonStore.putJson(KEY_DISMISSED_VERSION, tag)
        }
        _showUpdateSheet.value = false
    }

    suspend fun downloadUpdate(inAppUpdater: InAppUpdater? = null) {
        apkUpdateNotifier.download(inAppUpdater)
    }

    fun cancelDownload() {
        apkUpdateNotifier.cancel()
    }

    fun installReadyUpdate(inAppUpdater: InAppUpdater) {
        apkUpdateNotifier.install(inAppUpdater)
    }

    suspend fun retryUpdate(inAppUpdater: InAppUpdater? = null) {
        apkUpdateNotifier.retry(inAppUpdater)
    }

    private fun syncLegacyReleaseInfo(release: GithubReleaseDetail, asset: ApkAsset?) {
        _latestReleaseInfo.value = GithubReleaseInfo(
            tag = release.tag,
            notes = release.notes,
            htmlUrl = release.htmlUrl,
            apkUrl = asset?.url,
        )
    }

    private suspend fun readStoredString(key: String): String? =
        appJsonStore.getJson<String>(key)
            ?: appJsonStore.getString(key)?.trim()?.trim('"')?.takeIf { it.isNotEmpty() }

    private fun readStoredStringSync(key: String): String? =
        appJsonStore.getJsonSync<String>(key)
            ?: appJsonStore.getStringSync(key)?.trim()?.trim('"')?.takeIf { it.isNotEmpty() }

    companion object {
        const val KEY_NOTIFIED_VERSION = "update_notified_version"
        const val KEY_DISMISSED_VERSION = "update_dismissed_version"
    }
}
