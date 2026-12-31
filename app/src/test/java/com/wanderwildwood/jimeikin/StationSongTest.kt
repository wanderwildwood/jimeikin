package com.wanderwildwood.jimeikin

import androidx.media3.common.Metadata
import androidx.media3.extractor.metadata.icy.IcyInfo
import com.wanderwildwood.jimeikin.playback.StationSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StationSongTest {
    private fun icy(title: String?) = Metadata(IcyInfo(ByteArray(0), title, null))

    @Test
    fun aStationsTitleIsShownAsItIsSent() {
        assertEquals("The Larks - Morning Road", StationSong.from(icy(" The Larks  -  Morning Road "), "Hill Radio"))
    }

    @Test
    fun aBlockWithoutATitleSaysNothing() {
        assertNull(StationSong.from(icy(null), "Hill Radio"))
        assertNull(StationSong.from(Metadata(), "Hill Radio"))
    }

    @Test
    fun noSongClearsTheLastOne() {
        for (none in listOf("", " - ", "Hill Radio", "hill radio", "https://example.org/")) {
            assertEquals(none, "", StationSong.from(icy(none), "Hill Radio"))
        }
    }

    @Test
    fun fieldsAfterTheArtistAreReadNotShown() {
        val sent = "The Larks - text=\"Morning Road\" song_spot=\"M\" MediaBaseId=\"123\""
        assertEquals("The Larks - Morning Road", StationSong.clean(sent, null))
    }

    @Test
    fun advertsAreNotSongs() {
        for (advert in listOf(
            "ADWTAG_30000 - Hill Radio - We'll Be Right Back After This Message", "STOP ADBREAK 3", "_",
            "Hill Radio - We’ll Be Right Back After This Message",
            " - text=\"Tech Report\" song_spot=\"T\" spotInstanceId=\"-1\"",
        )) {
            assertEquals(advert, "", StationSong.clean(advert, null))
        }
    }

    @Test
    fun starsBeforeTheWordsGo() {
        assertEquals("Wetter", StationSong.clean("*** Wetter", null))
    }
}
