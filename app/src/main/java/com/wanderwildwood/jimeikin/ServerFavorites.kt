package com.wanderwildwood.jimeikin

import android.net.ConnectivityManager
import android.text.format.Formatter
import com.wanderwildwood.jimeikin.data.CalmMusicDatabase
import com.wanderwildwood.jimeikin.data.KeepFavorites
import com.wanderwildwood.jimeikin.data.MusicServerClient
import com.wanderwildwood.jimeikin.data.SubsonicDownloader
import com.wanderwildwood.jimeikin.data.SubsonicResult
import com.wanderwildwood.jimeikin.data.SubsonicSync
import com.wanderwildwood.jimeikin.ui.SongUiModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Keep server favorites on the phone", run once: what is starred goes to the download queue
 * (see [KeepFavorites] for what is chosen).
 *
 * Run only straight after a library read the reader or the app was doing anyway, and when the
 * switch is turned on; there is no job of its own in the background. It asks the server one
 * thing, getStarred2, and only on a network that is not metered: the songs it queues are
 * fetched by the same queue as a song kept by hand.
 */
object ServerFavorites {

    /**
     * The line that says how it went, or null when the switch is off or this kind of server is
     * not asked. The library is read from the database, so call it after the read is written.
     */
    suspend fun keep(app: CalmMusic, client: MusicServerClient): String? {
        if (!app.settingsManager.keepServerFavorites.value) return null
        val res = app.resources
        if (!onUnmeteredNetwork(app)) return res.getString(R.string.favorites_wait_for_wifi)

        val starred = when (val r = client.fetchStarred() ?: return null) {
            is SubsonicResult.Failure -> return res.getString(R.string.favorites_not_read, r.message)
            is SubsonicResult.Success -> r.value
        }
        val songDao = CalmMusicDatabase.getDatabase(app).songDao()
        val library = withContext(Dispatchers.IO) {
            songDao.getSongsBySourceType(SubsonicSync.SOURCE_TYPE) +
                songDao.getSongsBySourceType(SubsonicDownloader.SOURCE_TYPE)
        }
        val freeBytes = withContext(Dispatchers.IO) {
            runCatching { (app.getExternalFilesDir(null) ?: app.filesDir).usableSpace }.getOrDefault(0L)
        }

        return withContext(Dispatchers.Main) {
            // Read and added to on the main thread, as the queue wants (DownloadQueue).
            val underway = app.downloadQueue.items.value
                .filter { it.state.isActive }
                .mapTo(HashSet()) { it.songId }
            when (val plan = KeepFavorites.plan(starred, library, underway, freeBytes)) {
                is KeepFavorites.Plan.TooMany ->
                    res.getString(R.string.favorites_too_many, plan.count, KeepFavorites.MAX_SONGS)
                is KeepFavorites.Plan.NoRoom -> res.getString(
                    R.string.favorites_no_room,
                    Formatter.formatShortFileSize(app, plan.bytes),
                    Formatter.formatShortFileSize(app, plan.freeBytes),
                )
                is KeepFavorites.Plan.Keep -> {
                    if (plan.songIds.isEmpty()) {
                        res.getString(R.string.favorites_all_kept)
                    } else {
                        val byId = library.associateBy { it.id }
                        plan.songIds.mapNotNull { byId[it] }.forEach { row ->
                            app.downloadQueue.enqueueServer(
                                SongUiModel(
                                    id = row.id,
                                    title = row.title,
                                    artist = row.artist,
                                    durationMillis = row.durationMillis,
                                    discNumber = row.discNumber,
                                    trackNumber = row.trackNumber,
                                    sourceType = row.sourceType,
                                    audioUri = row.audioUri,
                                    album = row.album,
                                ),
                            )
                        }
                        res.getQuantityString(R.plurals.favorites_keeping, plan.songIds.size, plan.songIds.size)
                    }
                }
            }
        }
    }

    /** Wi-Fi or another network that is not metered; not mobile data, and not no network. */
    private fun onUnmeteredNetwork(app: CalmMusic): Boolean = runCatching {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return@runCatching false
        cm.activeNetwork != null && !cm.isActiveNetworkMetered
    }.getOrDefault(false)
}
