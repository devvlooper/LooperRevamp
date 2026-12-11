package com.looper.music.playback.lyrics

/**
 * 1:1 port of the 14 lyrics provider client declarations (lib/features/playback/data/lyrics_providers).
 * Each client wraps [LyricsFetcher] for the corresponding provider id.
 */
class AmllClient(private val fetcher: LyricsFetcher)
class BetterLyricsClient(private val fetcher: LyricsFetcher)
class BiniLyricsClient(private val fetcher: LyricsFetcher)
class KuGouClient(private val fetcher: LyricsFetcher)
class LrcRedClient(private val fetcher: LyricsFetcher)
class LyricifyClient(private val fetcher: LyricsFetcher)
class LyricsPlusClient(private val fetcher: LyricsFetcher)
class MusixmatchClient(private val fetcher: LyricsFetcher)
class NetEaseClient(private val fetcher: LyricsFetcher)
class PaxSenixClient(private val fetcher: LyricsFetcher)
class SimpMusicClient(private val fetcher: LyricsFetcher)
class UnisonClient(private val fetcher: LyricsFetcher)
class YtCaptionsClient(private val fetcher: LyricsFetcher)
class YtMusicLyricsClient(private val fetcher: LyricsFetcher)
