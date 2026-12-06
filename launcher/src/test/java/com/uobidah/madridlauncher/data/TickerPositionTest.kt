package com.uobidah.madridlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The ticker moves on its own clock: coming back to the screen shows the
 * headline whose time it is, not the one that was left on screen.
 */
class TickerPositionTest {

    private val feed = (1..12).map { "خبر $it" }
    private val position = TickerPosition(anchorMs = 0L)

    @Test
    fun positionDependsOnTimeOnly() {
        // Opened at 0 and left open until 45s, or opened fresh at 45s: same headline.
        val stayedOpen = (0L..45_000L step 10_000L).map { position.indexAt(it, feed.size) }.last()
        val cameBack = TickerPosition(anchorMs = 0L).indexAt(45_000, feed.size)
        assertEquals("same clock gives the same headline", stayedOpen, cameBack)
        assertEquals("45s is four steps in", 4, cameBack)
        assertEquals("خبر 5", feed[cameBack])
    }

    @Test
    fun comingBackIsAheadNotFrozen() {
        val before = position.indexAt(0, feed.size)          // خبر 1
        val after = position.indexAt(90_000, feed.size)      // ninety seconds later
        assertNotEquals("not the same headline as when he left", before, after)
        assertTrue("moved forward", after > before)
        assertEquals("nine steps in", 9, after)
        assertEquals("خبر 10", feed[after])
        assertEquals(11, position.indexAt(110_000, feed.size))
        assertEquals("a full cycle wraps to the first", 0, position.indexAt(120_000, feed.size))
    }

    @Test
    fun newHeadlinesDoNotRewindIt() {
        val atFiftySeconds = position.indexAt(50_000, 12)
        val afterRefreshWith11 = position.indexAt(50_000, 11)
        assertEquals("same time, same step", 5, atFiftySeconds)
        assertEquals("a shorter list at the same instant stays on step five, not the first", 5, afterRefreshWith11)
        assertTrue("a longer list does not jump to the first either", position.indexAt(50_000, 40) != 0)
    }

    @Test
    fun emptyFeedParksAtZero() {
        assertEquals(0, position.indexAt(95_000, 0))
    }

    @Test
    fun oneHeadlineNeverMoves() {
        assertEquals(0, position.indexAt(0, 1))
        assertEquals(0, position.indexAt(500_000, 1))
    }
}
