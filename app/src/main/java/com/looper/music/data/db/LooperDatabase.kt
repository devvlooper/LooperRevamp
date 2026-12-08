package com.looper.music.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SongEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        PlayEventEntity::class,
        PlaylistEntity::class,
        SongFtsEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(LooperTypeConverters::class)
abstract class LooperDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun albumDao(): AlbumDao
    abstract fun artistDao(): ArtistDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun playEventDao(): PlayEventDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Additive indices on songs
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_title` ON `songs` (`title`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_genre` ON `songs` (`genre`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_isFavorite` ON `songs` (`isFavorite`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_playCount` ON `songs` (`playCount`)")

                // Additive index on albums
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_artist` ON `albums` (`artist`)")

                // Additive indices on play_events
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_events_songId` ON `play_events` (`songId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_events_songPath` ON `play_events` (`songPath`)")

                // Additive indices on playlists
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlists_dateModified` ON `playlists` (`dateModified`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlists_lastPlayed` ON `playlists` (`lastPlayed`)")

                // External-content FTS4 virtual table + sync triggers for fast song search
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `songs_fts` USING FTS4(" +
                        "`title` TEXT NOT NULL, `artist` TEXT, `album` TEXT, `lyrics` TEXT, content=`songs`)"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_songs_fts_BEFORE_UPDATE " +
                        "BEFORE UPDATE ON `songs` BEGIN DELETE FROM `songs_fts` WHERE `docid`=old.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_songs_fts_BEFORE_DELETE " +
                        "BEFORE DELETE ON `songs` BEGIN DELETE FROM `songs_fts` WHERE `docid`=old.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_songs_fts_AFTER_UPDATE " +
                        "AFTER UPDATE ON `songs` BEGIN INSERT INTO `songs_fts`(`docid`, `title`, `artist`, `album`, `lyrics`) " +
                        "VALUES (new.`rowid`, new.`title`, new.`artist`, new.`album`, new.`lyrics`); END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_songs_fts_AFTER_INSERT " +
                        "AFTER INSERT ON `songs` BEGIN INSERT INTO `songs_fts`(`docid`, `title`, `artist`, `album`, `lyrics`) " +
                        "VALUES (new.`rowid`, new.`title`, new.`artist`, new.`album`, new.`lyrics`); END"
                )
                db.execSQL("INSERT INTO `songs_fts`(`songs_fts`) VALUES('rebuild')")
            }
        }
    }
}
