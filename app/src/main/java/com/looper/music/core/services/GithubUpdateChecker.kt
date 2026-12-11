package com.looper.music.core.services

import android.content.Context
import android.os.Build
import com.looper.music.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

typealias GithubRelease = GithubReleaseInfo

data class GithubReleaseInfo(
    val tag: String,
    val notes: String,
    val htmlUrl: String,
    val apkUrl: String?,
)

@Singleton
class GithubUpdateChecker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: OkHttpClient,
    private val json: Json,
) {
    suspend fun checkLatestRelease(): GithubReleaseInfo? = withContext(Dispatchers.IO) {
        if (!BuildConfig.IS_GITHUB_FLAVOR) return@withContext null
        val req = Request.Builder()
            .url("https://api.github.com/repos/devvlooper/LooperMusic/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .build()
        val body = runCatching {
            http.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null }
        }.getOrNull() ?: return@withContext null

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@withContext null
        val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@withContext null
        val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull
            ?: "https://github.com/devvlooper/LooperMusic/releases"
        val notes = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val assets = root["assets"]?.jsonArray.orEmpty().mapNotNull { it as? kotlinx.serialization.json.JsonObject }

        val onlineApks = assets.filter {
            val name = it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
            name.endsWith(".apk") && name.contains("-online-")
        }.ifEmpty {
            assets.filter { it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().endsWith(".apk", true) }
        }

        val bestAbiUrl = Build.SUPPORTED_ABIS.firstNotNullOfOrNull { abi ->
            onlineApks.firstOrNull {
                it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().contains(abi, ignoreCase = true)
            }?.get("browser_download_url")?.jsonPrimitive?.contentOrNull
        } ?: onlineApks.firstOrNull {
            it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().contains("universal", ignoreCase = true)
        }?.get("browser_download_url")?.jsonPrimitive?.contentOrNull
            ?: onlineApks.firstOrNull()?.get("browser_download_url")?.jsonPrimitive?.contentOrNull

        GithubReleaseInfo(tag = tag, notes = notes, htmlUrl = htmlUrl, apkUrl = bestAbiUrl)
    }

    suspend fun downloadApk(url: String): File? = withContext(Dispatchers.IO) {
        val dest = File(context.cacheDir, "looper_update.apk")
        runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                dest.outputStream().use { out -> resp.body?.byteStream()?.copyTo(out) }
            }
            dest
        }.getOrNull()
    }
}
