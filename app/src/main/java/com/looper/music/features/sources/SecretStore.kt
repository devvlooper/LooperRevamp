package com.looper.music.features.sources

import android.content.Context
import com.looper.music.platform.SecretBox
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sealed secret storage for source credentials (addon token URLs, Subsonic passwords/API keys,
 * Jellyfin tokens) outside `AppJsonStore` so secrets never land in backups.
 */
@Singleton
class SecretStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dir: File by lazy {
        File(context.filesDir, "source_secrets").apply { mkdirs() }
    }

    private fun fileFor(ref: String): File {
        val safe = ref.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(dir, safe)
    }

    suspend fun save(ref: String, secret: String) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        fileFor(ref).writeText(SecretBox.seal(secret))
    }

    suspend fun load(ref: String): String? = withContext(Dispatchers.IO) {
        val file = fileFor(ref)
        if (!file.exists()) return@withContext null
        val text = runCatching { file.readText() }.getOrNull() ?: return@withContext null
        SecretBox.open(text)
    }

    suspend fun delete(ref: String) = withContext(Dispatchers.IO) {
        runCatching {
            val file = fileFor(ref)
            if (file.exists()) file.delete()
        }
    }
}
