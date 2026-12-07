package com.uobidah.madridlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A single read is not evidence: two consecutive reads must agree. */
class FeedReaderTest {

    private fun reader(vararg bodies: String?): Pair<() -> String?, () -> Int> {
        var i = 0
        val fetch = { bodies.getOrNull(i).also { i++ } }
        return fetch to { i }
    }

    @Test
    fun twoAgreeingReadsAreUsed() {
        val (fetch, calls) = reader("A", "A")
        assertEquals("A", FeedReader.stable(fetch) { it })
        assertEquals("read twice", 2, calls())
    }

    @Test
    fun flappingFeedIsReadUntilItHoldsStill() {
        val (fetch, calls) = reader("stale", "fixed", "fixed")
        assertEquals("fixed", FeedReader.stable(fetch) { it })
        assertEquals(3, calls())
    }

    @Test
    fun lastKnownVersionIsShownWhenItNeverSettles() {
        val (fetch, calls) = reader("A", "B", "C", "D")
        assertEquals("D", FeedReader.stable(fetch) { it })
        assertEquals("capped", FeedReader.MAX_READS, calls())
    }

    @Test
    fun aFailedReadDoesNotThrowAwayTheGoodOne() {
        val (fetch, _) = reader(null, "A", "A")
        assertEquals("A", FeedReader.stable(fetch) { it })
    }

    @Test
    fun allReadsFailingYieldsNull() {
        val (fetch, _) = reader(null, null, null, null)
        assertNull(FeedReader.stable(fetch) { it })
    }
}
