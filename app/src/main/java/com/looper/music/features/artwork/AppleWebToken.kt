package com.looper.music.features.artwork

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Scrapes and caches Apple Music's public web JWT from `music.apple.com/us/browse`
 * (`/assets/index*.js`). Shared by PaxSenix lyrics lookup and Apple Music catalog
 * animated artwork / editorial artist banners.
 */
@Singleton
class AppleWebToken @Inject constructor(
    private val http: OkHttpClient,
    private val json: Json,
) {
    private val mutex = Mutex()

    @Volatile private var cachedToken: String? = null
    @Volatile private var expiresAtMs: Long = 0L
    @Volatile private var backoffUntilMs: Long = 0L

    fun invalidate() {
        cachedToken = null
        expiresAtMs = 0L
    }

    suspend fun getToken(forceRefresh: Boolean = false): String? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedToken != null && now < expiresAtMs) {
            return@withContext cachedToken
        }
        if (!forceRefresh && now < backoffUntilMs) {
            return@withContext null
        }

        mutex.withLock {
            val innerNow = System.currentTimeMillis()
            if (!forceRefresh && cachedToken != null && innerNow < expiresAtMs) {
                return@withLock cachedToken
            }
            if (!forceRefresh && innerNow < backoffUntilMs) {
                return@withLock null
            }

            val client = http.newBuilder().callTimeout(10_000L, TimeUnit.MILLISECONDS).build()
            val browseHtml = runCatching {
                val req = Request.Builder()
                    .url(BROWSE_URL)
                    .header("User-Agent", CHROME_UA)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                }
            }.getOrNull()

            if (browseHtml.isNullOrBlank()) {
                setBackoff()
                return@withLock null
            }

            val scriptPath = INDEX_JS_REGEX.find(browseHtml)?.value
                ?: FALLBACK_JS_REGEX.find(browseHtml)?.value
            if (scriptPath == null) {
                setBackoff()
                return@withLock null
            }

            val scriptBody = runCatching {
                val req = Request.Builder()
                    .url("https://music.apple.com$scriptPath")
                    .header("User-Agent", CHROME_UA)
                    .header("Accept", "*/*")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string() else null
                }
            }.getOrNull()

            if (scriptBody.isNullOrBlank()) {
                setBackoff()
                return@withLock null
            }

            val jwt = QUOTED_JWT_REGEX.findAll(scriptBody)
                .map { it.groupValues[1] }
                .firstOrNull { it.length > 50 }
                ?: RAW_JWT_REGEX.find(scriptBody)?.value

            if (jwt.isNullOrBlank()) {
                setBackoff()
                return@withLock null
            }

            val expSec = extractExpFromJwt(jwt)
            expiresAtMs = if (expSec != null) {
                (expSec * 1000L) - 60_000L
            } else {
                innerNow + 12L * 3_600_000L
            }
            cachedToken = jwt
            backoffUntilMs = 0L
            jwt
        }
    }

    private fun setBackoff() {
        backoffUntilMs = System.currentTimeMillis() + BACKOFF_MS
    }

    private fun extractExpFromJwt(jwt: String): Long? = runCatching {
        val parts = jwt.split('.')
        if (parts.size < 2) return null
        var payload = parts[1]
        while (payload.length % 4 != 0) payload += "="
        val decoded = String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
        json.parseToJsonElement(decoded).jsonObject["exp"]?.jsonPrimitive?.longOrNull
    }.getOrNull()

    companion object {
        private const val BROWSE_URL = "https://music.apple.com/us/browse"
        private const val BACKOFF_MS = 15L * 60_000L
        private const val CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36"

        private val INDEX_JS_REGEX = Regex("""/(?:assets/index(?:-legacy)?(?:[~-][a-zA-Z0-9_.]*)?\.js)""")
        private val FALLBACK_JS_REGEX = Regex("""/assets/index[a-zA-Z0-9_\-.]*\.js""")
        private val QUOTED_JWT_REGEX = Regex(""""(ey[a-zA-Z0-9_-]+\.ey[a-zA-Z0-9_-]+\.[a-zA-Z0-9_-]+)"""")
        private val RAW_JWT_REGEX = Regex("""ey[a-zA-Z0-9_-]{20,}\.ey[a-zA-Z0-9_-]{20,}\.[a-zA-Z0-9_-]{20,}""")
    }
}
