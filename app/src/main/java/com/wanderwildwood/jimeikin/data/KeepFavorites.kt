package com.wanderwildwood.jimeikin.data

/**
 * "Keep server favorites on the phone" (issue #13): which songs the rule hands to the download
 * queue, worked out apart from the network and the queue so it can be tested.
 *
 * Starred songs, and every song of a starred album. A starred artist is not expanded: a whole
 * discography is more than anyone means by a star. Nothing already on the phone is fetched
 * again, nothing already waiting is asked for twice, and nothing is ever deleted: a song
 * un-starred stays on the phone until it is deleted by hand.
 */
object KeepFavorites {

    /** More songs than this at once is not done: likely a whole library starred by mistake. */
    const val MAX_SONGS = 2_000

    /** Left free on the phone after the favorites, for photos, updates and the rest. */
    const val SPACE_MARGIN_BYTES = 500L * 1024 * 1024

    /**
     * A song whose size the server did not say (a song on a starred album) is taken at this
     * rate: 320 kbps, the most an MP3 holds. A FLAC is larger, which the margin partly covers.
     */
    const val ESTIMATED_BYTES_PER_SECOND = 40_000L

    /** A song with no size and no length either. */
    const val ESTIMATED_SONG_BYTES = 8L * 1024 * 1024

    sealed interface Plan {
        /** These library song ids to the queue, in album order; [alreadyKept] are here already. */
        data class Keep(val songIds: List<String>, val bytes: Long, val alreadyKept: Int) : Plan

        /** More than [MAX_SONGS] to fetch: nothing is queued. */
        data class TooMany(val count: Int) : Plan

        /** Not enough room once the margin is kept: nothing is queued. */
        data class NoRoom(val bytes: Long, val freeBytes: Long) : Plan
    }

    /**
     * @param library the server's songs in the library, streamed ("SUBSONIC") and kept
     *   ("SUBSONIC_DOWNLOAD") alike.
     * @param underway library song ids already waiting or downloading.
     * @param freeBytes room left where downloads go.
     */
    fun plan(
        starred: SubsonicStarred,
        library: List<SongEntity>,
        underway: Set<String>,
        freeBytes: Long,
    ): Plan {
        val songIds = starred.songIds.mapTo(HashSet()) { SubsonicSync.songId(it) }
        val albumIds = starred.albumIds.mapTo(HashSet()) { SubsonicSync.albumId(it) }
        val wanted = library.filter { it.id in songIds || it.albumId in albumIds }

        val alreadyKept = wanted.count { it.sourceType == SubsonicDownloader.SOURCE_TYPE }
        val toFetch = wanted
            .filter { it.sourceType == SubsonicSync.SOURCE_TYPE && it.id !in underway }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.album.orEmpty().lowercase() }, { it.discNumber ?: 1 }, { it.trackNumber ?: 0 }))

        if (toFetch.size > MAX_SONGS) return Plan.TooMany(toFetch.size)

        val bytes = toFetch.sumOf { song ->
            SubsonicSync.serverSongId(song.id)?.let { starred.sizeBySongId[it] }
                ?: song.durationMillis?.let { it / 1000 * ESTIMATED_BYTES_PER_SECOND }
                ?: ESTIMATED_SONG_BYTES
        }
        if (toFetch.isNotEmpty() && bytes > freeBytes - SPACE_MARGIN_BYTES) return Plan.NoRoom(bytes, freeBytes)

        return Plan.Keep(toFetch.map { it.id }, bytes, alreadyKept)
    }
}
