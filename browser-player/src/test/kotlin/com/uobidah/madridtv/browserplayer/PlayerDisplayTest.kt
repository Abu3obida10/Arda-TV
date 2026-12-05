package com.uobidah.madridtv.browserplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The three display sizes are pure maths, so they are checked here without a screen. */
class PlayerDisplayTest {

    @Test fun fullIsTheWholeScreen() {
        assertEquals(listOf(0, 0, 2560, 1183), PlayerDisplay.rect(PlayerDisplay.FULL, 2560, 1183, 79, 631, 355).toList())
    }

    @Test fun theWindowKeepsSixteenByNineAndSitsBottomLeft() {
        val r = PlayerDisplay.rect(PlayerDisplay.WINDOW, 2560, 1183, 79, 631, 355)
        assertEquals(79, r[0])
        val w = r[2] - r[0]
        val h = r[3] - r[1]
        assertEquals("16:9", w.toFloat() / h, 16f / 9f, 0.02f)
        assertEquals("bottom edge is one margin up", 1183 - 79, r[3])
        assertTrue("inside the screen", r[2] <= 2560)
    }

    @Test fun theTileIsThreeEightyFourByTwoSixteenInTheCorner() {
        val r = PlayerDisplay.rect(PlayerDisplay.TILE, 2560, 1183, 79, 631, 355)
        assertEquals(79, r[0])
        assertEquals(631, r[2] - r[0])
        assertEquals(355, r[3] - r[1])
        assertEquals(1183 - 79, r[3])
    }

    @Test fun theCycleWalksFullWindowTileAndBack() {
        assertEquals(PlayerDisplay.WINDOW, PlayerDisplay.FULL.next())
        assertEquals(PlayerDisplay.TILE, PlayerDisplay.WINDOW.next())
        assertEquals(PlayerDisplay.FULL, PlayerDisplay.TILE.next())
    }

    /** His TV is 2560x1183; the smaller sizes must fit inside it with their margins, not hang off an edge. */
    @Test fun theSmallSizesStayInsideHisWindow() {
        for (d in listOf(PlayerDisplay.WINDOW, PlayerDisplay.TILE)) {
            for ((w, h) in listOf(2560 to 1183, 1920 to 1080, 1280 to 720)) {
                val r = PlayerDisplay.rect(d, w, h, 79, 631, 355)
                assertTrue("$d at ${w}x$h left ${r[0]}", r[0] >= 0)
                assertTrue("$d at ${w}x$h top ${r[1]}", r[1] >= 0)
                assertTrue("$d at ${w}x$h right ${r[2]}", r[2] <= w)
                assertTrue("$d at ${w}x$h bottom ${r[3]}", r[3] <= h)
                assertTrue("$d at ${w}x$h has no area", r[2] > r[0] && r[3] > r[1])
            }
        }
    }
}
