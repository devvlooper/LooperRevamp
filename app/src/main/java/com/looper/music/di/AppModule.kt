package com.looper.music.di

import android.content.Context
import androidx.room.Room
import com.looper.music.BuildConfig
import com.looper.music.ForceWelcome
import com.looper.music.OverlayMode
import com.looper.music.StartupPermissionsGranted
import com.looper.music.data.db.AlbumDao
import com.looper.music.data.db.ArtistDao
import com.looper.music.data.db.LooperDatabase
import com.looper.music.data.db.PlayEventDao
import com.looper.music.data.db.PlaylistDao
import com.looper.music.data.db.SongDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun overlayMode(): OverlayMode = OverlayMode()

    @Provides
    @Singleton
    fun startupPermissionsGranted(): StartupPermissionsGranted = StartupPermissionsGranted()

    @Provides
    @Singleton
    fun forceWelcome(startupPermissionsGranted: StartupPermissionsGranted): ForceWelcome =
        ForceWelcome(startupPermissionsGranted)

    @Provides
    @Named("startupFile")
    fun startupFile(): String? = null

    @Provides
    @Named("appVersion")
    fun appVersion(): String = BuildConfig.VERSION_NAME

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LooperDatabase =
        Room.databaseBuilder(context, LooperDatabase::class.java, "looper_music.db")
            .addMigrations(LooperDatabase.MIGRATION_1_2)
            .build()

    @Provides fun provideSongDao(db: LooperDatabase): SongDao = db.songDao()
    @Provides fun provideAlbumDao(db: LooperDatabase): AlbumDao = db.albumDao()
    @Provides fun provideArtistDao(db: LooperDatabase): ArtistDao = db.artistDao()
    @Provides fun providePlaylistDao(db: LooperDatabase): PlaylistDao = db.playlistDao()
    @Provides fun providePlayEventDao(db: LooperDatabase): PlayEventDao = db.playEventDao()

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
}
