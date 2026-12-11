package com.looper.music.features.microg

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.webkit.CookieManager
import com.looper.music.platform.SecretBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 1:1 port of `MicrogInfo` (`lib/features/microg/data/microg_platform.dart`).
 */
data class MicrogInfo(
    val variant: String,
    val accountType: String? = null,
) {
    val usable: Boolean get() = accountType != null
}

/**
 * 1:1 port of `MicrogException` (`lib/features/microg/data/microg_platform.dart`).
 */
class MicrogException(override val message: String) : Exception(message)

/**
 * 1:1 port of `MicrogPlatform` (`lib/features/microg/data/microg_platform.dart`).
 */
object MicrogPlatform {
    private const val WEBLOGIN_SCOPE =
        "weblogin:service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"

    private val candidatePackages = listOf(
        "app.revanced.android.gms" to ("revanced" to "com.google"),
        "org.microg.gms" to ("microg" to "com.google"),
        "com.mgoogle.android.gms" to ("vanced" to "com.google"),
        "com.google.android.gms" to ("playServices" to null),
    )

    suspend fun detect(context: Context): MicrogInfo = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        for ((pkg, pair) in candidatePackages) {
            val installed = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
            }.isSuccess
            if (installed) {
                return@withContext MicrogInfo(variant = pair.first, accountType = pair.second)
            }
        }
        MicrogInfo(variant = "none")
    }

    suspend fun webCookies(url: String): String? = withContext(Dispatchers.Main) {
        runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
    }

    suspend fun clearWebCookies() = withContext(Dispatchers.Main) {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    fun seal(text: String): String = SecretBox.seal(text)

    fun open(text: String): String? = SecretBox.open(text)
}
