package com.wanderwildwood.jimeikin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentKeepTest {

    private val kept = SubsonicDownloader.SOURCE_TYPE
    private val streamed = SubsonicSync.SOURCE_TYPE

    /** Songs s1..sN, s1 played longest ago. */
    private fun ledger(n: Int) = (1..n).associate { "SUBSONIC:s$it" to 1_000L * it }

    @Test
    fun `a streamed song played through is kept`() {
        assertEquals(RecentKeep.Step.KEEP, RecentKeep.onPlayed(streamed, inLedger = false, underway = false))
        // Kept by the rule before, then taken off by hand, and played again: kept again.
        assertEquals(RecentKeep.Step.KEEP, RecentKeep.onPlayed(streamed, inLedger = true, underway = false))
    }

    @Test
    fun `a song on the phone for another reason never enters the ledger`() {
        assertEquals(RecentKeep.Step.NOTHING, RecentKeep.onPlayed(kept, inLedger = false, underway = false))
        assertEquals(RecentKeep.Step.NOTHING, RecentKeep.onPlayed("LOCAL_FILE", inLedger = false, underway = false))
        assertEquals(RecentKeep.Step.NOTHING, RecentKeep.onPlayed("ONLINE_SEARCH_DOWNLOAD", inLedger = false, underway = false))
        assertEquals(RecentKeep.Step.NOTHING, RecentKeep.onPlayed(null, inLedger = false, underway = false))
        // Already waiting for a favorite or a playlist: theirs, not this rule's.
        assertEquals(RecentKeep.Step.NOTHING, RecentKeep.onPlayed(streamed, inLedger = false, underway = true))
    }

    @Test
    fun `a song the rule kept only has its time moved`() {
        assertEquals(RecentKeep.Step.TOUCH, RecentKeep.onPlayed(kept, inLedger = true, underway = false))
        assertEquals(RecentKeep.Step.TOUCH, RecentKeep.onPlayed(streamed, inLedger = true, underway = true))
    }

    @Test
    fun `past the number, the least recently played go`() {
        val remove = RecentKeep.toRemove(ledger(28), 25) { false }
        assertEquals(listOf("SUBSONIC:s3", "SUBSONIC:s2", "SUBSONIC:s1"), remove)
    }

    @Test
    fun `at or under the number, nothing goes`() {
        assertTrue(RecentKeep.toRemove(ledger(25), 25) { false }.isEmpty())
        assertTrue(RecentKeep.toRemove(emptyMap(), 25) { false }.isEmpty())
    }

    @Test
    fun `a song kept for another reason is never removed and not counted`() {
        val protected = setOf("SUBSONIC:s1", "SUBSONIC:s3")
        val remove = RecentKeep.toRemove(ledger(28), 25) { it in protected }
        // 26 not protected, so the one oldest of those goes, and neither protected one.
        assertEquals(listOf("SUBSONIC:s2"), remove)
    }

    @Test
    fun `lowering the number trims down to it`() {
        val remove = RecentKeep.toRemove(ledger(60), 50) { false }
        assertEquals((1..10).map { "SUBSONIC:s$it" }.reversed(), remove)
    }

    @Test
    fun `playing a song again moves it to the front`() {
        val played = ledger(26) + ("SUBSONIC:s1" to 99_000L)
        assertEquals(listOf("SUBSONIC:s2"), RecentKeep.toRemove(played, 25) { false })
    }

    @Test
    fun `entries with nothing of the rule's on the phone are stale, not deleted`() {
        val ledger = mapOf("SUBSONIC:a" to 1L, "SUBSONIC:b" to 2L, "SUBSONIC:c" to 3L, "SUBSONIC:d" to 4L)
        val types = mapOf("SUBSONIC:a" to kept, "SUBSONIC:b" to streamed, "SUBSONIC:c" to streamed)
        // b: removed by hand or its download failed; c: still downloading; d: gone from the library.
        val stale = RecentKeep.stale(ledger, { types[it] }, underway = setOf("SUBSONIC:c"))
        assertEquals(setOf("SUBSONIC:b", "SUBSONIC:d"), stale)
    }

    @Test
    fun `the ledger survives being written and read back`() {
        val ledger = mapOf("SUBSONIC:s1" to 1_733_000_000_000L, "SUBSONIC:al-2:odd" to 5L)
        assertEquals(ledger, RecentKeep.decode(RecentKeep.encode(ledger)))
        assertTrue(RecentKeep.decode(null).isEmpty())
        assertTrue(RecentKeep.decode("not json").isEmpty())
    }

    @Test
    fun `the number steps through the choices and round`() {
        assertEquals(100, RecentKeep.nextCount(50))
        assertEquals(25, RecentKeep.nextCount(200))
        assertEquals(25, RecentKeep.nextCount(7))
    }
}
