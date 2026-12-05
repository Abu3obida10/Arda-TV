package com.uobidah.madridtv.designkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The dock's two rules, asserted at every width and every count he can reach. The defect this file exists for is a row
 * that fitted its band at five apps and drew outside it at eight: the count has to be settled by the band, not by a
 * number someone picked when the dock only ever held five.
 */
class DockWindowTest {

    /** The bands the home actually hands the dock, in design units: 1280 wide, his 1558 window, and 2560. */
    private val real = listOf(1216f, 1494f, 2496f)

    /** The same, sampled: the home's band is the design width less 64, and the design width follows the window's aspect. */
    private val bands = real + (640..2560 step 64).map { it - 64f } + (260..600 step 20).map { it.toFloat() }

    private val counts = (0..20).toList()
    private val floor = 160f
    private val ceiling = 300f
    private val allW = 158f
    private val gap = 12f

    /** What the row draws, in band units: the all-apps tile and every drawn tile with the gap after it. */
    private fun drawn(win: DockWindow) = allW + win.visible * (win.tileW + gap)

    @Test
    fun aDockNeverDrawsPastItsBand() {
        for (band in bands) for (count in counts) {
            val win = DockWindow.fit(band, allW, gap, floor, ceiling, count)
            assertTrue(
                "band $band, $count apps: the row draws ${drawn(win)} of $band",
                drawn(win) <= band + 0.001f
            )
        }
    }

    @Test
    fun aTileNeverGoesUnderTheFloorOrOverTheCeiling() {
        for (band in bands) for (count in counts) {
            val win = DockWindow.fit(band, allW, gap, floor, ceiling, count)
            assertTrue("band $band, $count apps: tile ${win.tileW}", win.tileW <= ceiling + 0.001f)
            // The floor holds on every band that can pay for it. A band narrower than allW + floor + gap cannot, and
            // there the floor yields to the band rather than the tile crossing the edge - so the width it may not exceed
            // is the room it has, not the floor.
            if (band - allW - gap >= floor) {
                assertTrue("band $band, $count apps: tile ${win.tileW} is under the floor", win.tileW >= floor - 0.001f)
            } else {
                assertTrue(
                    "band $band, $count apps: tile ${win.tileW} is wider than the ${band - allW - gap} it has",
                    win.tileW <= band - allW - gap + 0.001f
                )
            }
        }
    }

    @Test
    fun aShortListIsDrawnWholeAndALongOneScrolls() {
        for (band in bands) for (count in counts) {
            val win = DockWindow.fit(band, allW, gap, floor, ceiling, count)
            if (win.scrolls) {
                assertTrue("band $band, $count apps: a scrolling window is not empty", win.visible > 0)
                assertTrue("band $band, $count apps: draws ${win.visible} of $count", win.visible < count)
            } else {
                assertEquals("band $band, $count apps: nothing is hidden", count, win.visible)
            }
        }
    }

    @Test
    fun everyTileCanBeReachedByMovingTheWindow() {
        for (band in real + listOf(576f, 960f, 1920f)) for (count in counts) {
            var win = DockWindow.fit(band, allW, gap, floor, ceiling, count)
            val seen = HashSet<Int>()
            fun record() { for (i in 0 until count) if (win.holds(i)) seen.add(i) }
            record()
            // Walk left: press left on the leftmost drawn tile until the list ends.
            var guard = 0
            while (win.last < count - 1 && guard++ < 200) {
                val next = win.reveal(win.last + 1)
                assertTrue("band $band, $count apps: the window stopped at ${win.first}", next.first > win.first)
                win = next
                record()
            }
            if (count > 0) assertEquals("band $band, $count apps: the walk left ends on the last app", count - 1, win.last)
            // Walk back right: everything seen on the way in has to be seen again on the way out.
            while (win.first > 0 && guard++ < 400) {
                val next = win.reveal(win.first - 1)
                assertTrue("band $band, $count apps: the window stopped back at ${win.first}", next.first < win.first)
                win = next
                record()
            }
            assertEquals("band $band, $count apps: the walk right ends on the first app", 0, win.first)
            assertEquals("band $band, $count apps: every app is reachable", count, seen.size)
        }
    }

    @Test
    fun theWindowStopsAtBothEndsOfTheList() {
        for (band in bands) for (count in counts) {
            val win = DockWindow.fit(band, allW, gap, floor, ceiling, count)
            assertEquals("band $band, $count apps: reveal below the list", 0, win.reveal(-5).first)
            assertEquals(
                "band $band, $count apps: reveal past the list",
                (count - win.visible).coerceAtLeast(0), win.reveal(count + 5).first
            )
        }
    }

    /**
     * A band too narrow to hold one tile at the floor: the floor gives way to the band. This is the shape the sweep used
     * to start above - it began at 576 - and a 260-unit band drew a 160 tile 70 units outside itself because of it.
     */
    @Test
    fun aBandTooNarrowForTheFloorStillDrawsInsideItself() {
        for (band in (260..576 step 4).map { it.toFloat() }) for (count in counts) {
            val win = DockWindow.fit(band, allW, gap, floor, ceiling, count)
            assertTrue(
                "band $band, $count apps: the row draws ${drawn(win)} of $band",
                drawn(win) <= band + 0.001f
            )
            if (win.visible > 0) {
                assertTrue("band $band: a tile of ${win.tileW}", win.tileW > 0f)
                assertTrue(
                    "band $band: a tile of ${win.tileW} in ${band - allW - gap} of room",
                    win.tileW <= band - allW - gap + 0.001f
                )
            }
        }
    }

    @Test
    fun theEightAndFourteenAppCasesHeReportedFitTheirBand() {
        // 1280: band 1216, room 1058, so six tiles at 164.3 and the rest scrolls.
        val eight = DockWindow.fit(1216f, allW, gap, floor, ceiling, 8)
        assertEquals(6, eight.visible)
        assertTrue(eight.scrolls)
        assertEquals(1216f, drawn(eight), 0.01f)
        // 1558: band 1494, room 1336, so seven tiles at 178.9 and the rest scrolls.
        val fourteen = DockWindow.fit(1494f, allW, gap, floor, ceiling, 14)
        assertEquals(7, fourteen.visible)
        assertTrue(fourteen.scrolls)
        assertEquals(1494f, drawn(fourteen), 0.01f)
        // Five apps still fill the band whole, as they did before any of this.
        val five = DockWindow.fit(1494f, allW, gap, floor, ceiling, 5)
        assertFalse(five.scrolls)
        assertEquals(5, five.visible)
        assertEquals(1494f, drawn(five), 0.01f)
        // The walk over the eight: two steps to the last app, and the window never leaves the band on the way.
        var win = eight
        while (win.last < 7) win = win.reveal(win.last + 1)
        assertEquals(7, win.last)
        assertEquals(2, win.first)
        assertTrue(drawn(win) <= 1216f + 0.001f)
    }
}
