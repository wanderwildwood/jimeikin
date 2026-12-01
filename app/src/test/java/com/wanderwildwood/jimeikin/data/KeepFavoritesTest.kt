package com.wanderwildwood.jimeikin.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepFavoritesTest {

    private val plenty = 100L * 1024 * 1024 * 1024

    private fun row(
        serverId: String,
        album: String = "Harbor Lights",
        albumServerId: String = "al-1",
        track: Int = 1,
        kept: Boolean = false,
        seconds: Long = 200,
    ) = SongEntity(
        id = SubsonicSync.songId(serverId),
        title = "Song $serverId",
        artist = "Tomas Reyes",
        album = album,
        albumId = SubsonicSync.albumId(albumServerId),
        discNumber = null,
        trackNumber = track,
        durationMillis = seconds * 1000,
        sourceType = if (kept) SubsonicDownloader.SOURCE_TYPE else SubsonicSync.SOURCE_TYPE,
        audioUri = "https://music.example.org/rest/stream?id=$serverId",
    )

    private fun starred(songs: List<String> = emptyList(), albums: List<String> = emptyList(), artists: List<String> = emptyList()) =
        SubsonicStarred(songs, albums, artists)

    private fun keep(plan: KeepFavorites.Plan) = plan as KeepFavorites.Plan.Keep

    @Test
    fun `starred songs are queued`() {
        val library = listOf(row("s1"), row("s2", albumServerId = "al-2"), row("s3", albumServerId = "al-3"))
        val plan = keep(KeepFavorites.plan(starred(songs = listOf("s1", "s3")), library, emptySet(), plenty))
        assertEquals(setOf("SUBSONIC:s1", "SUBSONIC:s3"), plan.songIds.toSet())
    }

    @Test
    fun `a starred album brings all its songs, in track order`() {
        val library = listOf(
            row("t3", track = 3), row("t1", track = 1), row("t2", track = 2),
            row("x", album = "Quiet Rooms", albumServerId = "al-9"),
        )
        val plan = keep(KeepFavorites.plan(starred(albums = listOf("al-1")), library, emptySet(), plenty))
        assertEquals(listOf("SUBSONIC:t1", "SUBSONIC:t2", "SUBSONIC:t3"), plan.songIds)
    }

    @Test
    fun `a starred artist is not expanded`() {
        val library = listOf(row("s1"), row("s2"))
        val plan = keep(KeepFavorites.plan(starred(artists = listOf("ar-1")), library, emptySet(), plenty))
        assertTrue(plan.songIds.isEmpty())
    }

    @Test
    fun `what is already kept or already waiting is not asked for again`() {
        val library = listOf(row("t1", track = 1, kept = true), row("t2", track = 2), row("t3", track = 3))
        val plan = keep(KeepFavorites.plan(starred(albums = listOf("al-1")), library, setOf("SUBSONIC:t3"), plenty))
        assertEquals(listOf("SUBSONIC:t2"), plan.songIds)
        assertEquals(1, plan.alreadyKept)
    }

    @Test
    fun `a song starred and on a starred album is queued once`() {
        val library = listOf(row("t1"))
        val plan = keep(KeepFavorites.plan(starred(songs = listOf("t1"), albums = listOf("al-1")), library, emptySet(), plenty))
        assertEquals(listOf("SUBSONIC:t1"), plan.songIds)
    }

    @Test
    fun `a starred song the library does not hold is left alone`() {
        val plan = keep(KeepFavorites.plan(starred(songs = listOf("gone")), listOf(row("s1")), emptySet(), plenty))
        assertTrue(plan.songIds.isEmpty())
    }

    @Test
    fun `too many songs queues nothing`() {
        val library = (1..KeepFavorites.MAX_SONGS + 1).map { row("s$it", track = it) }
        val plan = KeepFavorites.plan(starred(albums = listOf("al-1")), library, emptySet(), plenty)
        assertEquals(KeepFavorites.Plan.TooMany(KeepFavorites.MAX_SONGS + 1), plan)
    }

    @Test
    fun `not enough room past the margin queues nothing`() {
        val library = listOf(row("s1", seconds = 300))
        val song = 300 * KeepFavorites.ESTIMATED_BYTES_PER_SECOND
        val free = KeepFavorites.SPACE_MARGIN_BYTES + song - 1
        val plan = KeepFavorites.plan(starred(songs = listOf("s1")), library, emptySet(), free)
        assertEquals(KeepFavorites.Plan.NoRoom(song, free), plan)
        // Exactly enough is enough.
        keep(KeepFavorites.plan(starred(songs = listOf("s1")), library, emptySet(), free + 1))
    }

    @Test
    fun `the size the server gives is used over the estimate`() {
        val library = listOf(row("s1", seconds = 300))
        val plan = keep(
            KeepFavorites.plan(
                SubsonicStarred(listOf("s1"), emptyList(), emptyList(), mapOf("s1" to 31_000_000L)),
                library, emptySet(), plenty,
            ),
        )
        assertEquals(31_000_000L, plan.bytes)
    }

    @Test
    fun `nothing starred needs no room`() {
        val plan = keep(KeepFavorites.plan(starred(), listOf(row("s1")), emptySet(), 0L))
        assertTrue(plan.songIds.isEmpty())
    }

    @Test
    fun `getStarred2 is read for songs, albums, artists and sizes`() {
        val body = JSONObject(
            """
            {"status":"ok","version":"1.16.1","starred2":{
              "artist":[{"id":"ar-1","name":"Ada Whitlock"}],
              "album":[{"id":"al-1","name":"Harbor Lights"},{"id":"al-2","name":"Quiet Rooms"}],
              "song":[{"id":"s1","title":"Low Tide","size":5242880},{"id":"s2","title":"Salt"}]
            }}
            """.trimIndent(),
        )
        val starred = SubsonicStarred.from(body)
        assertEquals(listOf("s1", "s2"), starred.songIds)
        assertEquals(listOf("al-1", "al-2"), starred.albumIds)
        assertEquals(listOf("ar-1"), starred.artistIds)
        assertEquals(mapOf("s1" to 5_242_880L), starred.sizeBySongId)
    }

    @Test
    fun `an answer with nothing starred is empty`() {
        val starred = SubsonicStarred.from(JSONObject("""{"status":"ok","starred2":{}}"""))
        assertTrue(starred.songIds.isEmpty() && starred.albumIds.isEmpty() && starred.artistIds.isEmpty())
        assertTrue(SubsonicStarred.from(JSONObject("""{"status":"ok"}""")).songIds.isEmpty())
    }
}
