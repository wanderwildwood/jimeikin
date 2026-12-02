package com.wanderwildwood.jimeikin.data

/**
 * The guards every "keep on the phone" rule shares (issue #13), worked out apart from the
 * network and the queue so they can be tested.
 *
 * Each rule says which library songs it wants ([KeepFavorites], [serverPlaylistSongs], the song
 * just played for [RecentKeep]); this takes their union, leaves out what is already on the
 * phone or already waiting, and puts ONE cap and ONE free-space check on what is left. Over
 * either, nothing at all is queued: half of a set chosen by the queue's order is worse than
 * none and a line that says why.
 */
object KeepRules {

    /** More songs than this at once is not done: likely a whole library starred by mistake. */
    const val MAX_SONGS = 2_000

    /** Left free on the phone after the songs kept, for photos, updates and the rest. */
    const val SPACE_MARGIN_BYTES = 500L * 1024 * 1024

    /**
     * A song whose size the server did not say is taken at this rate: 320 kbps, the most an
     * MP3 holds. A FLAC is larger, which the margin partly covers.
     */
    const val ESTIMATED_BYTES_PER_SECOND = 40_000L

    /** A song with no size and no length either. */
    const val ESTIMATED_SONG_BYTES = 8L * 1024 * 1024

    /** Where the library reader puts the server's own playlists (SubsonicSync). */
    const val SERVER_PLAYLIST_PREFIX = "SUBSONIC:PLAYLIST:"

    sealed interface Plan {
        /** These library song ids to the queue, in album order; [alreadyKept] are here already. */
        data class Keep(val songIds: List<String>, val bytes: Long, val alreadyKept: Int) : Plan

        /** More than [MAX_SONGS] to fetch: nothing is queued. */
        data class TooMany(val count: Int) : Plan

        /** Not enough room once the margin is kept: nothing is queued. */
        data class NoRoom(val bytes: Long, val freeBytes: Long) : Plan
    }

    /**
     * @param wanted library song ids, the union of what each rule that is on asks for.
     * @param library the server's songs in the library, streamed ("SUBSONIC") and kept
     *   ("SUBSONIC_DOWNLOAD") alike.
     * @param underway library song ids already waiting or downloading.
     * @param freeBytes room left where downloads go.
     * @param sizeBySongId a song's size where the server said it, by library song id.
     */
    fun plan(
        wanted: Set<String>,
        library: List<SongEntity>,
        underway: Set<String>,
        freeBytes: Long,
        sizeBySongId: Map<String, Long> = emptyMap(),
    ): Plan {
        val rows = library.filter { it.id in wanted }.distinctBy { it.id }

        val alreadyKept = rows.count { it.sourceType == SubsonicDownloader.SOURCE_TYPE }
        val toFetch = rows
            .filter { it.sourceType == SubsonicSync.SOURCE_TYPE && it.id !in underway }
            .sortedWith(compareBy({ it.album.orEmpty().lowercase() }, { it.discNumber ?: 1 }, { it.trackNumber ?: 0 }))

        if (toFetch.size > MAX_SONGS) return Plan.TooMany(toFetch.size)

        val bytes = toFetch.sumOf { song ->
            sizeBySongId[song.id]
                ?: song.durationMillis?.let { it / 1000 * ESTIMATED_BYTES_PER_SECOND }
                ?: ESTIMATED_SONG_BYTES
        }
        if (toFetch.isNotEmpty() && bytes > freeBytes - SPACE_MARGIN_BYTES) return Plan.NoRoom(bytes, freeBytes)

        return Plan.Keep(toFetch.map { it.id }, bytes, alreadyKept)
    }

    /**
     * "Keep server playlists on the phone": every song on a playlist the library reader brought
     * over from the server. A playlist made on the phone or read from an .m3u is not the
     * server's and is left out.
     */
    fun serverPlaylistSongs(tracks: List<PlaylistTrackEntity>): Set<String> =
        tracks.filter { it.playlistId.startsWith(SERVER_PLAYLIST_PREFIX) }.mapTo(HashSet()) { it.songId }
}
