package com.looper.music.data.backup

import com.looper.music.data.db.PlaylistDao
import com.looper.music.data.db.PlaylistEntity
import com.looper.music.data.db.SongDao
import com.looper.music.data.db.SongEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One track entry parsed from a playlist file, with optional `#EXTINF` / tag
 * metadata used for fallback matching when the exact path moved.
 */
data class M3uEntry(
    val path: String,
    val title: String? = null,
    val artist: String? = null,
)

/**
 * Reads `.m3u` / `.m3u8` playlists, plain or extended (`#EXTM3U`).
 */
object M3uParser {
    private val lineSplitRegex = Regex("""\r\n|\r|\n""")
    private val schemeRegex = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]+)://""")
    private val drivePrefixRegex = Regex("""^/[a-zA-Z]:/""")

    /**
     * Parses local-file entries in playlist order. Comments and network streams
     * (`http://`, `https://`, etc.) are skipped.
     */
    fun parse(content: String): List<M3uEntry> {
        val entries = mutableListOf<M3uEntry>()
        var title: String? = null
        var artist: String? = null

        for (rawLine in content.split(lineSplitRegex)) {
            val line = rawLine.replaceFirst("\uFEFF", "").trim()
            if (line.isEmpty()) continue

            if (line.startsWith('#')) {
                if (line.uppercase().startsWith("#EXTINF:")) {
                    val comma = line.indexOf(',')
                    val info = if (comma == -1) "" else line.substring(comma + 1).trim()
                    val dash = info.indexOf(" - ")
                    if (dash == -1) {
                        title = info.takeIf { it.isNotEmpty() }
                        artist = null
                    } else {
                        artist = info.substring(0, dash).trim().takeIf { it.isNotEmpty() }
                        title = info.substring(dash + 3).trim().takeIf { it.isNotEmpty() }
                    }
                }
                continue
            }

            val local = localPath(line)
            if (local != null) {
                entries += M3uEntry(path = local, title = title, artist = artist)
            }
            title = null
            artist = null
        }
        return entries
    }

    /**
     * Converts [line] to a forward-slash local path, or returns `null` if it
     * is an `http://` / `https://` / non-`file://` stream URL.
     */
    fun localPath(line: String): String? {
        var path = line.trim()
        if (path.isEmpty()) return null
        val schemeMatch = schemeRegex.find(path)
        if (schemeMatch != null) {
            val scheme = schemeMatch.groupValues[1].lowercase()
            if (scheme != "file") return null
            path = path.substring(schemeMatch.range.last + 1)
            if (path.startsWith("localhost/", ignoreCase = true)) {
                path = path.substring("localhost".length)
            }
            if (drivePrefixRegex.containsMatchIn(path)) {
                path = path.substring(1)
            }
            path = runCatching {
                java.net.URLDecoder.decode(path.replace("+", "%2B"), Charsets.UTF_8.name())
            }.getOrDefault(path)
        }
        path = path.replace('\\', '/')
        return path.takeIf { it.isNotEmpty() }
    }
}

/**
 * Parsers for all 11 supported playlist formats:
 * `m3u`, `m3u8`, `pls`, `xspf`, `wpl`, `zpl`, `smil`, `smi`, `mpcpl`, `aimppl`, `aimppl4`.
 */
object PlaylistFormats {
    val extensions: Set<String> = setOf(
        "m3u",
        "m3u8",
        "pls",
        "xspf",
        "wpl",
        "zpl",
        "smil",
        "smi",
        "mpcpl",
        "aimppl",
        "aimppl4",
    )

    private val lineSplitRegex = Regex("""\r\n|\r|\n""")
    private val plsRegex = Regex("""^(file|title)(\d+)\s*=\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val mpcplRegex = Regex("""^(\d+),filename,(.*)$""", RegexOption.IGNORE_CASE)

    private fun extensionOf(fileName: String): String =
        fileName.substringAfterLast('.', "").lowercase()

    fun isSupported(fileName: String): Boolean =
        extensionOf(fileName) in extensions

    /**
     * Decodes UTF-16 (LE/BE with BOM, as written by AIMP), UTF-8 (with or
     * without BOM), or Latin-1 (ISO-8859-1) fallback for legacy files.
     */
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val le = b0 == 0xFF && b1 == 0xFE
            val be = b0 == 0xFE && b1 == 0xFF
            if (le || be) {
                val evenLen = (bytes.size - 2) and 1.inv()
                val charset = if (le) Charsets.UTF_16LE else Charsets.UTF_16BE
                return String(bytes, 2, evenLen, charset)
            }
        }
        if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }

        return runCatching {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        }.getOrElse {
            String(bytes, Charsets.ISO_8859_1)
        }
    }

    fun parse(fileName: String, bytes: ByteArray): List<M3uEntry> =
        parse(fileName, decode(bytes))

    fun parse(fileName: String, content: String): List<M3uEntry> = when (extensionOf(fileName)) {
        "pls" -> parsePls(content)
        "xspf" -> parseXspf(content)
        "wpl", "zpl", "smil", "smi" -> parseSmil(content)
        "mpcpl" -> parseMpcpl(content)
        "aimppl", "aimppl4" -> parseAimp(content)
        else -> M3uParser.parse(content)
    }

    private fun entry(location: String?, title: String? = null, artist: String? = null): M3uEntry? {
        val raw = location?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val path = M3uParser.localPath(raw) ?: return null
        return M3uEntry(path = path, title = title?.takeIf { it.isNotBlank() }, artist = artist?.takeIf { it.isNotBlank() })
    }

    private fun lines(content: String): Sequence<String> =
        content.splitToSequence(lineSplitRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /** `File1=...`, `Title1=...`, sorted by numeric index. */
    private fun parsePls(content: String): List<M3uEntry> {
        val files = linkedMapOf<Int, String>()
        val titles = linkedMapOf<Int, String>()
        for (line in lines(content)) {
            val m = plsRegex.matchEntire(line) ?: continue
            val kind = m.groupValues[1].lowercase()
            val num = m.groupValues[2].toIntOrNull() ?: continue
            val value = m.groupValues[3]
            if (kind == "file") files[num] = value else titles[num] = value
        }
        return files.keys.sorted().mapNotNull { n ->
            entry(files[n], title = titles[n])
        }
    }

    /** `<track><location/><title/><creator/></track>`. */
    private fun parseXspf(content: String): List<M3uEntry> = runCatching {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser().apply { setInput(StringReader(content)) }

        val out = mutableListOf<M3uEntry>()
        var inTrack = false
        var currentTag: String? = null
        var location: String? = null
        var title: String? = null
        var creator: String? = null
        val textBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val local = parser.name?.substringAfter(':')?.lowercase()
                    if (local == "track") {
                        inTrack = true
                        location = null
                        title = null
                        creator = null
                    } else if (inTrack && local in setOf("location", "title", "creator")) {
                        currentTag = local
                        textBuf.clear()
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inTrack && currentTag != null) {
                        textBuf.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    val local = parser.name?.substringAfter(':')?.lowercase()
                    if (inTrack && local == currentTag) {
                        val value = textBuf.toString().trim()
                        when (currentTag) {
                            "location" -> location = value
                            "title" -> title = value
                            "creator" -> creator = value
                        }
                        currentTag = null
                        textBuf.clear()
                    } else if (local == "track" && inTrack) {
                        entry(location, title = title, artist = creator)?.let { out += it }
                        inTrack = false
                        currentTag = null
                    }
                }
            }
            event = parser.next()
        }
        out
    }.getOrDefault(emptyList())

    /** WPL, ZPL, SMIL, SMI: `<media src="..."/>`, `<audio src="..."/>`, `<ref src="..."/>`. */
    private fun parseSmil(content: String): List<M3uEntry> = runCatching {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser().apply { setInput(StringReader(content)) }

        val out = mutableListOf<M3uEntry>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                val local = parser.name?.substringAfter(':')?.lowercase()
                if (local == "media" || local == "audio" || local == "ref") {
                    val src = parser.getAttributeValue(null, "src")
                        ?: attrIgnoreCase(parser, "src")
                    val title = parser.getAttributeValue(null, "title")
                        ?: attrIgnoreCase(parser, "title")
                    entry(src, title = title)?.let { out += it }
                }
            }
            event = parser.next()
        }
        out
    }.getOrDefault(emptyList())

    private fun attrIgnoreCase(parser: XmlPullParser, name: String): String? {
        for (i in 0 until parser.attributeCount) {
            if (parser.getAttributeName(i).equals(name, ignoreCase = true)) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }

    /** MPC-HC: `1,filename,C:\a.mp3`, ordered by numeric index. */
    private fun parseMpcpl(content: String): List<M3uEntry> {
        val files = linkedMapOf<Int, String>()
        for (line in lines(content)) {
            val m = mpcplRegex.matchEntire(line) ?: continue
            val num = m.groupValues[1].toIntOrNull() ?: continue
            files[num] = m.groupValues[2]
        }
        return files.keys.sorted().mapNotNull { n -> entry(files[n]) }
    }

    /** AIMP (`aimppl` / `aimppl4`): after `#-----CONTENT-----#`, `path|title|artist|...`. */
    private fun parseAimp(content: String): List<M3uEntry> {
        val out = mutableListOf<M3uEntry>()
        var inContent = false
        for (line in lines(content)) {
            if (line.startsWith("#-----")) {
                inContent = line.uppercase().contains("CONTENT")
                continue
            }
            if (!inContent || line.startsWith('-')) continue
            val fields = line.split('|')
            val parsed = entry(
                location = fields.getOrNull(0),
                title = fields.getOrNull(1)?.takeIf { it.isNotEmpty() },
                artist = fields.getOrNull(2)?.takeIf { it.isNotEmpty() },
            )
            if (parsed != null) out += parsed
        }
        return out
    }
}

/**
 * Matches parsed playlist [M3uEntry] items against local [SongEntity] rows:
 * exact normalized path -> relative path against [playlistDir] -> filename
 * (with trailing-segment tie-breaking) -> `title` + `artist` fallback.
 */
class M3uSongMatcher(songs: Iterable<SongEntity>) {
    private val byPath = HashMap<String, SongEntity>()
    private val byFileName = HashMap<String, MutableList<SongEntity>>()
    private val byTitleArtist = HashMap<String, SongEntity>()

    init {
        for (song in songs) {
            if (!song.isLocal) continue
            val norm = normalize(song.path)
            byPath[norm] = song
            byFileName.getOrPut(fileName(norm)) { mutableListOf() }.add(song)
            byTitleArtist.putIfAbsent(titleArtistKey(song.title, song.artist), song)
        }
    }

    fun match(entry: M3uEntry, playlistDir: String? = null): SongEntity? {
        val path = normalize(entry.path)

        byPath[path]?.let { return it }

        if (!playlistDir.isNullOrBlank() && !isAbsolute(path)) {
            val joined = joinPaths(normalize(playlistDir), path)
            byPath[joined]?.let { return it }
        }

        val sameName = byFileName[fileName(path)]
        if (!sameName.isNullOrEmpty()) {
            if (sameName.size == 1) return sameName.first()
            var best = sameName.first()
            var bestShared = -1
            for (candidate in sameName) {
                val shared = sharedTrailingSegments(path, normalize(candidate.path))
                if (shared > bestShared) {
                    best = candidate
                    bestShared = shared
                }
            }
            return best
        }

        val title = entry.title
        if (!title.isNullOrBlank()) {
            return byTitleArtist[titleArtistKey(title, entry.artist)]
        }
        return null
    }

    companion object {
        private val driveAbsRegex = Regex("""^[a-z]:/""")

        private fun normalize(path: String): String =
            path.replace('\\', '/').lowercase()

        private fun fileName(path: String): String =
            path.substringAfterLast('/')

        private fun isAbsolute(path: String): Boolean =
            path.startsWith('/') || driveAbsRegex.containsMatchIn(path)

        private fun joinPaths(dir: String, relative: String): String {
            val segments = dir.split('/').toMutableList()
            if (segments.isNotEmpty() && segments.last().isEmpty()) {
                segments.removeAt(segments.lastIndex)
            }
            for (seg in relative.split('/')) {
                when (seg) {
                    ".", "" -> Unit
                    ".." -> if (segments.size > 1) segments.removeAt(segments.lastIndex)
                    else -> segments.add(seg)
                }
            }
            return segments.joinToString("/")
        }

        private fun sharedTrailingSegments(a: String, b: String): Int {
            val asList = a.split('/')
            val bsList = b.split('/')
            var shared = 0
            while (shared < asList.size &&
                shared < bsList.size &&
                asList[asList.size - 1 - shared] == bsList[bsList.size - 1 - shared]
            ) {
                shared++
            }
            return shared
        }

        private fun titleArtistKey(title: String, artist: String?): String =
            "${title.trim().lowercase()}\n${artist.orEmpty().trim().lowercase()}"
    }
}

fun uniquePlaylistName(name: String, taken: Set<String>): String {
    if (name !in taken) return name
    var n = 2
    while ("$name ($n)" in taken) {
        n++
    }
    return "$name ($n)"
}

data class PlaylistFileInput(
    val fileName: String,
    val bytes: ByteArray,
    val playlistDir: String? = null,
)

data class PlaylistImportResult(
    val playlist: PlaylistEntity,
    val matchedCount: Int,
    val totalEntries: Int,
)

data class BatchPlaylistImportResult(
    val createdPlaylists: List<PlaylistEntity>,
    val totalMatched: Int,
    val totalEntries: Int,
)

/**
 * Imports one or more playlist files (any of the 11 [PlaylistFormats]) into
 * Room `playlists` by matching entries against local [SongEntity] rows.
 */
@Singleton
class PlaylistImporter @Inject constructor(
    private val songDao: SongDao,
    private val playlistDao: PlaylistDao,
) {
    suspend fun importPlaylistFile(
        fileName: String,
        bytes: ByteArray,
        playlistDir: String? = null,
    ): PlaylistImportResult? {
        val batch = importPlaylistFiles(
            listOf(PlaylistFileInput(fileName = fileName, bytes = bytes, playlistDir = playlistDir))
        )
        val created = batch.createdPlaylists.firstOrNull() ?: return null
        return PlaylistImportResult(
            playlist = created,
            matchedCount = batch.totalMatched,
            totalEntries = batch.totalEntries,
        )
    }

    suspend fun importPlaylistFiles(files: List<PlaylistFileInput>): BatchPlaylistImportResult =
        withContext(Dispatchers.IO) {
            val supported = files.filter { PlaylistFormats.isSupported(it.fileName) }
            if (supported.isEmpty()) {
                return@withContext BatchPlaylistImportResult(emptyList(), 0, 0)
            }

            val localSongs = songDao.getLocalSongs()
            val matcher = M3uSongMatcher(localSongs)
            val takenNames = playlistDao.getAll().map { it.name }.toMutableSet()

            val created = mutableListOf<PlaylistEntity>()
            var totalMatched = 0
            var totalEntries = 0

            for (input in supported) {
                val entries = PlaylistFormats.parse(input.fileName, input.bytes)
                val matchedPaths = LinkedHashSet<String>()
                for (entry in entries) {
                    val song = matcher.match(entry, playlistDir = input.playlistDir)
                    if (song != null) {
                        matchedPaths.add(song.path)
                    }
                }
                totalEntries += entries.size
                totalMatched += matchedPaths.size
                if (matchedPaths.isEmpty()) continue

                val baseName = input.fileName.substringBeforeLast('.').trim()
                    .ifEmpty { input.fileName }
                val finalName = uniquePlaylistName(baseName, takenNames)
                takenNames += finalName

                val now = System.currentTimeMillis()
                val entity = PlaylistEntity(
                    name = finalName,
                    songPaths = matchedPaths.toList(),
                    dateCreated = now,
                    dateModified = now,
                )
                val insertedId = playlistDao.upsert(entity)
                created += entity.copy(id = insertedId)
            }

            BatchPlaylistImportResult(
                createdPlaylists = created,
                totalMatched = totalMatched,
                totalEntries = totalEntries,
            )
        }
}
