package com.looper.music.playback

import android.media.MediaMetadataRetriever
import com.looper.music.playback.lyrics.Id3SyltReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Extracts embedded lyrics from local audio files (ID3 SYLT first for MP3,
 * then platform metadata extraction with a 6s timeout).
 * Mirrors `MetadataService` from `metadata_service.dart`.
 */
object MetadataService {
    const val EMBEDDED_LYRICS_TIMEOUT_MS = 6_000L

    suspend fun getEmbeddedLyrics(path: String): String? = withContext(Dispatchers.IO) {
        if (path.endsWith(".mp3", ignoreCase = true)) {
            val synced = runCatching { Id3SyltReader.readFileAsLrc(File(path)) }.getOrNull()
            if (!synced.isNullOrEmpty()) return@withContext synced
        }
        getLyricsAndroid(path)
    }

    private suspend fun getLyricsAndroid(path: String): String? =
        withTimeoutOrNull(EMBEDDED_LYRICS_TIMEOUT_MS) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(path)
                    // Metadata key 1000+ is not standardized across OEMs, so check common keys
                    val raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_WRITER)
                    raw?.takeIf { it.isNotBlank() && it.contains("[") }
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull()
        }
}
