package com.wanderwildwood.jimeikin.data

/**
 * "Keep server favorites on the phone" (issue #13): which songs the rule wants kept. The
 * guards it shares with the other rules (the cap, the room, what is already here) are in
 * [KeepRules].
 *
 * Starred songs, and every song of a starred album. A starred artist is not expanded: a whole
 * discography is more than anyone means by a star. Nothing is ever deleted: a song un-starred
 * stays on the phone until it is deleted by hand.
 */
object KeepFavorites {

    /** The library song ids the stars stand for, of the songs the library holds. */
    fun wanted(starred: SubsonicStarred, library: List<SongEntity>): Set<String> {
        val songIds = starred.songIds.mapTo(HashSet()) { SubsonicSync.songId(it) }
        val albumIds = starred.albumIds.mapTo(HashSet()) { SubsonicSync.albumId(it) }
        return library.filter { it.id in songIds || it.albumId in albumIds }.mapTo(HashSet()) { it.id }
    }

    /** The sizes the server gave with its starred songs, by library song id. */
    fun sizes(starred: SubsonicStarred): Map<String, Long> =
        starred.sizeBySongId.mapKeys { (serverId, _) -> SubsonicSync.songId(serverId) }

    /** The favorites on their own, through the shared guards. */
    fun plan(
        starred: SubsonicStarred,
        library: List<SongEntity>,
        underway: Set<String>,
        freeBytes: Long,
    ): KeepRules.Plan = KeepRules.plan(wanted(starred, library), library, underway, freeBytes, sizes(starred))
}
