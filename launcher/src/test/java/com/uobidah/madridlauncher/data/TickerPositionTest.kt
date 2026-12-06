package com.uobidah.madridlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** The ticker must keep its place when the feed refreshes underneath it. */
class TickerPositionTest {

    private val feed = (1..12).map { "خبر $it" }

    @Before
    fun reset() = TickerPosition.reset()

    @Test
    fun refreshKeepsTheHeadlineOnScreen() {
        repeat(5) { TickerPosition.next(feed) }
        val sameFeedAgain = feed.toList()
        val idx = TickerPosition.afterRefresh(sameFeedAgain)
        assertEquals("stays on headline 6", 5, idx)
        assertEquals("خبر 6", sameFeedAgain[idx])
    }

    @Test
    fun droppedHeadlineMovesOnToTheNext() {
        repeat(5) { TickerPosition.next(feed) }               // showing خبر 6
        val withoutShown = feed.filterNot { it == "خبر 6" }    // 11 items, خبر 7 slides into slot 5
        val idx = TickerPosition.afterRefresh(withoutShown)
        assertEquals("lands on the next headline, not the first", 5, idx)
        assertEquals("خبر 7", withoutShown[idx])
    }

    @Test
    fun lastHeadlineDroppedWrapsForward() {
        repeat(11) { TickerPosition.next(feed) }              // showing خبر 12
        val withoutShown = feed.filterNot { it == "خبر 12" }   // 11 items
        val idx = TickerPosition.afterRefresh(withoutShown)
        assertEquals("wraps to the first item rather than rewinding the list", 0, idx)
    }

    @Test
    fun rotationStepsOneForwardAndWraps() {
        assertEquals(0, TickerPosition.afterRefresh(feed))
        assertEquals(1, TickerPosition.next(feed))
        assertEquals(11, { var i = 1; repeat(10) { i = TickerPosition.next(feed) }; i }())
        assertEquals(0, TickerPosition.next(feed))
    }

    @Test
    fun emptyFeedParksAtZero() {
        repeat(3) { TickerPosition.next(feed) }
        assertEquals(0, TickerPosition.afterRefresh(emptyList()))
        assertEquals(0, TickerPosition.current(emptyList()))
    }
}
