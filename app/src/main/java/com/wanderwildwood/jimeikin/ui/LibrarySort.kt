package com.wanderwildwood.jimeikin.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.radio_button.RadioButtonMMD
import com.mudita.mmd.components.text.TextMMD
import com.wanderwildwood.jimeikin.R

/** The orders the Songs, Albums and Artists pages can be in; each page offers its own few. */
enum class LibrarySort(
    @StringRes val label: Int,
    /** The order said as it stands, on the row under a title. */
    @StringRes val orderLabel: Int,
) {
    NAME(R.string.library_sort_name, R.string.library_order_title),
    ARTIST(R.string.library_sort_artist, R.string.library_order_artist),
    YEAR(R.string.library_sort_year, R.string.library_order_year),
    SONG_COUNT(R.string.library_sort_song_count, R.string.library_order_song_count),
    ADDED(R.string.library_sort_added, R.string.library_order_added),
    ;

    companion object {
        val forSongs = listOf(NAME, ARTIST, ADDED)
        val forAlbums = listOf(NAME, ARTIST, YEAR, ADDED)
        val forArtists = listOf(NAME, SONG_COUNT, ADDED)

        /** A stored order, or by name where nothing usable is stored. */
        fun fromStored(name: String?, offered: List<LibrarySort>): LibrarySort =
            offered.firstOrNull { it.name == name } ?: NAME

        /** Every list arrives in name order, and every sort is stable, so equals stay by name. */
        fun songs(songs: List<SongUiModel>, by: LibrarySort, artistKey: (String) -> String): List<SongUiModel> = when (by) {
            ARTIST -> byArtist(songs, artistKey)
            // A scan dates all it finds alike, so within one date the records stay together.
            ADDED -> byArtist(songs, artistKey).sortedByDescending { it.addedAt }
            else -> songs
        }

        fun albums(albums: List<AlbumUiModel>, by: LibrarySort, artistKey: (String) -> String): List<AlbumUiModel> = when (by) {
            ARTIST -> sortedByKey(albums, compareBy<Pair<String, Int>>({ it.first.isEmpty() }, { it.first }, { it.second })) {
                artistKey(it.artist.orEmpty()) to (it.releaseYear ?: Int.MAX_VALUE)
            }
            // Newest first, and the ones with no year last.
            YEAR -> albums.sortedByDescending { it.releaseYear ?: Int.MIN_VALUE }
            ADDED -> albums.sortedByDescending { it.addedAt }
            else -> albums
        }

        fun artists(artists: List<ArtistUiModel>, by: LibrarySort): List<ArtistUiModel> = when (by) {
            SONG_COUNT -> artists.sortedByDescending { it.songCount }
            ADDED -> artists.sortedByDescending { it.addedAt }
            else -> artists
        }

        private class SongKey(val artist: String, val album: String, val disc: Int, val track: Int)

        private fun byArtist(songs: List<SongUiModel>, artistKey: (String) -> String): List<SongUiModel> = sortedByKey(
            songs,
            compareBy<SongKey>({ it.artist.isEmpty() }, { it.artist }, { it.album }, { it.disc }, { it.track }),
        ) { SongKey(artistKey(it.artist), it.album.orEmpty().lowercase(), it.discNumber ?: 1, it.trackNumber ?: Int.MAX_VALUE) }

        /** Each key worked out once, not at every comparison: a library is thousands of rows. */
        private fun <T, K> sortedByKey(items: List<T>, order: Comparator<K>, key: (T) -> K): List<T> =
            items.map { key(it) to it }.sortedWith { a, b -> order.compare(a.first, b.first) }.map { it.second }
    }
}

/** The top bar's way to a page's orders, as Files has it. A choice counts at once and closes. */
@Composable
fun SortButton(offered: List<LibrarySort>, sort: LibrarySort, onSort: (LibrarySort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(imageVector = Icons.Sort, contentDescription = stringResource(R.string.library_sort_title))
    }
    if (open) SortDialog(offered, sort, onSort, onDismiss = { open = false })
}

/** The choice of orders, from the top bar or from the row under a title. */
@Composable
internal fun SortDialog(offered: List<LibrarySort>, sort: LibrarySort, onSort: (LibrarySort) -> Unit, onDismiss: () -> Unit) {
    EInkDialog(onDismiss = onDismiss) {
        TextMMD(
            text = stringResource(R.string.library_sort_title),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        offered.forEach { by ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = by == sort, role = Role.RadioButton) {
                        onDismiss()
                        onSort(by)
                    }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButtonMMD(selected = by == sort, onClick = null)
                Spacer(Modifier.width(12.dp))
                TextMMD(text = stringResource(by.label), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
