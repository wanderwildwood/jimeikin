package com.wanderwildwood.jimeikin.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SubsonicFolderTest {
    private fun song(artist: String, album: String?, title: String) = SongEntity(
        id = "SUBSONIC:1", title = title, artist = artist, album = album, albumId = null,
        discNumber = null, trackNumber = null, durationMillis = 1000L, sourceType = "SUBSONIC",
        audioUri = "http://example/rest/stream?id=1",
    )

    @Test
    fun server_downloads_use_artist_then_album_folders() {
        assertEquals(
            "Music/The Lanterns/Lamplight/",
            SubsonicDownloader.sharedRelativePath(song("The Lanterns", "Lamplight", "Harbor")),
        )
        assertEquals(
            "Music/The Lanterns/Unknown Album/",
            SubsonicDownloader.sharedRelativePath(song("The Lanterns", null, "Harbor")),
        )
        assertEquals(
            "Music/Unknown Artist/Unknown Album/",
            SubsonicDownloader.sharedRelativePath(song("", " ", "Harbor")),
        )
        assertEquals(
            "Music/A_B/C_D/",
            SubsonicDownloader.sharedRelativePath(song("A/B", "C:D", "Harbor")),
        )
    }
}
