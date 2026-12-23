package com.wanderwildwood.jimeikin.ui

import com.wanderwildwood.jimeikin.data.ArtistNames
import com.wanderwildwood.jimeikin.data.SongAdded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibrarySortTest {
    private val key: (String) -> String = { it.lowercase() }

    private fun song(id: String, artist: String, album: String? = null, track: Int? = null, disc: Int? = null, added: Long = 0) =
        SongUiModel(id, id, artist, album = album, trackNumber = track, discNumber = disc, addedAt = added)

    private fun album(id: String, artist: String? = null, year: Int? = null, added: Long = 0) =
        AlbumUiModel(id, id, artist, "LOCAL_FILE", releaseYear = year, addedAt = added)

    @Test
    fun byNameIsTheListAsItCame() {
        val songs = listOf(song("b", "x"), song("a", "y"))
        assertEquals(songs, LibrarySort.songs(songs, LibrarySort.NAME, key))
    }

    @Test
    fun songsByArtistFollowTheRecord() {
        val songs = listOf(
            song("a", "Reyes", "Two", 1), song("b", "ada", "One", 2, 2), song("c", "Ada", "One", 9, 1),
            song("d", "", "Z"), song("e", "Ada", "One", 1, 1),
        )
        assertEquals(listOf("e", "c", "b", "a", "d"), LibrarySort.songs(songs, LibrarySort.ARTIST, key).map { it.id })
    }

    @Test
    fun lastAddedIsNewestFirstWithARecordTogether() {
        val songs = listOf(song("a", "A", "R", 2, added = 5), song("b", "B", added = 9), song("c", "A", "R", 1, added = 5), song("d", "C"))
        assertEquals(listOf("b", "c", "a", "d"), LibrarySort.songs(songs, LibrarySort.ADDED, key).map { it.id })
    }

    @Test
    fun albumsByYearPutTheUndatedLast() {
        val albums = listOf(album("a"), album("b", year = 1970), album("c", year = 2020), album("d", year = 1970))
        assertEquals(listOf("c", "b", "d", "a"), LibrarySort.albums(albums, LibrarySort.YEAR, key).map { it.id })
    }

    @Test
    fun albumsByArtistCanPassTheThe() {
        val albums = listOf(album("a", "The Bees"), album("b", "Cass"), album("c"), album("d", "Abe"))
        assertEquals(listOf("d", "b", "a", "c"), LibrarySort.albums(albums, LibrarySort.ARTIST, key).map { it.id })
        assertEquals(listOf("d", "a", "b", "c"), LibrarySort.albums(albums, LibrarySort.ARTIST, ArtistNames::sortIgnoringThe).map { it.id })
    }

    @Test
    fun artistsByCountAndByDate() {
        val artists = listOf(ArtistUiModel("a", "a", 1, 1, addedAt = 7), ArtistUiModel("b", "b", 5, 1), ArtistUiModel("c", "c", 5, 1, addedAt = 8))
        assertEquals(listOf("b", "c", "a"), LibrarySort.artists(artists, LibrarySort.SONG_COUNT).map { it.id })
        assertEquals(listOf("c", "a", "b"), LibrarySort.artists(artists, LibrarySort.ADDED).map { it.id })
    }

    @Test
    fun anUnknownStoredOrderIsByName() {
        assertEquals(LibrarySort.NAME, LibrarySort.fromStored("YEAR", LibrarySort.forSongs))
        assertEquals(LibrarySort.ADDED, LibrarySort.fromStored("ADDED", LibrarySort.forSongs))
        assertEquals(LibrarySort.NAME, LibrarySort.fromStored(null, LibrarySort.forAlbums))
    }

    @Test
    fun serverDatesInEachShape() {
        assertEquals(1000L, SongAdded.parseServerDate("1970-01-01T00:00:01Z"))
        assertEquals(1000L, SongAdded.parseServerDate("1970-01-01T01:00:01.0000000+01:00"))
        assertEquals(1000L, SongAdded.parseServerDate("1970-01-01T00:00:01"))
        assertNull(SongAdded.parseServerDate(""))
        assertNull(SongAdded.parseServerDate("soon"))
        assertNull(SongAdded.parseServerDate("0001-01-01T00:00:00Z"))
    }
}
