package com.looper.music.playback.lyrics

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class LyricsCache @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val cacheRoot: File by lazy {
        File(context.filesDir, "lyrics_cache").apply { mkdirs() }
    }
    private val byProviderRoot: File by lazy {
        File(cacheRoot, "by_provider").apply { mkdirs() }
    }

    fun keyFor(artist: String?, title: String): String {
        val cleanA = LyricsQuery.artistVariants(artist).firstOrNull().orEmpty()
        val cleanT = LyricsQuery.cleanTitle(title)
        val combined = "${cleanA}_$cleanT".lowercase()
        val sanitized = combined.replace(Regex("[^a-z0-9]+"), "_").trim('_').take(48)
        val hash = abs(combined.hashCode())
        return "${sanitized}_$hash"
    }

    fun isProtected(lrc: String?): Boolean {
        if (lrc.isNullOrBlank()) return false
        if (lrc.contains(PICKED_TAG)) return true
        return lrc.trimStart().startsWith(CUSTOM_FILE_TAG, ignoreCase = true)
    }

    fun getActive(artist: String?, title: String): String? =
        getActiveByKey(keyFor(artist, title))

    fun getActiveByKey(songKey: String): String? {
        val f = File(cacheRoot, "$songKey.lrc")
        return if (f.exists()) runCatching { f.readText() }.getOrNull() else null
    }

    fun putActive(artist: String?, title: String, lrc: String) {
        putActive(artist, title, lrc, force = false)
    }

    fun putActive(artist: String?, title: String, lrc: String, force: Boolean) {
        putActiveByKey(keyFor(artist, title), lrc, force = force)
    }

    fun putActiveByKey(songKey: String, lrc: String, force: Boolean = false) {
        runCatching {
            val target = File(cacheRoot, "$songKey.lrc")
            if (!force && target.exists() && !isProtected(lrc)) {
                val existing = runCatching { target.readText() }.getOrNull()
                if (isProtected(existing)) return
            }
            target.writeText(lrc)
        }
    }

    fun forgetActive(artist: String?, title: String) {
        forgetActiveByKey(keyFor(artist, title))
    }

    fun forgetActiveByKey(songKey: String) {
        runCatching {
            File(cacheRoot, "$songKey.lrc").delete()
        }
    }

    private fun normalizeProvider(providerId: String): String =
        providerId.lowercase().replace(Regex("[^a-z0-9]"), "_")

    private fun providerHitFile(songKey: String, providerId: String): File {
        val norm = normalizeProvider(providerId)
        val normalizedFile = File(byProviderRoot, "$songKey.$norm.lrc")
        if (normalizedFile.exists()) return normalizedFile
        val rawFile = File(byProviderRoot, "$songKey.$providerId.lrc")
        return if (rawFile.exists()) rawFile else normalizedFile
    }

    private fun providerMissFile(songKey: String, providerId: String): File {
        val norm = normalizeProvider(providerId)
        val normalizedFile = File(byProviderRoot, "$songKey.$norm.none")
        if (normalizedFile.exists()) return normalizedFile
        val rawFile = File(byProviderRoot, "$songKey.$providerId.none")
        return if (rawFile.exists()) rawFile else normalizedFile
    }

    fun getProviderHit(artist: String?, title: String, providerId: String): String? =
        getProviderHitByKey(keyFor(artist, title), providerId)

    fun getProviderHitByKey(songKey: String, providerId: String): String? {
        val f = providerHitFile(songKey, providerId)
        return if (f.exists()) runCatching { f.readText() }.getOrNull() else null
    }

    fun isProviderMiss(artist: String?, title: String, providerId: String): Boolean =
        isProviderMissByKey(keyFor(artist, title), providerId)

    fun isProviderMissByKey(songKey: String, providerId: String): Boolean =
        providerMissFile(songKey, providerId).exists()

    fun putProviderHit(artist: String?, title: String, providerId: String, lrc: String) {
        putProviderHitByKey(keyFor(artist, title), providerId, lrc)
    }

    fun putProviderHitByKey(songKey: String, providerId: String, lrc: String) {
        runCatching {
            val norm = normalizeProvider(providerId)
            File(byProviderRoot, "$songKey.$norm.none").delete()
            File(byProviderRoot, "$songKey.$providerId.none").delete()
            File(byProviderRoot, "$songKey.$norm.lrc").writeText(lrc)
            // Keep canonical provider-named file under by_provider/<provider>.lrc as well
            // for direct per-provider inspection when keyed under songKey directory.
            val songDir = File(byProviderRoot, songKey)
            if (songDir.exists() || songDir.mkdirs()) {
                File(songDir, "$norm.lrc").writeText(lrc)
                File(songDir, "$norm.none").delete()
            }
        }
    }

    fun putProviderMiss(artist: String?, title: String, providerId: String) {
        putProviderMissByKey(keyFor(artist, title), providerId)
    }

    fun putProviderMissByKey(songKey: String, providerId: String) {
        runCatching {
            val norm = normalizeProvider(providerId)
            File(byProviderRoot, "$songKey.$norm.none").writeText("")
            val songDir = File(byProviderRoot, songKey)
            if (songDir.exists() || songDir.mkdirs()) {
                File(songDir, "$norm.none").writeText("")
            }
        }
    }

    fun forgetProvider(artist: String?, title: String, providerId: String) {
        forgetProviderByKey(keyFor(artist, title), providerId)
    }

    fun forgetProviderByKey(songKey: String, providerId: String) {
        runCatching {
            val norm = normalizeProvider(providerId)
            File(byProviderRoot, "$songKey.$norm.lrc").delete()
            File(byProviderRoot, "$songKey.$providerId.lrc").delete()
            File(byProviderRoot, "$songKey/$norm.lrc").delete()
        }
    }

    fun clearProviderMissesFor(artist: String?, title: String) {
        clearProviderMissesByKey(keyFor(artist, title))
    }

    fun clearProviderMissesByKey(songKey: String) {
        runCatching {
            val prefix = "$songKey."
            byProviderRoot.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(prefix) && file.name.endsWith(".none")) {
                    file.delete()
                }
            }
            val songDir = File(byProviderRoot, songKey)
            if (songDir.isDirectory) {
                songDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.endsWith(".none")) file.delete()
                }
            }
        }
    }

    fun listCachedProviders(artist: String?, title: String): Map<String, String> =
        listCachedProvidersByKey(keyFor(artist, title))

    fun listCachedProvidersByKey(songKey: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val prefix = "$songKey."
        byProviderRoot.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith(prefix) && file.name.endsWith(".lrc")) {
                val rawProv = file.name.removePrefix(prefix).removeSuffix(".lrc")
                val content = runCatching { file.readText() }.getOrNull()
                if (!content.isNullOrBlank()) {
                    val canonicalId = resolveProviderId(rawProv)
                    result.putIfAbsent(canonicalId, content)
                }
            }
        }
        val songDir = File(byProviderRoot, songKey)
        if (songDir.isDirectory) {
            songDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith(".lrc")) {
                    val rawProv = file.name.removeSuffix(".lrc")
                    val content = runCatching { file.readText() }.getOrNull()
                    if (!content.isNullOrBlank()) {
                        val canonicalId = resolveProviderId(rawProv)
                        result.putIfAbsent(canonicalId, content)
                    }
                }
            }
        }
        return result
    }

    fun clearWrong(songKey: String) {
        clearWrong(songKey, providerId = null)
    }

    fun clearWrong(songKey: String, providerId: String?) {
        val activeFile = File(cacheRoot, "$songKey.lrc")
        val existing = if (activeFile.exists()) runCatching { activeFile.readText() }.getOrNull() else null
        val inferredProvider = providerId ?: extractReportableProvider(existing)
        runCatching { activeFile.delete() }
        if (inferredProvider != null) {
            forgetProviderByKey(songKey, inferredProvider)
            putProviderMissByKey(songKey, inferredProvider)
        }
    }

    fun clearWrong(artist: String?, title: String, providerId: String?) {
        clearWrong(keyFor(artist, title), providerId)
    }

    fun rename(oldArtist: String?, oldTitle: String, newArtist: String?, newTitle: String) {
        val from = keyFor(oldArtist, oldTitle)
        val to = keyFor(newArtist, newTitle)
        if (from == to) return
        runCatching {
            val oldActive = File(cacheRoot, "$from.lrc")
            val newActive = File(cacheRoot, "$to.lrc")
            if (oldActive.exists() && !newActive.exists()) {
                oldActive.renameTo(newActive)
            }
            byProviderRoot.listFiles()?.forEach { entry ->
                if (entry.isFile && entry.name.startsWith("$from.")) {
                    val target = File(byProviderRoot, "$to${entry.name.removePrefix(from)}")
                    if (!target.exists()) entry.renameTo(target)
                }
            }
            val oldDir = File(byProviderRoot, from)
            val newDir = File(byProviderRoot, to)
            if (oldDir.isDirectory && !newDir.exists()) {
                oldDir.renameTo(newDir)
            }
        }
    }

    fun clearAll() {
        clearAll(preserveProtected = true)
    }

    fun clearAll(preserveProtected: Boolean) {
        runCatching {
            cacheRoot.listFiles()?.forEach { entry ->
                if (entry.isFile && entry.name.endsWith(".lrc")) {
                    if (preserveProtected) {
                        val content = runCatching { entry.readText() }.getOrNull()
                        if (isProtected(content)) return@forEach
                    }
                    entry.delete()
                }
            }
            byProviderRoot.deleteRecursively()
            byProviderRoot.mkdirs()
        }
    }

    private fun extractReportableProvider(lrc: String?): String? {
        if (lrc.isNullOrBlank()) return null
        val m = Regex("""^\[source:([^\]]+)]""", RegexOption.IGNORE_CASE).find(lrc.trimStart()) ?: return null
        val src = m.groupValues[1].trim()
        if (src.lowercase() in NON_REPORTABLE_SOURCES) return null
        return resolveProviderId(src)
    }

    private fun resolveProviderId(raw: String): String {
        val norm = normalizeProvider(raw)
        return LyricsProviderRegistry.all.firstOrNull {
            normalizeProvider(it.id) == norm || it.id.equals(raw, ignoreCase = true)
        }?.id ?: raw.uppercase()
    }

    companion object {
        const val PICKED_TAG = "[picked:user]"
        const val CUSTOM_FILE_TAG = "[source:custom_file]"
        private val NON_REPORTABLE_SOURCES = setOf(
            "embedded",
            "local",
            "custom_file",
            "not_found",
            "user",
        )
    }
}
