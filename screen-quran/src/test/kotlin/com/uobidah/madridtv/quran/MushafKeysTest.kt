package com.uobidah.madridtv.quran

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The remote is the whole interface on his television, so every direction in the reader has to land somewhere real and
 * every edge has to stop instead of wrapping. These drive the controller with the same keys the view forwards.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class MushafKeysTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val data by lazy { QuranEntry.loadData(ctx) }

    private fun ctl(store: QuranStore = MemoryQuranStore()) = QuranController(data, store, FakePlayer())

    /** UP to the tab row, LEFT to the last tab, DOWN into the reader: the path a person walks, not a shortcut. */
    private fun toReader(c: QuranController) {
        repeat(2) { c.key(QKey.UP) }
        assertEquals("UP twice does not reach the tab row", QZone.TABS, c.zone)
        repeat(4) { c.key(QKey.LEFT) }
        assertEquals("LEFT does not reach the mushaf tab", QTab.MUSHAF, c.tab)
        c.key(QKey.DOWN)
        assertEquals("DOWN does not enter the reader", QZone.MUSHAF, c.zone)
    }

    /** The asset is in the APK and readable at runtime, not only from the source tree the JVM tests read. */
    @Test fun theBundledTextIsReadableFromTheApk() {
        val t = try { MushafLoader.load(ctx) } catch (e: QuranDataException) {
            throw AssertionError("${e.asset} is not readable: ${e.cause} (${e.cause?.javaClass?.name})", e.cause)
        }
        assertEquals(114, t.surahs.size)
        assertEquals(6236, t.verses)
        assertEquals(7, t.surah(1)!!.verses)
    }

    @Test fun everyDirectionMovesTheReader() {
        val c = ctl(); c.mushafPageCount = { 3 }; toReader(c)
        assertEquals(1, c.mushafSurah)
        assertTrue("DOWN was not handled", c.key(QKey.DOWN)); assertEquals(1, c.mushafPage)
        assertTrue("UP was not handled", c.key(QKey.UP)); assertEquals(0, c.mushafPage)
        assertTrue("LEFT was not handled", c.key(QKey.LEFT)); assertEquals("LEFT is not the next surah", 2, c.mushafSurah)
        assertEquals("a new surah opens on its first page", 0, c.mushafPage)
        assertTrue("RIGHT was not handled", c.key(QKey.RIGHT)); assertEquals("RIGHT is not the previous surah", 1, c.mushafSurah)
    }

    @Test fun downAtTheLastPageOpensTheNextSurah() {
        val c = ctl(); c.mushafPageCount = { 2 }; toReader(c)
        c.key(QKey.DOWN); assertEquals(1, c.mushafPage)
        assertTrue(c.key(QKey.DOWN))
        assertEquals("the end of a surah does not open the next one", 2, c.mushafSurah)
        assertEquals("the next surah does not open on its first page", 0, c.mushafPage)
    }

    @Test fun upAtTheFirstPageOpensThePreviousSurahsLastPage() {
        val c = ctl(); c.mushafPageCount = { 4 }; toReader(c)
        c.openMushaf(5, 0)
        assertEquals(5, c.mushafSurah)
        assertTrue("UP at the first page was not handled", c.key(QKey.UP))
        assertEquals("UP at the first page does not open the surah before", 4, c.mushafSurah)
        assertEquals("it does not land on that surah's last page", 3, c.mushafPage)
    }

    @Test fun theEndsOfTheQuranStopInsteadOfWrapping() {
        val c = ctl(); c.mushafPageCount = { 2 }; toReader(c)
        c.openMushaf(1, 0)
        assertFalse("RIGHT at الفاتحة wrapped past the first surah", c.key(QKey.RIGHT))
        assertEquals(1, c.mushafSurah)
        c.openMushaf(114, 1)
        assertFalse("DOWN at the last page of الناس wrapped past the last surah", c.key(QKey.DOWN))
        assertEquals(114, c.mushafSurah); assertEquals(1, c.mushafPage)
    }

    @Test fun upAtTheVeryBeginningReachesTheTabRow() {
        val c = ctl(); toReader(c)
        assertEquals(1, c.mushafSurah); assertEquals(0, c.mushafPage)
        assertTrue(c.key(QKey.UP))
        assertEquals("UP at the start of the Quran does not reach the tab row", QZone.TABS, c.zone)
    }

    @Test fun okOpensTheSurahListOnTheSurahBeingRead() {
        val c = ctl(); toReader(c)
        c.openMushaf(7, 0)
        assertTrue(c.key(QKey.OK))
        assertEquals(QTab.SURAHS, c.tab); assertEquals(QZone.GRID, c.zone)
        assertEquals("the list does not land on the surah being read", 7, c.availableSurahs[c.surahIndex].id)
    }

    @Test fun backLeavesTheReaderForTheSurahList() {
        val c = ctl(); toReader(c)
        assertTrue("BACK in the reader was not handled", c.back())
        assertEquals(QTab.SURAHS, c.tab)
    }

    /** Picking a surah in the grid and then opening the reader lands on that surah: the only quick way through 114 of them. */
    @Test fun theReaderOpensTheSurahTheGridHasHighlighted() {
        val c = ctl()
        repeat(2) { c.key(QKey.LEFT) }   // two cards along the surah grid, staying on its first row
        val highlighted = c.availableSurahs[c.surahIndex].id
        assertTrue(highlighted > 1)
        toReader(c)
        assertEquals("the reader opened surah ${c.mushafSurah}, not the highlighted $highlighted", highlighted, c.mushafSurah)
        assertEquals(0, c.mushafPage)
    }

    /** Coming back to the reader on the same surah keeps the page; only a different surah starts at its first page. */
    @Test fun thePageSurvivesATripThroughTheTabs() {
        val c = ctl(); c.mushafPageCount = { 6 }; toReader(c)
        c.openMushaf(2, 4)
        assertEquals(4, c.mushafPage)
        c.key(QKey.OK)                    // OK opens the surah list
        assertEquals(QTab.SURAHS, c.tab)
        repeat(2) { c.key(QKey.UP) }      // up to the strip, then to the tab row
        assertEquals(QZone.TABS, c.zone)
        repeat(4) { c.key(QKey.LEFT) }    // along the tab row to المصحف
        assertEquals(QTab.MUSHAF, c.tab)
        c.key(QKey.DOWN)
        assertEquals(QZone.MUSHAF, c.zone)
        assertEquals("the reader restarted instead of resuming", 4, c.mushafPage)
        assertEquals(2, c.mushafSurah)
    }

    @Test fun whereHeStoppedIsWhereHeComesBack() {
        val store = MemoryQuranStore()
        val c = ctl(store); c.mushafPageCount = { 5 }; toReader(c)
        c.openMushaf(3, 2)
        assertEquals(3, store.mushafSurah); assertEquals(2, store.mushafPage)
        val again = ctl(store); again.mushafPageCount = { 5 }
        assertEquals("the surah was not remembered", 3, again.mushafSurah)
        assertEquals("the page was not remembered", 2, again.mushafPage)
    }
}
