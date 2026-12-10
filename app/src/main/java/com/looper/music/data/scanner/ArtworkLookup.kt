package com.looper.music.data.scanner

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Folder-based artwork lookup (`cover/folder/front/album/art.{jpg,png,jpeg,webp}`)
 * in the track's directory or parent disc directory (for multi-disc albums like `CD 1`, `Disc 2`).
 */
object ArtworkLookup {
    private val CANDIDATE_BASES = listOf("cover", "folder", "front", "album", "art")
    private val IMAGE_EXTENSIONS = listOf("jpg", "png", "jpeg", "webp")
    private val CANDIDATE_FILENAMES: List<String> = CANDIDATE_BASES.flatMap { base ->
        IMAGE_EXTENSIONS.map { ext -> "$base.$ext" }
    }
    private val DISC_DIR_PATTERN = Regex("""^(?:disc|disk|cd)\s*\d+$""", RegexOption.IGNORE_CASE)

    fun findFolderArtwork(
        songFilePath: String,
        cache: MutableMap<String, String?> = ConcurrentHashMap(),
    ): String? {
        val songFile = File(songFilePath)
        val trackDir = songFile.parentFile ?: return null

        findInDirectory(trackDir, cache)?.let { return it }

        // Multi-disc layout: /Album/Disc 1/01.flac -> check /Album/cover.jpg
        if (DISC_DIR_PATTERN.matches(trackDir.name.trim())) {
            val parentDir = trackDir.parentFile
            if (parentDir != null) {
                return findInDirectory(parentDir, cache)
            }
        }
        return null
    }

    private fun findInDirectory(
        dir: File,
        cache: MutableMap<String, String?>,
    ): String? {
        val dirPath = dir.absolutePath
        val cached = cache[dirPath]
        if (cached != null) {
            return cached.ifEmpty { null }
        }

        val found = runCatching {
            if (!dir.exists() || !dir.isDirectory) return@runCatching null

            for (candidate in CANDIDATE_FILENAMES) {
                val file = File(dir, candidate)
                if (file.exists() && file.isFile) {
                    return@runCatching file.absolutePath
                }
            }

            val children = dir.listFiles() ?: return@runCatching null
            for (child in children) {
                if (!child.isFile) continue
                val lowerName = child.name.lowercase()
                val ext = child.extension.lowercase()
                if (ext in IMAGE_EXTENSIONS &&
                    (lowerName.contains("cover") ||
                        lowerName.contains("folder") ||
                        lowerName.contains("front") ||
                        lowerName.contains("album"))
                ) {
                    return@runCatching child.absolutePath
                }
            }
            null
        }.getOrNull()

        cache[dirPath] = found ?: ""
        return found
    }
}
