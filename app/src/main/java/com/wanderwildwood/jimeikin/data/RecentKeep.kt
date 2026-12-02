package com.wanderwildwood.jimeikin.data

import org.json.JSONObject

/**
 * "Keep recently played songs" (issue #13), worked out apart from the player, the queue and
 * the files so it can be tested.
 *
 * A server song played to its end is kept on the phone, and written in a ledger with the time
 * it was last played. The ledger holds only songs this rule kept itself: a song already on the
 * phone for any other reason never goes in, and one downloaded by hand afterwards comes out.
 * It is the only rule that deletes, and it deletes only from its own ledger, and of those
 * never one another reason keeps too.
 */
object RecentKeep {

    /** The numbers to choose from, a tap stepping to the next. */
    val COUNTS = listOf(25, 50, 100, 200)

    const val DEFAULT_COUNT = 50

    fun nextCount(count: Int): Int = COUNTS[(COUNTS.indexOf(count) + 1).mod(COUNTS.size)]

    /** What a song played to its end asks of the rule. */
    enum class Step {
        /** A song streamed from the server: download it, and write it in the ledger. */
        KEEP,

        /** Already kept by this rule: only its time moves. */
        TOUCH,

        /** Not a server song, or on the phone (or on its way) for another reason. */
        NOTHING,
    }

    /**
     * @param sourceType the song's row as the library holds it now, or null for no row.
     * @param inLedger whether this rule kept it.
     * @param underway whether it is already waiting or downloading.
     */
    fun onPlayed(sourceType: String?, inLedger: Boolean, underway: Boolean): Step = when (sourceType) {
        SubsonicDownloader.SOURCE_TYPE -> if (inLedger) Step.TOUCH else Step.NOTHING
        SubsonicSync.SOURCE_TYPE -> when {
            underway -> if (inLedger) Step.TOUCH else Step.NOTHING
            else -> Step.KEEP
        }
        else -> Step.NOTHING
    }

    /**
     * Entries that no longer stand for a song this rule has on the phone: the row is gone, the
     * download failed, or it was taken off the phone by hand. They come out of the ledger and
     * are never deleted, since there is nothing of the rule's to delete.
     */
    fun stale(ledger: Map<String, Long>, sourceTypeOf: (String) -> String?, underway: Set<String>): Set<String> =
        ledger.keys.filterTo(HashSet()) { id ->
            id !in underway && sourceTypeOf(id) != SubsonicDownloader.SOURCE_TYPE
        }

    /**
     * Which of the rule's own songs come off the phone: past the [limit] most recently played.
     * A song [isProtected] says another reason keeps (a favorite, a server playlist with that
     * rule on, the playing queue) is left on the phone and not counted.
     */
    fun toRemove(ledger: Map<String, Long>, limit: Int, isProtected: (String) -> Boolean): List<String> =
        ledger.entries
            .filterNot { isProtected(it.key) }
            .sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
            .drop(limit.coerceAtLeast(0))
            .map { it.key }

    fun encode(ledger: Map<String, Long>): String = JSONObject().apply { ledger.forEach { (id, at) -> put(id, at) } }.toString()

    /** What was written, or nothing for nothing or for anything unreadable. */
    fun decode(text: String?): Map<String, Long> {
        if (text.isNullOrBlank()) return emptyMap()
        return runCatching {
            val o = JSONObject(text)
            val out = HashMap<String, Long>()
            o.keys().forEach { id -> o.optLong(id, -1L).takeIf { it >= 0 }?.let { out[id] = it } }
            out
        }.getOrDefault(emptyMap())
    }
}
