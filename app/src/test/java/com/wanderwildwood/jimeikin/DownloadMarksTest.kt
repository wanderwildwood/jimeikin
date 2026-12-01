package com.wanderwildwood.jimeikin

import com.wanderwildwood.jimeikin.ui.SongUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class DownloadMarksTest {

    private fun song(id: String, sourceType: String = "SUBSONIC") =
        SongUiModel(id = id, title = "Song $id", artist = "The Lanterns", sourceType = sourceType)

    @Test
    fun aLandedServerSongShowsAsAFile() {
        val rows = listOf(song("a"), song("b"), song("c"))
        val shown = DownloadMarks.marked(rows, setOf("b"))
        assertEquals(listOf("SUBSONIC", "SUBSONIC_DOWNLOAD", "SUBSONIC"), shown.map { it.sourceType })
        assertSame(rows[0], shown[0])
        assertSame(rows[2], shown[2])
    }

    @Test
    fun nothingLandedHere_theSameListComesBack() {
        val rows = listOf(song("a"), song("b"))
        assertSame(rows, DownloadMarks.marked(rows, emptySet()))
        assertSame(rows, DownloadMarks.marked(rows, setOf("z")))
    }

    @Test
    fun aRowAlreadyAFileIsLeftAlone() {
        val rows = listOf(song("a", "SUBSONIC_DOWNLOAD"), song("b", "LOCAL_FILE"))
        assertSame(rows, DownloadMarks.marked(rows, setOf("a", "b")))
    }

    @Test
    fun removingADownloadTakesTheMarkOff() {
        val landed = DownloadMarks.landed(emptySet(), "a")
        assertEquals(setOf("a"), landed)
        assertEquals(landed, DownloadMarks.landed(landed, "a"))
        val after = DownloadMarks.forgotten(landed, "a")
        assertEquals(emptySet<String>(), after)
        val rows = listOf(song("a"))
        assertSame(rows, DownloadMarks.marked(rows, after))
        assertEquals(after, DownloadMarks.forgotten(after, "a"))
    }
}
