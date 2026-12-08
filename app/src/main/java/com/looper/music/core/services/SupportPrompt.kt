package com.looper.music.core.services

import com.looper.music.BuildConfig
import com.looper.music.core.defaults.AppLinks
import com.looper.music.core.preferences.AppJsonStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remote schedule and enablement evaluated for the Support Us (Ko-fi / GitHub Star) sheet.
 */
data class SupportSchedule(
    val shouldShow: Boolean,
    val defaultDays: Int = SupportPrompt.DEFAULT_DAYS,
    val starDays: Int = SupportPrompt.STAR_DAYS,
    val kofiDays: Int = SupportPrompt.KOFI_DAYS,
    val noThanksDays: Int = SupportPrompt.DEFAULT_DAYS,
) {
    companion object {
        val SKIP = SupportSchedule(shouldShow = false)
    }
}

/**
 * Remote alert / announcement from `media/messages.json`.
 */
data class RemoteMessage(
    val id: String,
    val title: String,
    val body: String,
    val backdrop: String? = null,
    val button: String? = null,
    val url: String? = null,
    val minVersion: String? = null,
    val start: LocalDate? = null,
    val end: LocalDate? = null,
) {
    companion object {
        fun fromJson(obj: JsonObject): RemoteMessage? {
            if (obj["enabled"]?.jsonPrimitive?.booleanOrNull == false) return null
            val id = obj.nonEmptyString("id") ?: return null
            val title = obj.nonEmptyString("title") ?: return null
            val body = obj.nonEmptyString("body") ?: return null

            val rawUrl = obj.nonEmptyString("url")
            val safeUrl = rawUrl?.takeIf { candidate ->
                val scheme = runCatching { URI(candidate).scheme?.lowercase() }.getOrNull()
                scheme == "https" || scheme == "http"
            }

            return RemoteMessage(
                id = id,
                title = title,
                body = body,
                backdrop = obj.nonEmptyString("backdrop"),
                button = obj.nonEmptyString("button"),
                url = safeUrl,
                minVersion = obj.nonEmptyString("minVersion"),
                start = obj.nonEmptyString("start")?.let(::parseUtcDate),
                end = obj.nonEmptyString("end")?.let(::parseUtcDate),
            )
        }
    }
}

/**
 * Decides when the "Support Looper" sheet opens automatically.
 *
 * First open after install, then every [DEFAULT_DAYS] (3) days. Tapping "Star on GitHub"
 * extends the wait to [STAR_DAYS] (5), Ko-fi to [KOFI_DAYS] (7), and "No, thanks" keeps
 * `noThanksDays` (defaulting to [DEFAULT_DAYS]). Non-Play builds can override intervals and
 * `enabled` via `media/support.json` (fetched at most once per UTC day when internet is allowed).
 *
 * State is stored in [AppJsonStore] under `"support_sheet"` so it is excluded from backups.
 */
@Singleton
class SupportPrompt @Inject constructor(
    private val appJsonStore: AppJsonStore,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    /**
     * Evaluates whether the Support Us sheet should open automatically now.
     */
    suspend fun checkDue(
        allowInternet: Boolean,
        isPlayFlavor: Boolean = !BuildConfig.IS_GITHUB_FLAVOR,
        today: LocalDate = currentUtcDay(),
    ): SupportSchedule {
        val data = readStoreMap(appJsonStore, STORE_KEY).toMutableMap()
        if (data["dismissed"]?.jsonPrimitive?.booleanOrNull == true) {
            return SupportSchedule.SKIP
        }

        val remote = loadDailyRemoteMap(
            appJsonStore = appJsonStore,
            okHttpClient = okHttpClient,
            json = json,
            storeKey = STORE_KEY,
            data = data,
            url = AppLinks.REMOTE_SUPPORT_CONFIG,
            today = today,
            allowInternet = allowInternet,
            isPlayFlavor = isPlayFlavor,
        )

        if (remote != null && remote["enabled"]?.jsonPrimitive?.booleanOrNull == false) {
            return SupportSchedule.SKIP
        }

        val effDefault = remote?.positiveInt("defaultDays") ?: DEFAULT_DAYS
        val effStar = remote?.positiveInt("starDays") ?: STAR_DAYS
        val effKofi = remote?.positiveInt("kofiDays") ?: KOFI_DAYS
        val effNoThanks = remote?.positiveInt("noThanksDays") ?: effDefault

        val last = data["lastShown"]?.jsonPrimitive?.contentOrNull?.let(::parseUtcDate)
        val wait = data["intervalDays"]?.jsonPrimitive?.intOrNull ?: effDefault
        val due = last == null || ChronoUnit.DAYS.between(last, today) >= wait
        if (!due) return SupportSchedule.SKIP

        return SupportSchedule(
            shouldShow = true,
            defaultDays = effDefault,
            starDays = effStar,
            kofiDays = effKofi,
            noThanksDays = effNoThanks,
        )
    }

    /**
     * Whether the support sheet is due based on local schedule state alone.
     */
    suspend fun isDue(): Boolean = checkDue(allowInternet = false).shouldShow

    /**
     * Call whenever the Support Us sheet opens: restarts the wait timer at [waitDays].
     */
    suspend fun markShown(
        waitDays: Int = DEFAULT_DAYS,
        today: LocalDate = currentUtcDay(),
    ) {
        val data = readStoreMap(appJsonStore, STORE_KEY).toMutableMap()
        data["lastShown"] = JsonPrimitive(utcDayIso(today))
        data["intervalDays"] = JsonPrimitive(waitDays.coerceAtLeast(1))
        appJsonStore.putJsonElement(STORE_KEY, JsonObject(data))
    }

    /**
     * Extends this showing's wait interval to [days] (e.g. after tapping Star or Ko-fi).
     */
    suspend fun extendTo(days: Int) {
        val data = readStoreMap(appJsonStore, STORE_KEY).toMutableMap()
        data["intervalDays"] = JsonPrimitive(days.coerceAtLeast(1))
        appJsonStore.putJsonElement(STORE_KEY, JsonObject(data))
    }

    /**
     * Suppresses future automatic support prompts (Settings can still open the sheet manually).
     */
    suspend fun dismissForever() {
        val data = readStoreMap(appJsonStore, STORE_KEY).toMutableMap()
        data["dismissed"] = JsonPrimitive(true)
        appJsonStore.putJsonElement(STORE_KEY, JsonObject(data))
    }

    /**
     * Convenience delegation to check `media/messages.json` for an unseen active [RemoteMessage].
     */
    suspend fun checkRemoteMessageDue(
        allowInternet: Boolean,
        isPlayFlavor: Boolean = !BuildConfig.IS_GITHUB_FLAVOR,
        appVersion: String = BuildConfig.VERSION_NAME,
        today: LocalDate = currentUtcDay(),
    ): RemoteMessage? = evaluateRemoteMessageDue(
        appJsonStore = appJsonStore,
        okHttpClient = okHttpClient,
        json = json,
        allowInternet = allowInternet,
        isPlayFlavor = isPlayFlavor,
        appVersion = appVersion,
        today = today,
    )

    /**
     * Convenience delegation to mark a [RemoteMessage] as seen in `remote_messages_v1`.
     */
    suspend fun markRemoteMessageSeen(id: String) {
        markRemoteMessageIdSeen(appJsonStore, id)
    }

    companion object {
        const val DEFAULT_DAYS = 3
        const val STAR_DAYS = 5
        const val KOFI_DAYS = 7
        const val STORE_KEY = "support_sheet"
    }
}

/**
 * Checks `media/messages.json` at most once per UTC day (non-Play builds, internet allowed)
 * and returns an unseen active [RemoteMessage] matching UTC start/end dates and `minVersion`.
 */
@Singleton
class RemoteMessagePrompt @Inject constructor(
    private val appJsonStore: AppJsonStore,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    suspend fun checkDue(
        allowInternet: Boolean,
        isPlayFlavor: Boolean = !BuildConfig.IS_GITHUB_FLAVOR,
        appVersion: String = BuildConfig.VERSION_NAME,
        today: LocalDate = currentUtcDay(),
    ): RemoteMessage? = evaluateRemoteMessageDue(
        appJsonStore = appJsonStore,
        okHttpClient = okHttpClient,
        json = json,
        allowInternet = allowInternet,
        isPlayFlavor = isPlayFlavor,
        appVersion = appVersion,
        today = today,
    )

    suspend fun markSeen(id: String) {
        markRemoteMessageIdSeen(appJsonStore, id)
    }

    companion object {
        const val STORE_KEY = "remote_messages_v1"
    }
}

private suspend fun evaluateRemoteMessageDue(
    appJsonStore: AppJsonStore,
    okHttpClient: OkHttpClient,
    json: Json,
    allowInternet: Boolean,
    isPlayFlavor: Boolean,
    appVersion: String,
    today: LocalDate,
): RemoteMessage? {
    val data = readStoreMap(appJsonStore, RemoteMessagePrompt.STORE_KEY).toMutableMap()
    val raw = loadDailyRemoteMap(
        appJsonStore = appJsonStore,
        okHttpClient = okHttpClient,
        json = json,
        storeKey = RemoteMessagePrompt.STORE_KEY,
        data = data,
        url = AppLinks.REMOTE_MESSAGES,
        today = today,
        allowInternet = allowInternet,
        isPlayFlavor = isPlayFlavor,
    ) ?: return null

    val message = RemoteMessage.fromJson(raw) ?: return null

    val seenIds = (data["seenIds"] as? JsonArray)
        ?.mapNotNull { it.jsonPrimitive.contentOrNull }
        .orEmpty()
    if (message.id in seenIds) return null

    if (message.start != null && today.isBefore(message.start)) return null
    if (message.end != null && today.isAfter(message.end)) return null

    if (message.minVersion != null && isNewerVersion(appVersion, message.minVersion)) {
        return null
    }

    return message
}

private suspend fun markRemoteMessageIdSeen(
    appJsonStore: AppJsonStore,
    id: String,
) {
    if (id.isBlank()) return
    val data = readStoreMap(appJsonStore, RemoteMessagePrompt.STORE_KEY).toMutableMap()
    val seen = (data["seenIds"] as? JsonArray)
        ?.mapNotNull { it.jsonPrimitive.contentOrNull }
        ?.toMutableList()
        ?: mutableListOf()
    if (id !in seen) {
        seen.add(id)
        data["seenIds"] = JsonArray(seen.map { JsonPrimitive(it) })
        appJsonStore.putJsonElement(RemoteMessagePrompt.STORE_KEY, JsonObject(data))
    }
}

private suspend fun readStoreMap(
    appJsonStore: AppJsonStore,
    storeKey: String,
): Map<String, JsonElement> =
    (appJsonStore.getJsonElement(storeKey) as? JsonObject)?.toMap() ?: emptyMap()

private suspend fun loadDailyRemoteMap(
    appJsonStore: AppJsonStore,
    okHttpClient: OkHttpClient,
    json: Json,
    storeKey: String,
    data: MutableMap<String, JsonElement>,
    url: String,
    today: LocalDate,
    allowInternet: Boolean,
    isPlayFlavor: Boolean,
): JsonObject? {
    if (isPlayFlavor) return null

    val todayIso = utcDayIso(today)
    val lastFetchDay = data["lastFetchDay"]?.jsonPrimitive?.contentOrNull?.let(::parseUtcDate)
    if (allowInternet && lastFetchDay != today) {
        withContext(Dispatchers.IO) {
            runCatching {
                val client = okHttpClient.newBuilder()
                    .readTimeout(8, TimeUnit.SECONDS)
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .build()
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    when (resp.code) {
                        200 -> {
                            val body = resp.body?.string()
                            val parsed = body?.let {
                                runCatching { json.parseToJsonElement(it) }.getOrNull()
                            } as? JsonObject
                            if (parsed != null) {
                                data["remoteConfig"] = parsed
                            }
                            data["lastFetchDay"] = JsonPrimitive(todayIso)
                            appJsonStore.putJsonElement(storeKey, JsonObject(data))
                        }
                        404 -> {
                            data.remove("remoteConfig")
                            data["lastFetchDay"] = JsonPrimitive(todayIso)
                            appJsonStore.putJsonElement(storeKey, JsonObject(data))
                        }
                    }
                }
            }
        }
    }

    return data["remoteConfig"] as? JsonObject
}

private fun currentUtcDay(): LocalDate = LocalDate.now(ZoneOffset.UTC)

private fun utcDayIso(day: LocalDate): String =
    day.atStartOfDay(ZoneOffset.UTC).toInstant().toString()

private fun parseUtcDate(raw: String): LocalDate? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return runCatching { LocalDate.parse(trimmed) }.getOrNull()
        ?: runCatching { Instant.parse(trimmed).atZone(ZoneOffset.UTC).toLocalDate() }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(trimmed).atZoneSameInstant(ZoneOffset.UTC).toLocalDate() }.getOrNull()
        ?: runCatching {
            val datePart = trimmed.substringBefore('T')
            LocalDate.parse(datePart)
        }.getOrNull()
}

private fun JsonObject.positiveInt(key: String): Int? {
    val value = this[key]?.jsonPrimitive?.intOrNull ?: return null
    return if (value >= 1) value else null
}

private fun JsonObject.nonEmptyString(key: String): String? {
    val value = this[key]?.jsonPrimitive?.contentOrNull?.trim() ?: return null
    return value.ifEmpty { null }
}
