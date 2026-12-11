package com.looper.music.features.online

import com.looper.music.core.defaults.OnlineQuality
import com.looper.music.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 1:1 port of `OnlineSettings` (`lib/features/online/data/online_settings.dart`).
 */
data class OnlineSettings(
    val enabled: Boolean = false,
    val contentRegion: String = "US",
    val quality: OnlineQuality = OnlineQuality.High,
    val downloadDir: String? = null,
)

/**
 * 1:1 port of `OnlineSettingsNotifier` (`lib/features/online/data/online_settings.dart`).
 */
@Singleton
class OnlineSettingsNotifier @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    val state: Flow<OnlineSettings> = settingsRepository.settings.map { s ->
        OnlineSettings(
            enabled = s.enableInternet,
            contentRegion = s.contentRegion ?: "US",
            quality = s.onlineDownloadQuality,
            downloadDir = s.onlineDownloadDir,
        )
    }

    suspend fun setEnabled(enabled: Boolean) {
        settingsRepository.updateEnableInternet(enabled)
    }

    suspend fun setContentRegion(region: String?) {
        settingsRepository.updateContentRegion(region)
    }

    suspend fun setQuality(quality: OnlineQuality) {
        settingsRepository.updateOnlineDownloadQuality(quality)
    }

    suspend fun setDownloadDir(dir: String?) {
        settingsRepository.updateOnlineDownloadDir(dir)
    }
}
