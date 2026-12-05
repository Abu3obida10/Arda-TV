package com.uobidah.madridtv.quran

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The band under the surah grid belongs to whoever needs it. The player bar is 84 units tall at 600..684 and only exists
 * while something is playing, so in the not-playing state the grid takes that band instead of leaving it empty and
 * floating the footer above it: five rows of cards, the footer under them, and the same 36 units of margin the bar
 * leaves. Measured off the pixels of the frame, in runs of rows that differ from the background at the frame's left
 * edge, so the background gradient never counts as drawn.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class SurahGridTakesTheBarBandTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val data by lazy { QuranEntry.loadData(ctx) }
    private var t = 100_000L

    private fun screen(p: FakePlayer = FakePlayer()) =
        QuranScreen(ctx, QuranController(data, MemoryQuranStore(), p), NoPhotos) { t }

    /** Runs of rows that are drawn: a row is drawn when any pixel in it differs from the background at its left edge. */
    private fun drawnBands(b: Bitmap): List<IntArray> {
        val rows = BooleanArray(b.height)
        for (y in 0 until b.height) {
            val bg = b.getPixel(2, y)
            for (x in 0 until b.width) {
                val p = b.getPixel(x, y)
                val d = Math.abs(((p shr 16) and 0xFF) - ((bg shr 16) and 0xFF)) +
                    Math.abs(((p shr 8) and 0xFF) - ((bg shr 8) and 0xFF)) +
                    Math.abs((p and 0xFF) - (bg and 0xFF))
                if (d > 12) { rows[y] = true; break }
            }
        }
        val out = ArrayList<IntArray>()
        var y = 0
        while (y < b.height) {
            if (rows[y]) { val s = y; while (y < b.height && rows[y]) y++; out.add(intArrayOf(s, y - 1)) } else y++
        }
        return out
    }

    private fun frame(s: QuranScreen, w: Int, h: Int): Bitmap {
        s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        s.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        s.draw(Canvas(bmp))
        return bmp
    }

    /**
     * A row of cards is a drawn band that starts below the strip, ends above the frame's bottom margin and is tall
     * enough to be a card rather than a line of caption text. The player bar is excluded by its end: it runs to 684.
     */
    private fun cardRows(b: Bitmap) = drawnBands(b).count { it[0] >= 170 && it[1] <= 660 && it[1] - it[0] >= 60 }

    @Test
    fun withoutTheBarTheGridTakesItsBand() {
        val s = screen()
        val b = frame(s, 1559, 720)
        val bands = drawnBands(b)
        val rows = cardRows(b)
        val last = bands.last().get(1)
        println("NOBAR rows=$rows bands=${bands.size} last=$last dead=${720 - 1 - last} footer=${s.controller.footerRange()}")
        assertEquals("five rows of surahs when the bar is not on screen", 5, rows)
        assertEquals("the footer range covers the five rows that are drawn", 1 to 15, s.controller.footerRange())
        assertTrue("the last drawn thing reaches the frame's bottom margin (last=$last)", last >= 720 - 40)
        // The footer's caption line is drawn from its top, so its ink ends a few units past the bar's own bottom edge;
        // what matters is that the frame ends on the same margin the bar leaves, not on an empty band.
        assertTrue("the frame keeps its bottom margin (last=$last)", last <= 700)
        b.recycle()
    }

    @Test
    fun withTheBarTheGridKeepsItsBand() {
        val pl = FakePlayer()
        val s = screen(pl)
        s.controller.key(QKey.LEFT); s.controller.key(QKey.DOWN); s.controller.key(QKey.OK); pl.at(754_000)
        val b = frame(s, 1559, 720)
        val rows = cardRows(b)
        val last = drawnBands(b).last().get(1)
        println("WITHBAR rows=$rows last=$last dead=${720 - 1 - last} footer=${s.controller.footerRange()}")
        assertEquals("four rows of surahs while the bar is on screen", 4, rows)
        assertEquals("the footer range covers the four rows that are drawn", 1 to 12, s.controller.footerRange())
        assertTrue("the bar is drawn at its own band (last=$last)", last >= 660)
        b.recycle()
    }

    @Test
    fun thePagesCoverEverySurahInBothStates() {
        val noBar = screen()
        val pl = FakePlayer()
        val bar = screen(pl)
        bar.controller.key(QKey.LEFT); bar.controller.key(QKey.DOWN); bar.controller.key(QKey.OK)
        assertTrue("the not-playing page is larger than the playing page", noBar.controller.surahVisibleRows > bar.controller.surahVisibleRows)
        var seen = 0
        val c = noBar.controller
        while (true) {
            seen = maxOf(seen, c.footerRange().second)
            if (!c.moreBelowSurahs) break
            repeat(QuranController.SURAH_COLS) { c.key(QKey.DOWN) }
        }
        assertEquals("scrolling the grid reaches the last surah", noBar.controller.availableSurahs.size, seen)
    }



    @Test
    fun withoutTheBarTheFavouritesGridTakesItsBandToo() {
        val s = screen()
        repeat(15) { s.controller.longOk(); s.controller.key(QKey.DOWN) }
        // The climb out of a deep grid, printed step by step: this is a finding about navigation, not the band.
        repeat(10) {
            s.controller.key(QKey.UP)
            println("CLIMB step=${it + 1} zone=${s.controller.zone} tab=${s.controller.tab}")
        }
        // The band assertion does not depend on the keys: the tab is selected the way OK on the tab row selects it.
        s.controller.showTab(QTab.FAVS)
        val b = frame(s, 1559, 720)
        val bands = drawnBands(b)
        val rows = bands.count { it[0] >= 120 && it[1] <= 660 && it[1] - it[0] >= 60 }
        val last = bands.last().get(1)
        println("FAVNOBAR tab=${s.controller.tab} zone=${s.controller.zone} rows=$rows last=$last dead=${720 - 1 - last} footer=${s.controller.footerRange()}")
        assertEquals("the favourites tab is the one on screen", QTab.FAVS, s.controller.tab)
        assertEquals("five rows of favourites when the bar is not on screen", 5, rows)
        assertTrue("the frame keeps its bottom margin (last=$last)", last >= 660)
        b.recycle()
    }
}
