package com.wanderwildwood.jimeikin

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.wanderwildwood.jimeikin.data.CalmMusicDatabase
import com.wanderwildwood.jimeikin.data.KeepRules
import com.wanderwildwood.jimeikin.data.PublicDownloads
import com.wanderwildwood.jimeikin.data.RecentKeep
import com.wanderwildwood.jimeikin.data.SongEntity
import com.wanderwildwood.jimeikin.data.SubsonicDownloader
import com.wanderwildwood.jimeikin.data.SubsonicSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * "Keep recently played songs", told by the player (see [RecentKeep] for the rule itself).
 *
 * No job of its own: it runs only when the player says a song started or played to its end.
 * A song played through from the server is handed to the download queue on a network that is
 * not metered, through the shared guards in [KeepRules]; the queue copies it from the player's
 * cache when that holds the whole song (SubsonicDownloader). Then the rule's own songs past the
 * number chosen are taken off the phone, oldest played first.
 *
 * The ledger is the rule's alone and lives in its own preferences file, so a song it did not
 * write there can never be deleted by it.
 */
object RecentKeeping {

    private const val TAG = "RecentKeeping"
    private const val PREFS = "keep_recent"
    private const val KEY_LEDGER = "ledger"
    private const val KEY_FAVORITES = "favorites"

    // On the main thread, as the download queue wants; one step at a time.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()

    private val _removed = MutableStateFlow(0)

    /** Moves whenever songs were taken off the phone, so the library on screen is read again. */
    val removed: StateFlow<Int> = _removed.asStateFlow()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun ledger(context: Context) = RecentKeep.decode(prefs(context).getString(KEY_LEDGER, null))

    private fun save(context: Context, ledger: Map<String, Long>) {
        prefs(context).edit { putString(KEY_LEDGER, RecentKeep.encode(ledger)) }
    }

    /**
     * What the favorites rule last wanted (ServerKeeping): never taken off the phone by this
     * rule, even after the switch is off, since a star is a reason of its own.
     */
    fun favoritesWanted(context: Context, songIds: Set<String>) {
        prefs(context).edit { putStringSet(KEY_FAVORITES, HashSet(songIds)) }
    }

    /** Downloaded by hand: the songs are the reader's now, and no longer this rule's to delete. */
    fun release(context: Context, songIds: Collection<String>) {
        if (songIds.isEmpty()) return
        val app = context.applicationContext
        scope.launch {
            lock.withLock {
                val ledger = ledger(app)
                if (songIds.any { it in ledger }) save(app, ledger - songIds.toSet())
            }
        }
    }

    /** A song started: if this rule kept it, it was played now. */
    fun started(app: CalmMusic, songId: String) {
        if (!app.settingsManager.keepRecent.value) return
        scope.launch {
            lock.withLock {
                val ledger = ledger(app)
                if (songId in ledger) save(app, ledger + (songId to System.currentTimeMillis()))
            }
        }
    }

    /**
     * A song played to its end. [inPlayer] is every song in the player's own queue, none of
     * which is taken off the phone while it is there.
     */
    fun finished(app: CalmMusic, songId: String, inPlayer: Set<String>) {
        if (!app.settingsManager.keepRecent.value) return
        if (SubsonicSync.serverSongId(songId) == null) return
        scope.launch {
            runCatching {
                lock.withLock { keepAndTrim(app, songId, inPlayer) }
            }.onFailure { Log.w(TAG, "keeping a played song failed", it) }
        }
    }

    private suspend fun keepAndTrim(app: CalmMusic, songId: String, inPlayer: Set<String>) {
        val database = CalmMusicDatabase.getDatabase(app)
        val row = withContext(Dispatchers.IO) { database.songDao().getSongById(songId) }
        val now = System.currentTimeMillis()
        var ledger = ledger(app)
        when (RecentKeep.onPlayed(row?.sourceType, songId in ledger, app.downloadQueue.isUnderway(songId))) {
            RecentKeep.Step.TOUCH -> ledger = ledger + (songId to now)
            RecentKeep.Step.KEEP -> if (row != null && ServerKeeping.onUnmeteredNetwork(app)) {
                val plan = KeepRules.plan(setOf(songId), listOf(row), emptySet(), ServerKeeping.freeBytes(app))
                if (plan is KeepRules.Plan.Keep && plan.songIds.isNotEmpty()) {
                    ledger = ledger + (songId to now)
                    save(app, ledger)
                    app.downloadQueue.enqueueServer(ServerKeeping.uiModelOf(row), byRule = true)
                }
            }
            RecentKeep.Step.NOTHING -> Unit
        }
        save(app, ledger)
        trim(app, ledger, inPlayer + songId)
    }

    /** The rule's own songs past the number chosen come off the phone. */
    private suspend fun trim(app: CalmMusic, start: Map<String, Long>, inPlayer: Set<String>) {
        if (start.isEmpty()) return
        val database = CalmMusicDatabase.getDatabase(app)
        val songDao = database.songDao()
        val rows = withContext(Dispatchers.IO) { start.keys.mapNotNull { songDao.getSongById(it) } }.associateBy { it.id }
        val underway = app.downloadQueue.items.value.filter { it.state.isActive }.mapTo(HashSet()) { it.songId }

        var ledger = start - RecentKeep.stale(start, { rows[it]?.sourceType }, underway)

        val favorites = prefs(app).getStringSet(KEY_FAVORITES, null).orEmpty()
        val playlists = if (app.settingsManager.keepServerPlaylists.value) {
            withContext(Dispatchers.IO) { KeepRules.serverPlaylistSongs(database.playlistDao().getServerPlaylistTracks()) }
        } else {
            emptySet()
        }
        val inUse = inPlayer + runCatching { app.downloadQueue.songsInUse() }.getOrDefault(emptySet())
        val protected = { id: String -> id in favorites || id in playlists || id in inUse || id in underway }

        var removedAny = false
        for (id in RecentKeep.toRemove(ledger, app.settingsManager.keepRecentCount.value, protected)) {
            val row = rows[id]
            // Out of the ledger either way: one whose file could not be deleted without asking
            // is left on the phone and not tried again.
            ledger = ledger - id
            if (row == null || row.sourceType != SubsonicDownloader.SOURCE_TYPE) continue
            if (withContext(Dispatchers.IO) { takeOff(app, row) }) {
                app.downloadQueue.forgetLanded(id)
                removedAny = true
            }
        }
        if (ledger != start) save(app, ledger)
        if (removedAny) _removed.update { it + 1 }
    }

    /**
     * The song's copy deleted and its row back to streaming, as Remove download does. Only a
     * file the app may delete without asking: nothing here puts a question on the screen in
     * the middle of the music.
     */
    private suspend fun takeOff(app: CalmMusic, row: SongEntity): Boolean {
        PublicDownloads.fileOf(row.audioUri)?.let { file ->
            if (PublicDownloads.delete(app, file) != PublicDownloads.Deletion.Done) return false
        }
        val songDao = CalmMusicDatabase.getDatabase(app).songDao()
        val restored = SubsonicDownloader.unkeep(app, row)
        if (restored != null) songDao.upsertAll(listOf(restored)) else songDao.deleteByIds(listOf(row.id))
        return true
    }
}
