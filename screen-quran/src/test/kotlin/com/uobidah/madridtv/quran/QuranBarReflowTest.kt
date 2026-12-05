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
 * The bar's arrival takes a row away from the grid (surahVisibleRows drops 5 -> 4). If the grid is already scrolled to
 * its last row when playback starts, nothing re-clamps surahTop, so the focused surah's row is no longer among the rows
 * the screen draws: the card the person was looking at vanishes at the moment they press OK.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class QuranBarReflowTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val data by lazy { QuranEntry.loadData(ctx) }

    @Test
    fun startingPlaybackFromTheBottomKeepsTheFocusedSurahOnScreen() {
        val c = QuranController(data, MemoryQuranStore(), FakePlayer())
        repeat(40) { c.key(QKey.DOWN) }
        val last = c.availableSurahs.size - 1
        println("STATE after 40 downs: zone=" + c.zone + " tab=" + c.tab + " index=" + c.surahIndex + " last=" + last +
            " top=" + c.surahTop + " visible=" + c.surahVisibleRows + " rows=" + c.surahRows + " size=" + c.availableSurahs.size)
        assertEquals("the grid is on the last row of surahs", c.surahRows - 1, c.surahIndex / QuranController.SURAH_COLS)
        val row = c.surahIndex / QuranController.SURAH_COLS
        assertTrue("before playback the focused row is drawn (row $row top ${c.surahTop} rows ${c.surahVisibleRows})",
            row >= c.surahTop && row < c.surahTop + c.surahVisibleRows)
        c.playSurah(c.availableSurahs.last())
        val drawn = c.surahTop until minOf(c.surahTop + c.surahVisibleRows, c.surahRows)
        assertTrue("starting playback dropped the focused surah off the grid: row $row, drawn $drawn, " +
            "top ${c.surahTop}, visible ${c.surahVisibleRows}, rows ${c.surahRows}", row in drawn)
    }

    /** The other direction: playback stops, the bar goes, the grid grows a row, and the focused card must still be drawn. */
    @Test
    fun whenPlaybackStopsTheGridGetsItsRowBackAndKeepsTheFocusedCardDrawn() {
        val pl = FakePlayer()
        val c = QuranController(data, MemoryQuranStore(), pl)
        repeat(40) { c.key(QKey.DOWN) }
        c.playSurah(c.availableSurahs.last())
        val row = c.surahIndex / QuranController.SURAH_COLS
        assertTrue("with the bar the focused row is drawn", row in c.surahTop until c.surahTop + c.surahVisibleRows)
        pl.stop()
        assertEquals("the bar is gone, so the grid shows five rows again", QuranController.SURAH_ROWS + 1, c.surahVisibleRows)
        assertTrue("after the bar left, the focused row is no longer drawn: row " + row + ", top " + c.surahTop,
            row in c.surahTop until c.surahTop + c.surahVisibleRows)
        assertEquals("the page still reaches the last surah", c.availableSurahs.size, c.footerRange().second)
    }
}
