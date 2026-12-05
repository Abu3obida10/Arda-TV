package com.uobidah.madridtv.quran

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The remote is the whole interface, so every direction out of the surah grid has to land somewhere real. DOWN was proven
 * with real key events in the app test; UP was never exercised by anything, which is the state that ships and then fails on
 * his television. These drive the controller with the same keys the view forwards.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class QuranDpadNavTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val data by lazy { QuranEntry.loadData(ctx) }

    @Test
    fun upFromTheGridReachesTheStripThenTheTabs() {
        val c = QuranController(data, MemoryQuranStore(), FakePlayer())
        assertEquals("the screen opens on the grid", QZone.GRID, c.zone)
        assertTrue("UP out of the grid was not handled", c.key(QKey.UP))
        assertEquals("UP from the grid does not reach the reciter strip", QZone.STRIP, c.zone)
        assertEquals("the strip opens on the reciter chip", 0, c.stripIndex)
        assertTrue("UP out of the strip was not handled", c.key(QKey.UP))
        assertEquals("UP from the strip does not reach the tab row", QZone.TABS, c.zone)
    }

    @Test
    fun theTabRowMovesAndComesBackDown() {
        val c = QuranController(data, MemoryQuranStore(), FakePlayer())
        repeat(2) { c.key(QKey.UP) }
        assertEquals(QZone.TABS, c.zone)
        val first = c.tab
        c.key(QKey.LEFT)   // RTL: left is the next tab
        assertTrue("LEFT on the tab row does not change the tab", c.tab != first)
        c.key(QKey.DOWN)
        assertTrue("DOWN from the tab row does not enter the screen below it",
            c.zone == QZone.STRIP || c.zone == QZone.GRID)
        repeat(4) { c.key(QKey.DOWN) }
        assertEquals("DOWN never reaches the grid from the tab row", QZone.GRID, c.zone)
    }

    @Test
    fun theStripChipsAreReachableAndTheReciterChipOpensTheReciters() {
        val c = QuranController(data, MemoryQuranStore(), FakePlayer())
        c.key(QKey.UP)
        assertEquals(QZone.STRIP, c.zone)
        if (c.hasMoshafChoice) {
            c.key(QKey.LEFT)
            assertEquals("LEFT on the strip does not reach the moshaf chip", 1, c.stripIndex)
            c.key(QKey.RIGHT)
            assertEquals("RIGHT on the strip does not come back to the reciter chip", 0, c.stripIndex)
        }
        c.key(QKey.OK)
        assertEquals("OK on the reciter chip does not open the reciters", QTab.RECITERS, c.tab)
        assertEquals(QZone.GRID, c.zone)
    }
}
