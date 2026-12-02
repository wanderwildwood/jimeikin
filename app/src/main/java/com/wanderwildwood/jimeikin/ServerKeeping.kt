package com.wanderwildwood.jimeikin

import android.content.Context
import android.net.ConnectivityManager
import android.text.format.Formatter
import com.wanderwildwood.jimeikin.data.CalmMusicDatabase
import com.wanderwildwood.jimeikin.data.KeepFavorites
import com.wanderwildwood.jimeikin.data.KeepRules
import com.wanderwildwood.jimeikin.data.MusicServerClient
import com.wanderwildwood.jimeikin.data.SongEntity
import com.wanderwildwood.jimeikin.data.SubsonicDownloader
import com.wanderwildwood.jimeikin.data.SubsonicResult
import com.wanderwildwood.jimeikin.data.SubsonicSync
import com.wanderwildwood.jimeikin.ui.SongUiModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The "keep on the phone" rules that follow a library read, run once as one pass: "Keep server
 * favorites on the phone" and "Keep server playlists on the phone". What each rule that is on
 * wants is gathered, and the union goes through the shared guards in [KeepRules] (one cap, one
 * check of the room) to the download queue.
 *
 * Run only straight after a library read the reader or the app was doing anyway, and when a
 * switch is turned on; there is no job of its own in the background. Only on a network that is
 * not metered: the songs it queues are fetched by the same queue as a song kept by hand. It
 * never deletes.
 */
object ServerKeeping {

    /**
     * The line that says how it went, or null when every rule is off or this kind of server is
     * not asked. The library is read from the database, so call it after the read is written.
     */
    suspend fun keep(app: CalmMusic, client: MusicServerClient): String? {
        val settings = app.settingsManager
        val favoritesOn = settings.keepServerFavorites.value
        val playlistsOn = settings.keepServerPlaylists.value
        if (!favoritesOn && !playlistsOn) return null
        // The favorites keep their own words when they are the only rule on.
        val favoritesOnly = !playlistsOn
        val res = app.resources
        if (!onUnmeteredNetwork(app)) {
            return res.getString(if (favoritesOnly) R.string.favorites_wait_for_wifi else R.string.keep_wait_for_wifi)
        }

        var notRead: String? = null
        val starred = if (favoritesOn) {
            when (val r = client.fetchStarred()) {
                // A kind of server that keeps no stars: with nothing else on, nothing to say.
                null -> if (favoritesOnly) return null else null
                is SubsonicResult.Failure -> {
                    notRead = res.getString(R.string.favorites_not_read, r.message)
                    if (favoritesOnly) return notRead
                    null
                }
                is SubsonicResult.Success -> r.value
            }
        } else {
            null
        }

        val database = CalmMusicDatabase.getDatabase(app)
        val songDao = database.songDao()
        val library = withContext(Dispatchers.IO) {
            songDao.getSongsBySourceType(SubsonicSync.SOURCE_TYPE) +
                songDao.getSongsBySourceType(SubsonicDownloader.SOURCE_TYPE)
        }
        val fromPlaylists = if (playlistsOn) {
            withContext(Dispatchers.IO) { KeepRules.serverPlaylistSongs(database.playlistDao().getServerPlaylistTracks()) }
        } else {
            emptySet()
        }
        val fromFavorites = starred?.let { KeepFavorites.wanted(it, library) }.orEmpty()
        // "Keep recently played songs" never takes a favorite off the phone.
        if (starred != null) RecentKeeping.favoritesWanted(app, fromFavorites)
        val sizes = starred?.let { KeepFavorites.sizes(it) }.orEmpty()
        val freeBytes = freeBytes(app)

        val said = withContext(Dispatchers.Main) {
            // Read and added to on the main thread, as the queue wants (DownloadQueue).
            val underway = app.downloadQueue.items.value
                .filter { it.state.isActive }
                .mapTo(HashSet()) { it.songId }
            when (val plan = KeepRules.plan(fromFavorites + fromPlaylists, library, underway, freeBytes, sizes)) {
                is KeepRules.Plan.TooMany -> res.getString(
                    if (favoritesOnly) R.string.favorites_too_many else R.string.keep_too_many,
                    plan.count,
                    KeepRules.MAX_SONGS,
                )
                is KeepRules.Plan.NoRoom -> res.getString(
                    if (favoritesOnly) R.string.favorites_no_room else R.string.keep_no_room,
                    Formatter.formatShortFileSize(app, plan.bytes),
                    Formatter.formatShortFileSize(app, plan.freeBytes),
                )
                is KeepRules.Plan.Keep -> {
                    if (plan.songIds.isEmpty()) {
                        res.getString(if (favoritesOnly) R.string.favorites_all_kept else R.string.keep_all_kept)
                    } else {
                        val byId = library.associateBy { it.id }
                        plan.songIds.mapNotNull { byId[it] }.forEach { row -> app.downloadQueue.enqueueServer(uiModelOf(row), byRule = true) }
                        res.getQuantityString(
                            if (favoritesOnly) R.plurals.favorites_keeping else R.plurals.keep_keeping,
                            plan.songIds.size,
                            plan.songIds.size,
                        )
                    }
                }
            }
        }
        return listOfNotNull(notRead, said).joinToString(" ")
    }

    /** What the download queue is handed for a library row. */
    internal fun uiModelOf(row: SongEntity) = SongUiModel(
        id = row.id,
        title = row.title,
        artist = row.artist,
        durationMillis = row.durationMillis,
        discNumber = row.discNumber,
        trackNumber = row.trackNumber,
        sourceType = row.sourceType,
        audioUri = row.audioUri,
        album = row.album,
    )

    /** Room left where downloads go; none when it cannot be read. */
    internal suspend fun freeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        runCatching { (context.getExternalFilesDir(null) ?: context.filesDir).usableSpace }.getOrDefault(0L)
    }

    /** Wi-Fi or another network that is not metered; not mobile data, and not no network. */
    internal fun onUnmeteredNetwork(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching false
        cm.activeNetwork != null && !cm.isActiveNetworkMetered
    }.getOrDefault(false)
}
