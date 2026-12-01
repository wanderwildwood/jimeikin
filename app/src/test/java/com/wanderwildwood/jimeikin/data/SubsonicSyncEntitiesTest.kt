package com.wanderwildwood.jimeikin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rows a library read becomes, from a made-up server: each song asks the client for its
 * address once and never for a login, so no row carries one and the build stays cheap.
 */
class SubsonicSyncEntitiesTest {

    private class CountingClient : MusicServerClient {
        var addresses = 0
        var signings = 0
        override suspend fun ping(): SubsonicResult<Unit> = SubsonicResult.Success(Unit)
        override suspend fun fetchLibrary(onProgress: suspend (SubsonicProgress) -> Unit): SubsonicResult<SubsonicLibrary> =
            error("not asked")
        override suspend fun fetchAlbum(albumId: String): SubsonicResult<Pair<SubsonicAlbum, List<SubsonicSong>>> =
            error("not asked")
        override suspend fun fetchSong(songId: String): SubsonicResult<SubsonicSong?> = error("not asked")
        override suspend fun fetchArtist(artistId: String): SubsonicResult<Pair<String, List<SubsonicAlbum>>> =
            error("not asked")
        override suspend fun fetchPlaylists(): SubsonicResult<List<SubsonicPlaylist>> = error("not asked")
        override fun streamUrl(songId: String, suffix: String?): String {
            addresses++
            return "https://music.example.org/rest/stream?v=1.16.1&c=jimeikin&f=json&id=$songId&format=raw"
        }
        override fun signed(url: String): String {
            signings++
            return url
        }
        override val sendsPassword: Boolean = false
    }

    private fun song(id: String, albumId: String, artist: String) = SubsonicSong(
        id = id, title = "Song $id", artist = artist, artistId = null, album = "Album $albumId",
        albumId = albumId, trackNumber = 1, discNumber = 1, year = 2001, durationMillis = 200_000L,
        sizeBytes = null, suffix = "flac",
    )

    @Test
    fun `one address a song, no login, songs filed under the album artist`() {
        val albums = (1..30).map { i ->
            SubsonicAlbum(id = "al$i", name = "Album al$i", artist = if (i % 2 == 0) "The Lanterns" else "Ada Whitlock", artistId = null, year = 2001)
        }
        val songs = albums.flatMap { a -> (1..12).map { n -> song("${a.id}-$n", a.id, "Tomas Reyes") } }
        val client = CountingClient()

        val (songRows, albumRows, artistRows) = SubsonicSync.entities(client, SubsonicLibrary(albums, songs))

        assertEquals(songs.size, songRows.size)
        assertEquals(songs.size, client.addresses)
        assertEquals(0, client.signings)
        assertEquals(albums.size, albumRows.size)
        assertEquals(setOf("The Lanterns", "Ada Whitlock"), artistRows.map { it.name }.toSet())
        songRows.forEach { row ->
            assertTrue(row.audioUri, row.audioUri.endsWith("&id=" + SubsonicSync.serverSongId(row.id) + "&format=raw"))
            assertEquals(SubsonicSync.SOURCE_TYPE, row.sourceType)
        }
        // A guest on every track does not split the albums: the album's artist is who it is filed under.
        assertEquals(2, songRows.map { it.artistId }.toSet().size)
    }
}
