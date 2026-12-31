package com.wanderwildwood.jimeikin.playback

import androidx.annotation.OptIn
import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.TextInformationFrame

/**
 * The song a live station says it is playing, read out of the stream itself. Nothing is looked
 * up anywhere: a station that sends no titles shows none.
 */
object StationSong {

    /** What advert systems write where the song goes: "ADWTAG_30000 - ...", "STOP ADBREAK 3". */
    private val ADVERT = Regex("\\bADWTAG|\\bADBREAK\\b|\\bbe right back after\\b", RegexOption.IGNORE_CASE)

    /**
     * What [metadata] says about the song, cleaned; null when it says nothing about one, and ""
     * when it says that no song is named now (an advert, the news), which clears the last one.
     */
    @OptIn(UnstableApi::class)
    fun from(metadata: Metadata, station: String?): String? {
        var title: String? = null
        var artist: String? = null
        for (i in 0 until metadata.length()) {
            when (val entry = metadata.get(i)) {
                is IcyInfo -> entry.title?.let { return clean(it, station) }
                is TextInformationFrame -> when (entry.id) {
                    "TIT2" -> title = entry.values.firstOrNull()
                    "TPE1" -> artist = entry.values.firstOrNull()
                }
            }
        }
        if (title == null) return null
        return clean(listOfNotNull(artist?.takeIf { it.isNotBlank() }, title).joinToString(" - "), station)
    }

    /** One line, fit to show; "" when there is no song in it. */
    fun clean(raw: String, station: String?): String {
        // Some large networks send a list of fields after the artist: text="The Song" song_spot="M" ...
        val field = Regex("^(.*?)(?:\\s+-\\s+)?\\btext=\"([^\"]*)\"").find(raw)
        val said = if (field == null) raw else {
            listOf(field.groupValues[1], field.groupValues[2]).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" - ")
        }
        // Those networks mark music M and F; T is an advert or the traffic.
        if (field != null && Regex("song_spot=\"T\"").containsMatchIn(raw)) return ""
        if (ADVERT.containsMatchIn(raw)) return ""
        val line = said.replace(Regex("\\s+"), " ").trim().trim('-', '|', '~', '*', ' ').trim()
        return when {
            line.none { it.isLetterOrDigit() } -> ""
            station != null && line.equals(station.trim(), ignoreCase = true) -> ""
            line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true) -> ""
            else -> line
        }
    }
}
