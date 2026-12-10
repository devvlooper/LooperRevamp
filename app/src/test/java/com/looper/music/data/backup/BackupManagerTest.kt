package com.looper.music.data.backup

import com.looper.music.data.db.SongEntity
import com.looper.music.data.db.isRemotePath
import com.looper.music.features.online.AuthSession
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun roundTripEncryptedBackupV3WithPassword() {
        val payload = LooperBackupPayload(
            version = 3,
            favorites = listOf(
                BackupFavorite(
                    path = "/storage/emulated/0/Music/track1.flac",
                    title = "Track One",
                    artist = "Artist A",
                    album = "Album X",
                ),
                BackupFavorite(
                    path = "yt:dQw4w9WgXcQ",
                    title = "Online Track",
                    artist = "Artist B",
                ),
            ),
            playlists = listOf(
                BackupPlaylist(
                    name = "Road Trip",
                    songPaths = listOf(
                        "/storage/emulated/0/Music/track1.flac",
                        "yt:dQw4w9WgXcQ",
                        "src:jellyfin1:item42",
                    ),
                    dateCreated = 1_700_000_000_000L,
                    dateModified = 1_700_000_100_000L,
                    lastPlayed = 1_700_000_200_000L,
                    coverPath = "/data/user/0/com.looper.music/files/covers/road.jpg",
                ),
            ),
            playStats = listOf(
                BackupPlayStat(
                    path = "/storage/emulated/0/Music/track1.flac",
                    title = "Track One",
                    artist = "Artist A",
                    album = "Album X",
                    playCount = 12,
                    totalListenedMs = 2_450_000L,
                    lastPlayed = 1_700_000_300_000L,
                    isFavorite = true,
                    lyricsOffsetMs = -250,
                ),
            ),
            customEqPresets = JsonArray(
                listOf(
                    buildJsonObject {
                        put("name", "Late Night")
                        put("preampDb", -1.5)
                    }
                )
            ),
            excludedFolders = listOf("/storage/emulated/0/Notifications"),
            settings = buildJsonObject {
                put("dark_theme", true)
                put("player_style", "arc")
                put("volume", 0.85)
            },
            account = AuthSession(
                cookie = "SAPISID=abc123; SID=xyz",
                accountName = "Test Listener",
            ),
        )

        val plainJson = json.encodeToString(payload)
        assertFalse(BackupCrypto.isEncrypted(plainJson, json))

        val password = "correct-horse-battery-staple!"
        val encryptedJson = BackupCrypto.encrypt(plainJson, password, json)
        assertTrue(BackupCrypto.isEncrypted(encryptedJson, json))
        assertNotEquals(plainJson, encryptedJson)

        val envelopeObj = json.parseToJsonElement(encryptedJson).jsonObject
        assertEquals(1, envelopeObj[BackupCrypto.MARKER]?.jsonPrimitive?.intOrNull)
        assertEquals("pbkdf2-hmac-sha256", envelopeObj["kdf"]?.jsonPrimitive?.content)
        assertEquals(BackupCrypto.KDF_ITERATIONS, envelopeObj["iterations"]?.jsonPrimitive?.intOrNull)
        assertEquals("aes-256-gcm", envelopeObj["cipher"]?.jsonPrimitive?.content)

        val decryptedJson = BackupCrypto.decrypt(encryptedJson, password, json)
        val decoded = json.decodeFromString<LooperBackupPayload>(decryptedJson)
        assertEquals(payload, decoded)
    }

    @Test(expected = BackupPasswordException::class)
    fun wrongPasswordThrowsBackupPasswordException() {
        val plain = json.encodeToString(LooperBackupPayload(version = 3))
        val encrypted = BackupCrypto.encrypt(plain, "right-password", json)
        BackupCrypto.decrypt(encrypted, "wrong-password", json)
    }

    @Test(expected = BackupPasswordException::class)
    fun emptyPasswordThrowsBackupPasswordException() {
        val plain = json.encodeToString(LooperBackupPayload(version = 3))
        val encrypted = BackupCrypto.encrypt(plain, "right-password", json)
        BackupCrypto.decrypt(encrypted, "", json)
    }

    @Test(expected = BackupPasswordException::class)
    fun tamperedMacThrowsBackupPasswordException() {
        val plain = json.encodeToString(LooperBackupPayload(version = 3))
        val encrypted = BackupCrypto.encrypt(plain, "secret123", json)
        val obj = json.parseToJsonElement(encrypted).jsonObject
        val tampered = JsonObject(
            obj.toMutableMap().apply {
                val origMac = obj["mac"]!!.jsonPrimitive.content
                val flipped = (if (origMac.startsWith("A")) "B" else "A") + origMac.drop(1)
                put("mac", JsonPrimitive(flipped))
            }
        )
        BackupCrypto.decrypt(tampered, "secret123")
    }

    @Test(expected = BackupPasswordException::class)
    fun outOfRangeIterationsThrowsBackupPasswordException() {
        val plain = json.encodeToString(LooperBackupPayload(version = 3))
        val encrypted = BackupCrypto.encrypt(plain, "secret123", json)
        val obj = json.parseToJsonElement(encrypted).jsonObject
        val tampered = JsonObject(
            obj.toMutableMap().apply {
                put("iterations", JsonPrimitive(5_000_001))
            }
        )
        BackupCrypto.decrypt(tampered, "secret123")
    }

    @Test
    fun remotePathHelpersRecognizeYtAndSrc() {
        assertTrue(isRemotePath("yt:abc123"))
        assertTrue(isRemotePath("src:navidrome:42"))
        assertFalse(isRemotePath("/storage/emulated/0/Music/song.mp3"))
    }

    @Test
    fun playlistFormatsSupportsAll11ExtensionsAndParsesTextFormats() {
        assertEquals(
            setOf("m3u", "m3u8", "pls", "xspf", "wpl", "zpl", "smil", "smi", "mpcpl", "aimppl", "aimppl4"),
            PlaylistFormats.extensions,
        )
        assertTrue(PlaylistFormats.isSupported("mix.M3U8"))
        assertTrue(PlaylistFormats.isSupported("list.aimppl4"))
        assertFalse(PlaylistFormats.isSupported("notes.txt"))

        val m3u = """
            #EXTM3U
            #EXTINF:210,Artist One - First Song
            /Music/first.mp3
            #EXTINF:180,Stream
            https://example.com/live.mp3
            file:///Music/second%20track.flac
        """.trimIndent()
        val m3uEntries = PlaylistFormats.parse("mix.m3u", m3u)
        assertEquals(2, m3uEntries.size)
        assertEquals("/Music/first.mp3", m3uEntries[0].path)
        assertEquals("First Song", m3uEntries[0].title)
        assertEquals("Artist One", m3uEntries[0].artist)
        assertEquals("/Music/second track.flac", m3uEntries[1].path)

        val pls = """
            [playlist]
            File2=C:\Audio\two.ogg
            Title2=Two
            File1=/Audio/one.mp3
            Title1=One
        """.trimIndent()
        val plsEntries = PlaylistFormats.parse("fav.pls", pls)
        assertEquals(listOf("/Audio/one.mp3", "C:/Audio/two.ogg"), plsEntries.map { it.path })
        assertEquals(listOf("One", "Two"), plsEntries.map { it.title })

        val mpcpl = """
            MPCPLAYLIST
            2,type,0
            2,filename,D:\Songs\b.flac
            1,type,0
            1,filename,D:\Songs\a.flac
        """.trimIndent()
        assertEquals(
            listOf("D:/Songs/a.flac", "D:/Songs/b.flac"),
            PlaylistFormats.parse("p.mpcpl", mpcpl).map { it.path },
        )

        val aimp = """
            #-----SUMMARY-----#
            Name=Test
            #-----CONTENT-----#
            /storage/music/x.mp3|Song X|Artist X|Album|2024|180000
            http://stream.example.com/radio|Radio|
        """.trimIndent()
        val aimpEntries = PlaylistFormats.parse("p.aimppl4", aimp)
        assertEquals(1, aimpEntries.size)
        assertEquals("/storage/music/x.mp3", aimpEntries[0].path)
        assertEquals("Song X", aimpEntries[0].title)
        assertEquals("Artist X", aimpEntries[0].artist)
    }

    @Test
    fun playlistFormatsDecodesUtf16AndUtf8Boms() {
        val text = "#EXTM3U\n/Music/café.mp3\n"
        val utf16LeBytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        val utf8BomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray(Charsets.UTF_8)

        assertEquals(text, PlaylistFormats.decode(utf16LeBytes))
        assertEquals(text, PlaylistFormats.decode(utf8BomBytes))
    }

    @Test
    fun m3uSongMatcherMatchesExactRelativeFilenameAndTitleArtist() {
        val songs = listOf(
            SongEntity(id = 1, path = "/storage/emulated/0/Music/Rock/song1.mp3", title = "Song One", artist = "Band A", dateAdded = 1L),
            SongEntity(id = 2, path = "/storage/emulated/0/Music/Jazz/song2.flac", title = "Song Two", artist = "Band B", dateAdded = 2L),
            SongEntity(id = 3, path = "yt:video123", title = "Online Only", artist = "Band C", dateAdded = 3L),
        )
        val matcher = M3uSongMatcher(songs)

        // Exact path
        assertEquals(1L, matcher.match(M3uEntry("/storage/emulated/0/Music/Rock/song1.mp3"))?.id)
        // Relative path against playlistDir
        assertEquals(2L, matcher.match(M3uEntry("Jazz/song2.flac"), playlistDir = "/storage/emulated/0/Music")?.id)
        // Filename fallback
        assertEquals(1L, matcher.match(M3uEntry("D:/Other/Rock/song1.mp3"))?.id)
        // Title + artist fallback
        assertEquals(2L, matcher.match(M3uEntry("/missing/renamed.flac", title = "song two", artist = "band b"))?.id)
        // Remote songs are excluded from local matcher
        assertNull(matcher.match(M3uEntry("yt:video123", title = "Online Only", artist = "Band C")))
        assertNotNull(uniquePlaylistName("Favorites", setOf("Favorites", "Favorites (2)")).also {
            assertEquals("Favorites (3)", it)
        })
    }
}
