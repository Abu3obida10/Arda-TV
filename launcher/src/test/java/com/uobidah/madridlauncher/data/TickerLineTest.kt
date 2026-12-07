package com.uobidah.madridlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The three cases the ticker lane measured against real posts: a window smaller
 * than one segment, an empty window, and a window past the cap.
 */
class TickerLineTest {

    private fun feed(n: Int) = (1..n).map { "خبر $it" }

    @Test
    fun anEmptyWindowDrawsNothing() {
        assertEquals(0, TickerLine.segmentCount(0))
        assertEquals("", TickerLine.lineAt(123_456L, emptyList()))
    }

    @Test
    fun aWindowOfThreeIsOneSegmentAndEveryHeadlineIsOnIt() {
        val items = feed(3)
        assertEquals(1, TickerLine.segmentCount(3))
        assertEquals(0, TickerLine.segmentIndexAt(9_999_999L, 3))
        val line = TickerLine.lineAt(0L, items)
        items.forEach { assertTrue("$it fell off the strip", line.contains(it)) }
    }

    @Test
    fun aWindowOfOneHundredTwentyReachesEveryHeadline() {
        val items = feed(120)
        assertEquals(12, TickerLine.segmentCount(120))
        val seen = HashSet<String>()
        for (step in 0 until 12) {
            val at = step * TickerLine.SEGMENT_MS
            val line = TickerLine.lineAt(at, items)
            val index = TickerLine.segmentIndexAt(at, items.size)
            assertEquals("segment $step is not the one the clock asks for", step, index)
            items.subList(step * 10, step * 10 + 10).forEach { assertTrue("$it missing from segment $step", line.contains(it)) }
            seen.addAll(TickerLine.segmentAt(at, items))
        }
        assertEquals("the strip never showed all 120 headlines", 120, seen.size)
    }

    @Test
    fun theSegmentIsClampedToTheListInHand() {
        // The window shrank after a refresh: the clock index must not point past the end.
        for (n in listOf(1, 6, 7, 19, 20, 21, 145)) {
            for (step in 0 until 30) {
                val at = step * TickerLine.SEGMENT_MS
                val segment = TickerLine.segmentAt(at, feed(n))
                assertTrue("empty segment for $n items at step $step", segment.isNotEmpty())
                assertTrue("segment longer than ten for $n items", segment.size <= 10)
                assertEquals("segment count for $n", (n + 9) / 10, TickerLine.segmentCount(n))
            }
        }
    }

    @Test
    fun theSegmentIsReadFromTheFreshListNotCached() {
        // Same instant, two different windows: the answer follows the list, not history.
        val big = TickerLine.segmentIndexAt(11 * TickerLine.SEGMENT_MS, 120)
        val small = TickerLine.segmentIndexAt(11 * TickerLine.SEGMENT_MS, 20)
        assertEquals(11, big)
        assertEquals(1, small)
    }
}
