package com.wanderwildwood.jimeikin.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * When a song came into the library, for "Last added". A table of its own rather than a column on
 * songs: a scan and a server read replace song rows whole, and a date kept on the row would go
 * with it. A date outlives its song, so one that leaves and comes back (a card out for a day) is
 * not new again.
 */
@Entity(tableName = "song_added")
data class SongAddedEntity(
    @PrimaryKey val songId: String,
    val addedAt: Long,
)

@Dao
interface SongAddedDao {
    @Query("SELECT * FROM song_added")
    suspend fun all(): List<SongAddedEntity>

    /**
     * Dates every song that has none. It arrived just now, except on the phone's first scan
     * ([firstScan]), which finds everything at once: then the file's own date says more.
     * Server songs are dated by the server read (see [SubsonicSync]) and left out here.
     */
    @Query(
        "INSERT OR IGNORE INTO song_added(songId, addedAt) " +
            "SELECT id, CASE WHEN :firstScan AND sourceType = 'LOCAL_FILE' AND localLastModifiedMillis > 0 " +
            "THEN MIN(localLastModifiedMillis, :now) ELSE :now END " +
            "FROM songs WHERE sourceType != 'SUBSONIC'",
    )
    suspend fun stampNew(firstScan: Boolean, now: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM song_added WHERE songId LIKE 'SUBSONIC:%')")
    suspend fun hasServerSongs(): Boolean

    /** The server's own dates, which correct any kept from before they were known. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun set(rows: List<SongAddedEntity>)

    /** For a server that gives no dates: only the songs that have none yet. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun setIfAbsent(rows: List<SongAddedEntity>)
}

object SongAdded {
    /** The statements that carry a song's date to its new id, over any date the new id has. */
    fun move(db: SupportSQLiteDatabase, old: String, new: String) {
        db.execSQL("DELETE FROM song_added WHERE songId = ? AND EXISTS(SELECT 1 FROM song_added WHERE songId = ?)", arrayOf(new, old))
        db.execSQL("UPDATE song_added SET songId = ? WHERE songId = ?", arrayOf(new, old))
    }

    /** A server's ISO date ("2026-11-02T18:04:05.123Z", an offset, or no zone at all) as millis. */
    fun parseServerDate(text: String?): Long? {
        val t = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { java.time.OffsetDateTime.parse(t).toInstant().toEpochMilli() }
            .recoverCatching { java.time.LocalDateTime.parse(t).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }
            .getOrNull()
            ?.takeIf { it > 0 }
    }
}
