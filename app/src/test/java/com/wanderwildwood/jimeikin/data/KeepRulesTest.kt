package com.wanderwildwood.jimeikin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepRulesTest {

    private val plenty = 100L * 1024 * 1024 * 1024

    private fun row(serverId: String, track: Int = 1, kept: Boolean = false, seconds: Long = 200) = SongEntity(
        id = SubsonicSync.songId(serverId),
        title = "Song $serverId",
        artist = "Ada Whitlock",
        album = "Harbor Lights",
        albumId = SubsonicSync.albumId("al-1"),
        discNumber = null,
        trackNumber = track,
        durationMillis = seconds * 1000,
        sourceType = if (kept) SubsonicDownloader.SOURCE_TYPE else SubsonicSync.SOURCE_TYPE,
        audioUri = "https://music.example.org/rest/stream?id=$serverId",
    )

    private fun track(playlistId: String, serverId: String, position: Int = 0) =
        PlaylistTrackEntity(playlistId = playlistId, songId = SubsonicSync.songId(serverId), position = position)

    private fun keep(plan: KeepRules.Plan) = plan as KeepRules.Plan.Keep

    @Test
    fun `a song wanted by two rules is queued once`() {
        val library = listOf(row("s1", track = 1), row("s2", track = 2), row("s3", track = 3))
        val favorites = setOf("SUBSONIC:s1", "SUBSONIC:s2")
        val playlists = setOf("SUBSONIC:s2", "SUBSONIC:s3")
        val plan = keep(KeepRules.plan(favorites + playlists, library, emptySet(), plenty))
        assertEquals(listOf("SUBSONIC:s1", "SUBSONIC:s2", "SUBSONIC:s3"), plan.songIds)
    }

    @Test
    fun `one cap is put on the union, not on each rule`() {
        val half = KeepRules.MAX_SONGS / 2 + 1
        val library = (1..half * 2).map { row("s$it", track = it) }
        val favorites = library.take(half).mapTo(HashSet()) { it.id }
        val playlists = library.drop(half).mapTo(HashSet()) { it.id }
        // Each on its own is under the cap; together they are over it, and nothing is queued.
        keep(KeepRules.plan(favorites, library, emptySet(), plenty))
        keep(KeepRules.plan(playlists, library, emptySet(), plenty))
        assertEquals(KeepRules.Plan.TooMany(half * 2), KeepRules.plan(favorites + playlists, library, emptySet(), plenty))
    }

    @Test
    fun `what is kept or waiting does not count against the cap or the room`() {
        val library = (1..KeepRules.MAX_SONGS + 2).map { row("s$it", track = it, kept = it == 1) }
        val wanted = library.mapTo(HashSet()) { it.id }
        val plan = keep(KeepRules.plan(wanted, library, setOf("SUBSONIC:s2"), plenty))
        assertEquals(KeepRules.MAX_SONGS, plan.songIds.size)
        assertEquals(1, plan.alreadyKept)
    }

    @Test
    fun `one room check is put on the union`() {
        val library = listOf(row("s1", seconds = 300), row("s2", seconds = 300))
        val one = 300 * KeepRules.ESTIMATED_BYTES_PER_SECOND
        val free = KeepRules.SPACE_MARGIN_BYTES + one + one / 2
        keep(KeepRules.plan(setOf("SUBSONIC:s1"), library, emptySet(), free))
        assertEquals(
            KeepRules.Plan.NoRoom(2 * one, free),
            KeepRules.plan(setOf("SUBSONIC:s1", "SUBSONIC:s2"), library, emptySet(), free),
        )
    }

    @Test
    fun `a size the server gave is used for that song only`() {
        val library = listOf(row("s1", seconds = 300), row("s2", seconds = 300))
        val plan = keep(KeepRules.plan(setOf("SUBSONIC:s1", "SUBSONIC:s2"), library, emptySet(), plenty, mapOf("SUBSONIC:s1" to 1_000L)))
        assertEquals(1_000L + 300 * KeepRules.ESTIMATED_BYTES_PER_SECOND, plan.bytes)
    }

    @Test
    fun `only the server's own playlists are kept`() {
        val tracks = listOf(
            track("SUBSONIC:PLAYLIST:pl-1", "s1"),
            track("SUBSONIC:PLAYLIST:pl-2", "s2"),
            track("SUBSONIC:PLAYLIST:pl-2", "s1", position = 1),
            track("M3U:/Music/road trip.m3u", "s3"),
            track("own-7", "s4"),
        )
        assertEquals(setOf("SUBSONIC:s1", "SUBSONIC:s2"), KeepRules.serverPlaylistSongs(tracks))
    }

    @Test
    fun `a playlist song that is a local file is never queued`() {
        val local = row("s9").copy(id = "/storage/Music/low tide.mp3", sourceType = "LOCAL_FILE")
        val plan = keep(KeepRules.plan(setOf(local.id), listOf(local), emptySet(), plenty))
        assertTrue(plan.songIds.isEmpty())
    }
}
