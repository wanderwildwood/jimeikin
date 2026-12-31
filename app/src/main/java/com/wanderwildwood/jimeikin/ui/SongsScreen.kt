package com.wanderwildwood.jimeikin.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.text.TextMMD
import com.wanderwildwood.jimeikin.R

data class SongUiModel(
    val id: String,
    val title: String,
    val artist: String,
    val durationText: String? = null,
    val durationMillis: Long? = null,
    val discNumber: Int? = null,
    val trackNumber: Int? = null,
    val sourceType: String = "ONLINE_SEARCH",
    val audioUri: String? = null,
    val album: String? = null,
    /** When it came into the library, on the Songs page's rows; 0 where that is not known. */
    val addedAt: Long = 0L,
)

/**
 * Whether a YouTube song is already on the phone as a download. A listing from YouTube names
 * the video even once its file is here, so the row alone cannot say. Provided once at the top,
 * like [LocalEditDetails], so every row and every page asks the same question the same way.
 */
val LocalIsDownloaded = compositionLocalOf<(SongUiModel) -> Boolean> { { false } }

/**
 * Where each song that keeps its place stopped, by song id: long tracks and the file a book
 * folder was left on (see ResumeRules). Its row says so in place of the bare length.
 */
val LocalResumeMarks = compositionLocalOf<Map<String, Long>> { emptyMap() }

/**
 * Whether a download-it-all button has anything behind it: a song still on a music server, or a
 * YouTube song not yet downloaded where YouTube downloads are on. Songs already on the phone
 * need nothing.
 */
fun List<SongUiModel>.hasSongsToKeep(
    canKeepOnline: Boolean,
    isDownloaded: (SongUiModel) -> Boolean = { false },
): Boolean = any {
    it.sourceType == "SUBSONIC" || (canKeepOnline && it.sourceType == "ONLINE_SEARCH" && !isDownloaded(it))
}

@Composable
fun SongsScreen(
    songs: List<SongUiModel>,
    isLoading: Boolean,
    errorMessage: String?,
    currentSongId: String?,
    isSyncInProgress: Boolean,
    onPlaySongClick: (SongUiModel) -> Unit,
    onShuffleClick: () -> Unit,
    onAddToPlaylistClick: (SongUiModel) -> Unit,
    onPlayNextClick: (SongUiModel) -> Unit,
    onAddToQueueClick: (SongUiModel) -> Unit,
    onRemoveFromLibraryClick: (SongUiModel) -> Unit,
    onDeleteClick: (SongUiModel) -> Unit,
    onKeepOnPhoneClick: (SongUiModel) -> Unit = {},
    onOpenStreamingSettingsClick: () -> Unit,
    onOpenLocalSettingsClick: () -> Unit,
    onOpenMusicServerClick: () -> Unit = {},
    /** Reads the library again from where it comes from; a swipe down on the list's first page. */
    onPullAtTop: (() -> Unit)? = null,
    /** Said in place of the list when it is empty because On phone only leaves nothing. */
    emptyNote: String? = null,
    sort: LibrarySort = LibrarySort.NAME,
    onSort: (LibrarySort) -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        if (!isLoading && errorMessage == null && songs.isNotEmpty()) {
            SortShuffleRow(LibrarySort.forSongs, sort, onSort, onShuffleClick)
        }
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        TextMMD(text = stringResource(R.string.library_songs_loading), modifier = Modifier.padding(horizontal = 16.dp), textAlign = TextAlign.Center)
                    }
                }

                // Only when there is nothing else to show. This error comes from the scan of
                // the folders on the phone and from nowhere else, but this list holds the
                // music server's songs too - so a card that failed to mount, or a folder
                // whose permission did not survive an update, used to replace a working
                // library of thousands with the words "could not be read". The failure is
                // worth saying when it leaves the reader with nothing; it is not worth
                // hiding everything they still have.
                errorMessage != null && songs.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        TextMMD(text = stringResource(R.string.library_songs_error), modifier = Modifier.padding(horizontal = 16.dp), textAlign = TextAlign.Center)
                    }
                }

                songs.isEmpty() && isSyncInProgress -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        TextMMD(text = stringResource(R.string.library_sync_in_progress), modifier = Modifier.padding(horizontal = 16.dp), textAlign = TextAlign.Center)
                    }
                }

                songs.isEmpty() && emptyNote != null -> {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TextMMD(text = emptyNote)
                    }
                }

                songs.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        LibraryOnboardingEmptyState(
                            title = stringResource(R.string.library_songs_empty_title),
                            body = stringResource(R.string.library_nothing_added_yet),
                            onOpenStreamingSettingsClick = onOpenStreamingSettingsClick,
                            onOpenLocalSettingsClick = onOpenLocalSettingsClick,
                            onOpenMusicServerClick = onOpenMusicServerClick,
                        )
                    }
                }

                else -> {
                    PagedColumnMMD(
                        startsOverOn = sort,
                        onPullAtTop = onPullAtTop,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 8.dp,
                            end = 16.dp,
                            bottom = 0.dp,
                        ),
                    ) {
                        item(key = "menu-hint") { MenuHintLine() }
                        items(
                            items = songs,
                            key = { it.id },
                        ) { song ->
                            val isLast = song.id == songs.lastOrNull()?.id
                            SongItem(
                                song = song,
                                isCurrentlyPlaying = song.id == currentSongId,
                                onClick = { onPlaySongClick(song) },
                                onAddToPlaylist = { onAddToPlaylistClick(song) },
                                onPlayNext = { onPlayNextClick(song) },
                                onAddToQueue = { onAddToQueueClick(song) },
                                onRemoveFromLibrary = { onRemoveFromLibraryClick(song) },
                                onDelete = { onDeleteClick(song) },
                                onKeepOnPhone = { onKeepOnPhoneClick(song) },
                                isDownloaded = false,
                                isInLibrary = true,
                                showDivider = !isLast,
                            )
                        }
                    }
                }
            }
        }
    }
}
