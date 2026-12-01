package com.wanderwildwood.jimeikin

import com.wanderwildwood.jimeikin.ui.SongUiModel

/**
 * What "On phone only" leaves in the library (issue #14): songs that play with no connection.
 * A file from a music folder, a song downloaded from the music server, and a YouTube song
 * downloaded are on the phone; a server song or a YouTube song that streams is not.
 *
 * Worked out from the rows alone, so nothing here, and nothing that asks it, needs a network.
 */
object KeptOnPhone {

    private val ON_PHONE = setOf("LOCAL_FILE", "SUBSONIC_DOWNLOAD", "ONLINE_SEARCH_DOWNLOAD")

    fun isKept(sourceType: String?): Boolean = sourceType in ON_PHONE

    /**
     * Also a server song whose file has landed since the library was last read: its row in
     * memory still says it streams (see [DownloadMarks]).
     */
    fun isKept(song: SongUiModel, landed: Set<String> = emptySet()): Boolean =
        isKept(song.sourceType) || (song.sourceType == "SUBSONIC" && song.id in landed)

    fun songs(all: List<SongUiModel>, landed: Set<String> = emptySet()): List<SongUiModel> =
        all.filter { isKept(it, landed) }

    /**
     * A playlist's whole order after the songs shown were moved among themselves: each shown
     * song takes, in its new order, one of the places the shown songs held, and every song not
     * shown keeps its own place. Without this, moving a song in the shorter list numbered only
     * the songs shown and the hidden ones collided with them.
     */
    fun order(full: List<String>, shownInNewOrder: List<String>): List<String> {
        val shown = shownInNewOrder.toSet()
        val next = shownInNewOrder.iterator()
        val result = full.map { id -> if (id in shown && next.hasNext()) next.next() else id }
        // A shown song the full order did not hold (it should not happen) goes at the end.
        val placed = result.toSet()
        return result + shownInNewOrder.filter { it !in placed }
    }
}
