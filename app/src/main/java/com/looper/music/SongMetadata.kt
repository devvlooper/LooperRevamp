package com.looper.music

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.looper.music.data.db.SongEntity
import com.looper.music.data.settings.AppSettingsState

/** Whether song subtitles add the album ("Artist • Album"); off by default. */
fun watchShowAlbum(settings: AppSettingsState): Boolean =
    settings.showAlbumNextToArtist

/** Quick Picks add the album only when their own toggle is on as well. */
fun watchShowAlbumInQuickPicks(settings: AppSettingsState): Boolean =
    settings.showAlbumNextToArtist && settings.showAlbumInQuickPicks

/** The artist, or "Artist • Album" when [showAlbum] is true. */
fun artistAlbumLabel(
    song: SongEntity,
    context: Context,
    showAlbum: Boolean,
): String = artistAlbumLabel(
    song = song,
    unknownArtist = context.getString(R.string.unknownArtist),
    unknownAlbum = context.getString(R.string.unknownAlbum),
    showAlbum = showAlbum,
)

/** Composable overload using [stringResource] for `unknownArtist` and `unknownAlbum`. */
@Composable
fun artistAlbumLabel(
    song: SongEntity,
    showAlbum: Boolean,
): String = artistAlbumLabel(
    song = song,
    unknownArtist = stringResource(R.string.unknownArtist),
    unknownAlbum = stringResource(R.string.unknownAlbum),
    showAlbum = showAlbum,
)

private fun artistAlbumLabel(
    song: SongEntity,
    unknownArtist: String,
    unknownAlbum: String,
    showAlbum: Boolean,
): String {
    val artist = song.artist?.trim()
    val artistLabel = if (artist.isNullOrEmpty()) unknownArtist else artist
    if (!showAlbum) return artistLabel
    val album = song.album?.trim()
    val albumLabel = if (album.isNullOrEmpty()) unknownAlbum else album
    return "$artistLabel • $albumLabel"
}
