package com.looper.music.playback.dsp

import android.content.Context
import com.looper.music.core.preferences.AppJsonStore
import com.looper.music.platform.AudioDeviceSummary
import com.looper.music.platform.AudioOutputInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
data class AutoEqIndexEntry(
    val name: String,
    val path: String,
    val source: String = "",
    val foldedName: String = "",
)

@Serializable
enum class AutoEqFilterType {
    PEAKING,
    LOW_SHELF,
    HIGH_SHELF,
    ;

    companion object {
        fun fromCode(code: String): AutoEqFilterType = when (code.uppercase()) {
            "LSC" -> LOW_SHELF
            "HSC" -> HIGH_SHELF
            else -> PEAKING
        }
    }
}

@Serializable
data class ParametricFilter(
    val enabled: Boolean,
    val type: String, // PK, LSC, HSC
    val freqHz: Double,
    val gainDb: Double,
    val q: Double,
) {
    val filterType: AutoEqFilterType
        get() = AutoEqFilterType.fromCode(type)
}

typealias AutoEqFilter = ParametricFilter

@Serializable
data class AutoEqProfile(
    val id: String = "",
    val name: String,
    val source: String = "AutoEQ",
    val preampDb: Double,
    val filters: List<ParametricFilter>,
    val rawText: String = "",
)

@Serializable
private data class CachedAutoEqIndex(
    val timestamp: Long = 0L,
    val items: List<AutoEqIndexEntry> = emptyList(),
)

/**
 * Headphone correction profile download, 7-day caching in [AppJsonStore],
 * ParametricEQ parsing, `autoEqBass` (105 Hz low-shelf) & `autoEqTilt` (1000 Hz tilt)
 * filter synthesis, speaker auto-bypass, and per-device auto-switch (`autoeq_devices_v1`).
 */
typealias AutoEqService = AutoEqRepository

@Singleton
class AutoEqRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: OkHttpClient,
    private val json: Json,
    private val jsonStore: AppJsonStore,
) {
    companion object {
        private const val INDEX_URL =
            "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/INDEX.md"
        private const val RESULTS_BASE =
            "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"
        private const val INDEX_CACHE_KEY = "autoeq_index_v1"
        private const val PROFILE_CACHE_PREFIX = "autoeq_profile_"
        const val DEVICES_CACHE_KEY = "autoeq_devices_v1"
        private const val SEVEN_DAYS_MS = 7L * 24 * 3600 * 1000L

        fun fold(s: String): String = s.lowercase().replace(Regex("[^a-z0-9]"), "")

        fun deviceKey(device: AudioDeviceSummary?): String {
            if (device == null) return "speaker"
            return when (device.kind) {
                "speaker" -> "speaker"
                "wired" -> "wired"
                "bluetooth" -> "bt:${device.name?.takeIf { it.isNotBlank() } ?: "unknown"}"
                "usb" -> "usb:${device.name?.takeIf { it.isNotBlank() } ?: "dac"}"
                else -> "${device.kind}:${device.name.orEmpty()}"
            }
        }
    }

    private val legacyCacheDir: File by lazy { File(context.filesDir, "autoeq").apply { mkdirs() } }
    private val _index = MutableStateFlow<List<AutoEqIndexEntry>>(emptyList())
    val index: StateFlow<List<AutoEqIndexEntry>> = _index.asStateFlow()

    fun isSpeakerOutput(): Boolean {
        val kind = AudioOutputInfo.collect(context).activeDevice?.kind
        return kind == null || kind == "speaker"
    }

    fun currentDeviceKey(): String = deviceKey(AudioOutputInfo.collect(context).activeDevice)

    suspend fun loadIndex(forceRefresh: Boolean = false): List<AutoEqIndexEntry> = withContext(Dispatchers.IO) {
        if (!forceRefresh && _index.value.isNotEmpty()) return@withContext _index.value

        if (!forceRefresh) {
            val cached = jsonStore.getJson<CachedAutoEqIndex>(INDEX_CACHE_KEY)
            if (cached != null &&
                cached.items.isNotEmpty() &&
                System.currentTimeMillis() - cached.timestamp < SEVEN_DAYS_MS
            ) {
                _index.value = cached.items
                return@withContext cached.items
            }

            // Migrate legacy disk cache if present
            val legacyFile = File(legacyCacheDir, "index_v1.json")
            if (legacyFile.exists() && System.currentTimeMillis() - legacyFile.lastModified() < SEVEN_DAYS_MS) {
                val legacyItems = runCatching {
                    json.decodeFromString<List<AutoEqIndexEntry>>(legacyFile.readText())
                }.getOrNull()
                if (!legacyItems.isNullOrEmpty()) {
                    _index.value = legacyItems
                    jsonStore.putJson(
                        INDEX_CACHE_KEY,
                        CachedAutoEqIndex(legacyFile.lastModified(), legacyItems),
                    )
                    return@withContext legacyItems
                }
            }
        }

        val req = Request.Builder().url(INDEX_URL).build()
        val md = runCatching {
            http.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null }
        }.getOrNull() ?: return@withContext _index.value

        val parsed = parseIndexMd(md)
        if (parsed.isNotEmpty()) {
            _index.value = parsed
            jsonStore.putJson(
                INDEX_CACHE_KEY,
                CachedAutoEqIndex(System.currentTimeMillis(), parsed),
            )
        }
        parsed
    }

    fun search(query: String): List<AutoEqIndexEntry> {
        val folded = fold(query)
        if (folded.isEmpty()) return _index.value.take(50)
        val matches = _index.value.filter { it.foldedName.contains(folded) }
        return matches.sortedWith(
            compareByDescending<AutoEqIndexEntry> { it.foldedName.startsWith(folded) }
                .thenBy { it.name.lowercase() }
        ).take(80)
    }

    suspend fun fetchProfile(entry: AutoEqIndexEntry): AutoEqProfile? = withContext(Dispatchers.IO) {
        val cacheKey = "$PROFILE_CACHE_PREFIX${fold(entry.path)}"
        jsonStore.getJson<AutoEqProfile>(cacheKey)?.let { return@withContext it }

        // Check legacy cache file if present
        val legacyFile = File(legacyCacheDir, "profile_${fold(entry.path)}.json")
        if (legacyFile.exists()) {
            runCatching { json.decodeFromString<AutoEqProfile>(legacyFile.readText()) }
                .getOrNull()
                ?.let { profile ->
                    jsonStore.putJson(cacheKey, profile)
                    return@withContext profile
                }
        }

        val modelName = entry.path.trimEnd('/').substringAfterLast('/')
        val encodedModel = URLEncoder.encode(modelName, "UTF-8").replace("+", "%20")
        val encodedEntry = URLEncoder.encode(entry.name, "UTF-8").replace("+", "%20")
        val base = "$RESULTS_BASE/${entry.path.trimEnd('/')}"

        val text = fetchText("$base/$encodedModel%20ParametricEQ.txt")
            ?: fetchText("$base/$encodedEntry%20ParametricEQ.txt")
            ?: fetchText("$base/ParametricEQ.txt")
            ?: return@withContext null

        val profile = parseParametricEq(
            name = entry.name,
            raw = text,
            id = entry.path,
            source = entry.source.ifBlank { "AutoEQ" },
        )
        jsonStore.putJson(cacheKey, profile)
        profile
    }

    fun parseParametricEq(
        name: String,
        raw: String,
        id: String = name,
        source: String = "AutoEQ",
    ): AutoEqProfile {
        var preamp = 0.0
        val filters = mutableListOf<ParametricFilter>()
        val filterRegex = Regex(
            """Filter\s+\d+:\s+(ON|OFF)\s+(PK|LSC|HSC)\s+Fc\s+([\d.]+)\s+Hz\s+Gain\s+([+-]?[\d.]+)\s+dB\s+Q\s+([\d.]+)""",
            RegexOption.IGNORE_CASE,
        )

        for (line in raw.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("Preamp:", ignoreCase = true)) {
                preamp = trimmed.substringAfter(":")
                    .replace("dB", "", ignoreCase = true)
                    .trim()
                    .toDoubleOrNull() ?: 0.0
            } else {
                filterRegex.find(trimmed)?.let { m ->
                    filters += ParametricFilter(
                        enabled = m.groupValues[1].equals("ON", ignoreCase = true),
                        type = m.groupValues[2].uppercase(),
                        freqHz = m.groupValues[3].toDoubleOrNull() ?: 1000.0,
                        gainDb = (m.groupValues[4].toDoubleOrNull() ?: 0.0).coerceIn(-12.0, 8.0),
                        q = (m.groupValues[5].toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1),
                    )
                }
            }
        }

        val maxBoost = filters.filter { it.enabled && it.gainDb > 0.0 }.maxOfOrNull { it.gainDb } ?: 0.0
        if (maxBoost > 0.0 && -preamp < maxBoost) {
            preamp = -maxBoost
        }

        return AutoEqProfile(
            id = id,
            name = name,
            source = source,
            preampDb = preamp,
            filters = filters,
            rawText = raw,
        )
    }

    /**
     * Synthesizes effective preamp and parametric filter list including
     * `autoEqBass` (`105 Hz` low-shelf) and `autoEqTilt` (`1000 Hz` tilt).
     * Automatically returns empty filters + 0 dB preamp when [isSpeaker] is true.
     */
    fun synthesizeFilters(
        profile: AutoEqProfile,
        bassDb: Double = 0.0,
        tiltDbPerOct: Double = 0.0,
        isSpeaker: Boolean = isSpeakerOutput(),
    ): Pair<Double, List<ParametricFilter>> {
        if (isSpeaker) return 0.0 to emptyList()
        val clampedBass = bassDb.coerceIn(-12.0, 12.0)
        val clampedTilt = tiltDbPerOct.coerceIn(-1.5, 1.5)
        val effectivePreamp = profile.preampDb - max(0.0, clampedBass) - max(0.0, clampedTilt * 2.5)
        val out = profile.filters.filter { it.enabled }.toMutableList()
        if (clampedBass != 0.0) {
            out += ParametricFilter(
                enabled = true,
                type = "LSC",
                freqHz = 105.0,
                gainDb = clampedBass,
                q = 0.70,
            )
        }
        if (clampedTilt != 0.0) {
            // 1000 Hz tilt represented via complementary 1000 Hz shelf stages
            out += ParametricFilter(
                enabled = true,
                type = "HSC",
                freqHz = 1000.0,
                gainDb = clampedTilt * 2.5,
                q = 0.50,
            )
            out += ParametricFilter(
                enabled = true,
                type = "LSC",
                freqHz = 1000.0,
                gainDb = -clampedTilt * 2.5,
                q = 0.50,
            )
        }
        return effectivePreamp to out
    }

    /**
     * Evaluates an AutoEQ profile (plus `autoEqBass` 105 Hz shelf & `autoEqTilt` 1000 Hz tilt)
     * across the 18 Looper EQ bands. Returns `(0.0, 18 zeros)` automatically on phone speaker.
     */
    fun evaluateAt18Bands(
        profile: AutoEqProfile,
        bassDb: Double = 0.0,
        tiltDbPerOct: Double = 0.0,
        isSpeaker: Boolean = false,
    ): Pair<Double, List<Double>> {
        if (isSpeaker) return 0.0 to List(18) { 0.0 }
        val sampleRate = 48_000.0
        val clampedBass = bassDb.coerceIn(-12.0, 12.0)
        val clampedTilt = tiltDbPerOct.coerceIn(-1.5, 1.5)

        val bands = EqBandSpec.frequenciesHz.map { fHz ->
            var sumDb = 0.0
            for (flt in profile.filters) {
                if (!flt.enabled || flt.gainDb == 0.0) continue
                sumDb += biquadMagnitudeDb(flt, fHz.toDouble(), sampleRate)
            }
            if (clampedBass != 0.0) {
                sumDb += biquadMagnitudeDb(
                    ParametricFilter(true, "LSC", 105.0, clampedBass, 0.70),
                    fHz.toDouble(),
                    sampleRate,
                )
            }
            if (clampedTilt != 0.0) {
                val octaves = ln(fHz / 1000.0) / ln(2.0)
                sumDb += (octaves * clampedTilt).coerceIn(-8.0, 8.0)
            }
            sumDb.coerceIn(-20.0, 20.0)
        }
        val effectivePreamp = profile.preampDb - max(0.0, clampedBass) - max(0.0, clampedTilt * 2.5)
        return effectivePreamp to bands
    }

    suspend fun getSavedDevices(): Map<String, String> =
        jsonStore.getJson<Map<String, String>>(DEVICES_CACHE_KEY) ?: emptyMap()

    suspend fun saveDeviceProfile(deviceKey: String, profileName: String) {
        val updated = getSavedDevices().toMutableMap()
        updated[deviceKey] = profileName
        jsonStore.putJson(DEVICES_CACHE_KEY, updated)
    }

    suspend fun forgetDeviceProfile(deviceKey: String) {
        val updated = getSavedDevices().toMutableMap()
        if (updated.remove(deviceKey) != null) {
            jsonStore.putJson(DEVICES_CACHE_KEY, updated)
        }
    }

    suspend fun resolveSavedProfileForDevice(deviceKey: String): AutoEqProfile? {
        val savedName = getSavedDevices()[deviceKey] ?: return null
        val loadedIndex = loadIndex()
        val entry = loadedIndex.firstOrNull {
            it.name.equals(savedName, ignoreCase = true) ||
                it.path.equals(savedName, ignoreCase = true) ||
                fold(it.name) == fold(savedName)
        } ?: return null
        return fetchProfile(entry)
    }

    private fun biquadMagnitudeDb(f: ParametricFilter, evalHz: Double, fs: Double): Double {
        val w0 = 2.0 * PI * f.freqHz / fs
        val alpha = sin(w0) / (2.0 * f.q)
        val a = 10.0.pow(f.gainDb / 40.0)
        val cosW0 = cos(w0)

        val b0: Double
        val b1: Double
        val b2: Double
        val a0: Double
        val a1: Double
        val a2: Double

        when (f.type) {
            "LSC" -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1) - (a - 1) * cosW0 + twoSqrtAAlpha)
                b1 = 2.0 * a * ((a - 1) - (a + 1) * cosW0)
                b2 = a * ((a + 1) - (a - 1) * cosW0 - twoSqrtAAlpha)
                a0 = (a + 1) + (a - 1) * cosW0 + twoSqrtAAlpha
                a1 = -2.0 * ((a - 1) + (a + 1) * cosW0)
                a2 = (a + 1) + (a - 1) * cosW0 - twoSqrtAAlpha
            }
            "HSC" -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1) + (a - 1) * cosW0 + twoSqrtAAlpha)
                b1 = -2.0 * a * ((a - 1) + (a + 1) * cosW0)
                b2 = a * ((a + 1) + (a - 1) * cosW0 - twoSqrtAAlpha)
                a0 = (a + 1) - (a - 1) * cosW0 + twoSqrtAAlpha
                a1 = 2.0 * ((a - 1) - (a + 1) * cosW0)
                a2 = (a + 1) - (a - 1) * cosW0 - twoSqrtAAlpha
            }
            else -> {
                b0 = 1.0 + alpha * a
                b1 = -2.0 * cosW0
                b2 = 1.0 - alpha * a
                a0 = 1.0 + alpha / a
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha / a
            }
        }

        val w = 2.0 * PI * evalHz / fs
        val cw1 = cos(w)
        val sw1 = sin(w)
        val cw2 = cos(2.0 * w)
        val sw2 = sin(2.0 * w)

        val numRe = b0 + b1 * cw1 + b2 * cw2
        val numIm = -(b1 * sw1 + b2 * sw2)
        val denRe = a0 + a1 * cw1 + a2 * cw2
        val denIm = -(a1 * sw1 + a2 * sw2)
        val mag2 = (numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm).coerceAtLeast(1e-18)
        return 10.0 * log10(mag2.coerceAtLeast(1e-18))
    }

    private fun parseIndexMd(md: String): List<AutoEqIndexEntry> {
        val regex = Regex("""^-\s+\[(.*?)]\(\./(.*?)\)(?:\s+by\s+(.*?))?$""")
        return md.lineSequence().mapNotNull { line ->
            val m = regex.find(line.trim()) ?: return@mapNotNull null
            val name = m.groupValues[1].trim()
            val path = m.groupValues[2].trim().trimEnd('/')
            val src = m.groupValues[3].trim().ifEmpty { "AutoEQ" }
            AutoEqIndexEntry(name = name, path = path, source = src, foldedName = fold(name))
        }.toList()
    }

    private fun fetchText(url: String): String? = runCatching {
        http.newCall(Request.Builder().url(url).build()).execute().use {
            if (it.isSuccessful) it.body?.string() else null
        }
    }.getOrNull()
}
