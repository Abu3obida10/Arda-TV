package com.uobidah.madridtv.quran

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Stage
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Harness renders of the reader, not screenshots of a TV. Every image carries a footer saying so.
 *
 * Two things here that a picture alone cannot prove: every line of a surah lands on exactly one page, so no verse is
 * dropped because it did not fit; and the focus frame is really drawn on the panel, thicker than the idle border, while
 * the reader holds the focus. Both are measured on the layout the screen built and on the pixels it drew.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class QuranMushafRenderTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val outDir = File(System.getProperty("am.renderDir") ?: "build/quran-renders").apply { mkdirs() }
    private val data by lazy { QuranEntry.loadData(ctx) }

    private fun screen() = QuranScreen(ctx, QuranController(data, MemoryQuranStore(), FakePlayer()), NoPhotos) { 100_000L }

    private fun reader(surah: Int, page: Int = 0): QuranScreen {
        val s = screen()
        s.controller.showTab(QTab.MUSHAF)
        assertEquals("showTab did not land in the reader", QZone.MUSHAF, s.controller.zone)
        s.controller.openMushaf(surah, page)
        return s
    }

    /** Measures and draws without saving, so a state can be set up from what the screen actually measured. */
    private fun warm(s: QuranScreen, w: Int = 1280, h: Int = 720) {
        s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        s.layout(0, 0, w, h)
        s.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
    }

    private fun draw(s: QuranScreen, w: Int, h: Int, name: String): Bitmap {
        s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        s.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        s.draw(Canvas(bmp))
        for (d in s.drawn) {
            assertTrue("$name: '${d.text.take(40)}' took ${d.fit.lines} lines in a box of ${d.boxW}", d.fit.lines <= d.maxLines)
            assertTrue("$name: '${d.text.take(40)}' at ${d.sp} is under the kit floor", d.sp >= QuranText.FLOOR_SP)
        }
        stamp(bmp)
        File(outDir, "quran_${name}_${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun stamp(b: Bitmap) {
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8C99AA.toInt(); textSize = 13f }
        c.drawText("harness render · fixture data · not a device screenshot", 12f, b.height - 8f, p)
    }

    private fun colours(b: Bitmap): Int {
        val set = HashSet<Int>()
        for (y in 0 until b.height step 7) for (x in 0 until b.width step 7) set.add(b.getPixel(x, y))
        return set.size
    }

    private fun states(): List<Pair<String, QuranScreen>> {
        val out = ArrayList<Pair<String, QuranScreen>>()
        out += "reader_al_fatiha" to reader(1)
        out += "reader_al_baqara_page_3" to reader(2, 2)
        out += "reader_al_kahf" to reader(18)
        out += "reader_an_nas" to reader(114)
        // the last page of a long surah: the frame must not be a half-empty page
        val last = reader(2); warm(last)
        last.controller.openMushaf(2, last.readerPages - 1)
        out += "reader_al_baqara_last_page" to last
        // with the player bar on screen the panel gives the bar's band back to it
        val bar = screen()
        bar.controller.playSurah(bar.controller.availableSurahs.first())
        bar.controller.showTab(QTab.MUSHAF)
        bar.controller.openMushaf(18, 0)
        assertTrue("the bar is not on screen in this state", bar.controller.barPresent)
        out += "reader_with_bar" to bar
        // the panel without the focus ring, for the frame comparison
        val un = reader(1); un.controller.key(QKey.UP)
        assertEquals(QZone.TABS, un.controller.zone)
        out += "reader_unfocused" to un
        return out
    }

    @Test fun everyReaderStateRendersAtEverySize() {
        for ((n, s) in states()) for ((w, h) in listOf(1280 to 720, 1559 to 720, 2560 to 1183)) {
            val b = draw(s, w, h, n)
            assertTrue("$n at ${w}x$h has ${colours(b)} colours", colours(b) > 60)
            val texts = s.drawn.map { it.text }
            assertTrue("$n: no surah name on the frame: $texts", texts.any { it.startsWith("سورة ") })
            assertTrue("$n: no page counter on the frame: $texts", texts.any { it.startsWith("صفحة ") })
            assertTrue("$n: the reading text is not on the frame", s.readerLineCount > 0)
            b.recycle()
        }
    }

    /** Every line of the surah is on exactly one page: pages are whole lines, and the last page is never empty. */
    @Test fun noLineOfASurahIsDroppedBetweenPages() {
        for (surah in listOf(1, 2, 9, 18, 112, 114)) for ((w, h) in listOf(1280 to 720, 1559 to 720, 2560 to 1183)) {
            val s = reader(surah)
            draw(s, w, h, "coverage_$surah")
            val lines = s.readerLineCount
            val starts = s.readerPageStarts
            val pages = s.readerPages
            val box = s.readerBoxHeight
            assertTrue("surah $surah at ${w}x$h has no lines", lines > 0)
            assertEquals("the pages do not start at the first line", 0, starts.first())
            assertEquals("the page count and the page starts disagree", starts.size, pages)
            for (i in 1 until starts.size) assertTrue("page $i starts at line ${starts[i]}, not after ${starts[i - 1]}", starts[i] > starts[i - 1])
            assertTrue("the last page starts past the last line (${starts.last()} of $lines)", starts.last() < lines)
            for (p in 0 until pages) {
                val next = if (p + 1 < pages) starts[p + 1] else lines
                val used = s.readerLineBottom(next - 1) - s.readerLineTop(starts[p])
                assertTrue("page $p holds ${next - starts[p]} lines and is $used tall in a box of $box", used <= box)
                if (p + 1 < pages) {
                    val withOneMore = s.readerLineBottom(next) - s.readerLineTop(starts[p])
                    assertTrue("page $p stops after ${next - starts[p]} lines although one more would still fit ($withOneMore of $box)",
                        withOneMore > box)
                }
            }
            println("READER surah=$surah ${w}x$h lines=$lines pages=$pages box=$box")
        }
    }

    /** A verse longer than a page is split, not dropped: البقرة's longest verse runs over a page boundary. */
    @Test fun aVerseLongerThanAPageIsSplitAcrossPages() {
        val s = reader(2)
        draw(s, 1280, 720, "split")
        val surah = s.mushafSurah(2)!!
        val layout = s.readerLayout(2)!!
        val body = surah.oneText()
        val longest = surah.ayahs.maxBy { it.length }
        val from = body.indexOf(longest)
        val startLine = layout.getLineForOffset(from)
        val endLine = layout.getLineForOffset(from + longest.length)
        val startPage = s.readerPageOfLine(startLine)
        val endPage = s.readerPageOfLine(endLine)
        println("LONG-VERSE chars=${longest.length} lines=$startLine..$endLine pages=$startPage..$endPage")
        assertTrue("the longest verse of البقرة (${longest.length} chars) starts and ends on page $startPage, so it was not split",
            startPage != endPage)
    }

    /** The frame is thick and clear while the reader holds the focus, and it is drawn on the panel's own edge. */
    @Test fun theFocusFrameIsDrawnAndThickerThanTheIdleBorder() {
        val w = 2560; val h = 1183
        val focused = draw(reader(1), w, h, "frame_focused")
        val idle = draw(reader(1).also { it.controller.key(QKey.UP) }, w, h, "frame_idle")
        val u = h / Stage.H_DP
        val x = (Space.XL * u).toInt()
        // how much ink sits on the panel's left edge: the focus frame is several strokes wide, the idle border is one
        fun ink(b: Bitmap): Long {
            var total = 0L
            for (y in (140 * u).toInt() until (672 * u).toInt()) {
                val bg = b.getPixel(x + 24, y)
                for (dx in -8..8) {
                    val c = b.getPixel(x + dx, y)
                    val d = Math.abs(Color.red(c) - Color.red(bg)) + Math.abs(Color.green(c) - Color.green(bg)) + Math.abs(Color.blue(c) - Color.blue(bg))
                    if (d > 24) total += (d - 24)
                }
            }
            return total
        }
        val on = ink(focused); val off = ink(idle)
        println("FRAME focused=$on idle=$off at x=$x")
        assertTrue("no frame is drawn on the panel's edge at all ($on)", on > 1_000)
        assertTrue("the focus frame ($on) is not thicker than the idle border ($off)", on > off * 3 / 2)
    }
}
