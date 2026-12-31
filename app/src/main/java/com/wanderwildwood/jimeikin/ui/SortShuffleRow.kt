package com.wanderwildwood.jimeikin.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.text.TextMMD
import com.wanderwildwood.jimeikin.R

/** The quiet row under the Songs title: the order the list is in, and shuffle. */
@Composable
internal fun SortShuffleRow(
    offered: List<LibrarySort>,
    sort: LibrarySort,
    onSort: (LibrarySort) -> Unit,
    onShuffle: () -> Unit,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .clickable(
                            onClickLabel = stringResource(R.string.library_sort_title),
                            role = Role.Button,
                        ) { choosing = true }
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextMMD(
                        text = stringResource(sort.orderLabel),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    // Only a picture of "this opens something".
                    TextMMD(
                        text = "›",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 6.dp).clearAndSetSemantics {},
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onShuffle)
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                TextMMD(text = stringResource(R.string.library_songs_shuffle), style = MaterialTheme.typography.bodyLarge)
            }
        }
        DottedRule()
    }
    if (choosing) {
        SortDialog(offered, sort, onSort, onDismiss = { choosing = false })
    }
}
