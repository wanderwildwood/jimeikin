package com.wanderwildwood.jimeikin

import com.wanderwildwood.jimeikin.ui.SongUiModel

/**
 * Which songs from the music server have landed on the phone since the app opened, so a row
 * can show its mark the moment its own file is whole rather than when the whole batch is.
 *
 * The database row changes as each file lands, but the rows on a page come from the library
 * read in memory, which is read again behind the download (and is heavy on a large library).
 * This is the cheap part: a set of song ids, and a pass over a page's own rows.
 */
object DownloadMarks {

    /** The id added, for the song whose file has just been committed. */
    fun landed(set: Set<String>, songId: String): Set<String> = if (songId in set) set else set + songId

    /** The id taken out, for a download that was removed: the row streams again. */
    fun forgotten(set: Set<String>, songId: String): Set<String> = if (songId in set) set - songId else set

    /**
     * The page's rows with each landed server song shown as the file it now is. Rows that
     * need no change are the same objects, and the same list comes back when nothing does,
     * so nothing off the changed rows is drawn again.
     */
    fun marked(songs: List<SongUiModel>, landed: Set<String>): List<SongUiModel> {
        if (landed.isEmpty()) return songs
        var changed = false
        val result = songs.map { song ->
            if (song.sourceType == SERVER && song.id in landed) {
                changed = true
                song.copy(sourceType = SERVER_DOWNLOAD)
            } else {
                song
            }
        }
        return if (changed) result else songs
    }

    private const val SERVER = "SUBSONIC"
    private const val SERVER_DOWNLOAD = "SUBSONIC_DOWNLOAD"
}
