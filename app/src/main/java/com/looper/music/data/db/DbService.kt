package com.looper.music.data.db

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Facade over [LooperDatabase] and its Room DAOs, mirroring `DbService` from
 * `looper_music` for callers that need unified database access.
 */
@Singleton
class DbService @Inject constructor(
    val database: LooperDatabase,
    val songDao: SongDao,
    val albumDao: AlbumDao,
    val artistDao: ArtistDao,
    val playlistDao: PlaylistDao,
    val playEventDao: PlayEventDao,
) {
    suspend fun clearAll() {
        songDao.clearAll()
        albumDao.deleteAll()
        artistDao.deleteAll()
        playEventDao.clearAll()
    }
}
