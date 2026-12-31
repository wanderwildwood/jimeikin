package com.wanderwildwood.jimeikin.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.text.TextMMD
import com.wanderwildwood.jimeikin.R
import com.wanderwildwood.jimeikin.data.RadioStationEntity

/** A way in from the Radio tab: its name and a chevron, and a quiet line only where one is needed. */
@Composable
internal fun DoorRow(title: String, onClick: () -> Unit, note: String? = null, pad: Dp = 10.dp) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = pad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            TextMMD(title, style = MaterialTheme.typography.bodyLarge)
            if (note != null) TextMMD(note, style = MaterialTheme.typography.labelSmall)
        }
        // Only a picture of "this opens something": a screen reader has the row's own role.
        TextMMD(
            "›",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 8.dp).clearAndSetSemantics {},
        )
    }
}

/**
 * A favorite station by its name alone: tap to hear it, hold for its folder or to remove it.
 * [apart] is said under the name only when another favorite has the same one.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FavouriteNameRow(name: String, apart: String?, onPlay: () -> Unit, onHold: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onPlay,
                onLongClick = onHold,
                onLongClickLabel = stringResource(R.string.player_radio_favorite_hold_action),
            )
            .heightIn(min = 48.dp)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        TextMMD(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (apart != null) TextMMD(apart, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * For the favorites that share a name with another, by id, what tells each from its namesakes:
 * its town and country (the host, for one added by its address), or the stream's address where
 * those are blank or the same too. A station with a name of its own is not in the map.
 */
internal fun tellApart(stations: List<RadioStationEntity>): Map<String, String> =
    stations
        .groupBy { it.title.trim().lowercase() }
        .values
        .filter { it.size > 1 }
        .flatMap { namesakes ->
            val where = namesakes.associate { station ->
                station.id to listOf(station.place, station.country).filter { it.isNotBlank() }.joinToString(" • ")
            }
            namesakes.map { station ->
                val own = where.getValue(station.id)
                val alone = own.isNotBlank() && where.values.count { it == own } == 1
                station.id to if (alone) own else station.streamUrl.substringAfter("://")
            }
        }
        .toMap()
