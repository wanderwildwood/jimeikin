package com.wanderwildwood.jimeikin

import com.wanderwildwood.jimeikin.ui.SongUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeptOnPhoneTest {

    private fun song(id: String, source: String) = SongUiModel(id = id, title = id, artist = "Ada Whitlock", sourceType = source)

    @Test
    fun `files, server downloads and YouTube downloads are on the phone`() {
        assertTrue(KeptOnPhone.isKept("LOCAL_FILE"))
        assertTrue(KeptOnPhone.isKept("SUBSONIC_DOWNLOAD"))
        assertTrue(KeptOnPhone.isKept("ONLINE_SEARCH_DOWNLOAD"))
    }

    @Test
    fun `streams and stations are not`() {
        assertFalse(KeptOnPhone.isKept("SUBSONIC"))
        assertFalse(KeptOnPhone.isKept("ONLINE_SEARCH"))
        assertFalse(KeptOnPhone.isKept("RADIO"))
        assertFalse(KeptOnPhone.isKept(null))
    }

    @Test
    fun `a server song that landed since the last read counts`() {
        val streamed = song("SUBSONIC:41", "SUBSONIC")
        assertFalse(KeptOnPhone.isKept(streamed))
        assertTrue(KeptOnPhone.isKept(streamed, landed = setOf("SUBSONIC:41")))
        // Landing is about server songs: a YouTube stream with the same id is still a stream.
        assertFalse(KeptOnPhone.isKept(song("SUBSONIC:41", "ONLINE_SEARCH"), landed = setOf("SUBSONIC:41")))
    }

    @Test
    fun `a partly kept album keeps only its kept songs, in order`() {
        val album = listOf(
            song("SUBSONIC:1", "SUBSONIC_DOWNLOAD"),
            song("SUBSONIC:2", "SUBSONIC"),
            song("SUBSONIC:3", "SUBSONIC_DOWNLOAD"),
            song("LOCAL_FILE:4", "LOCAL_FILE"),
        )
        assertEquals(
            listOf("SUBSONIC:1", "SUBSONIC:3", "LOCAL_FILE:4"),
            KeptOnPhone.songs(album).map { it.id },
        )
    }

    @Test
    fun `nothing kept leaves nothing`() {
        assertTrue(KeptOnPhone.songs(listOf(song("a", "SUBSONIC"), song("b", "ONLINE_SEARCH"))).isEmpty())
    }

    @Test
    fun `moving shown songs leaves the hidden ones where they were`() {
        // a, c, e are on the phone; b and d stream and are hidden. The reader moves e to the top.
        val full = listOf("a", "b", "c", "d", "e")
        assertEquals(listOf("e", "b", "a", "d", "c"), KeptOnPhone.order(full, listOf("e", "a", "c")))
    }

    @Test
    fun `with nothing hidden the order is the one shown`() {
        assertEquals(listOf("c", "a", "b"), KeptOnPhone.order(listOf("a", "b", "c"), listOf("c", "a", "b")))
    }
}
