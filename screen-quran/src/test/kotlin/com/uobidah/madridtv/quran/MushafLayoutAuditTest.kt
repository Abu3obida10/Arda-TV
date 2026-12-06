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
 * Two audits the owner asked for, run on the real bundled text and on real pixels:
 *
 * 1. exactly one tab is selected, and it is the same width as every other tab (a selected tab reads by its colour,
 *    never by its size);
 * 2. no page is sliced and no two lines share a band, at every TV size, because a cut or an overlap is worse than a
 *    scroll.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class MushafLayoutAuditTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val data by lazy { QuranEntry.loadData(ctx) }
    private val sizes = listOf(1280 to 720, 1559 to 720, 2560 to 1183)
    private val surahs = listOf(1, 2, 9, 18, 114)

    private fun screen() = QuranScreen(ctx, QuranController(data, MemoryQuranStore(), FakePlayer()), NoPhotos) { 100_000L }

    private fun render(s: QuranScreen, w: Int, h: Int): Bitmap {
        s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        s.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        s.draw(Canvas(bmp))
        return bmp
    }

    @Test fun exactlyOneTabIsSelectedAndEveryTabIsTheSameWidth() {
        for ((w, h) in sizes) for (tab in QTab.values()) {
            val s = screen()
            s.controller.showTab(tab)
            val bmp = render(s, w, h)
            val boxes = s.tabsDrawn
            assertEquals("$w x $h, tab $tab: the row must hold five tabs", 5, boxes.size)
            val selected = boxes.filter { it.selected }
            assertEquals("$w x $h, tab $tab: exactly one tab may be selected, found ${selected.size}", 1, selected.size)
            val widths = boxes.map { it.right - it.left }.distinct()
            assertEquals("$w x $h, tab $tab: the tabs are not the same width: ${boxes.map { it.right - it.left }}", 1, widths.size)
            val u = h / 720f
            fun goldAt(x: Float, y: Float): Boolean {
                val p = bmp.getPixel(x.toInt().coerceIn(0, w - 1), y.toInt().coerceIn(0, h - 1))
                val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
                return r > 150 && g > 110 && b < 120 && r > b + 60
            }
            // The pixels are read on the surahs tab only: the search tab draws its field across the same band, so a
            // sample there says nothing about the chip. The shape assertions above cover every tab.
            if (tab == QTab.SURAHS) for (box in boxes) {
                // a sample inside the chip's left end, where no label ink sits, and clear of the focus ring
                val cx = (box.left + 22f) * u
                val cy = 94f * u
                assertEquals("$w x $h, tab $tab: chip at ${box.left} selected=${box.selected} has the wrong fill",
                    box.selected, goldAt(cx, cy))
            }
        }
    }

    @Test fun noPageIsSlicedAndNoTwoLinesShareABand() {
        for ((w, h) in sizes) for (n in surahs) {
            val s = screen()
            s.controller.showTab(QTab.MUSHAF)
            s.controller.openMushaf(n, 0)
            render(s, w, h)
            val pages = s.readerPages
            val audited = (listOf(0, 1) + (pages - 1)).filter { it in 0 until pages }.distinct()
            for (p in audited) {
                s.controller.openMushaf(n, p)
                render(s, w, h)
                val l = s.readerPageLayout(n, p)!!
                val fm = l.paint.fontMetrics
                val face = fm.bottom - fm.top
                for (i in 1 until l.lineCount) {
                    val pitch = l.getLineBaseline(i) - l.getLineBaseline(i - 1)
                    assertTrue("$w x $h surah $n page $p: line pitch $pitch is under the face $face",
                        pitch + 0.01f >= face)
                    assertTrue("$w x $h surah $n page $p: lines ${i - 1} and $i share a band",
                        l.getLineTop(i) + 0.01f >= l.getLineBottom(i - 1))
                }
                assertTrue("$w x $h surah $n page $p is ${l.height} tall in a box of ${s.readerBoxHeight}",
                    l.height <= s.readerBoxHeight)
                assertTrue("$w x $h surah $n page $p: the clip at ${s.readerPageClipBottom} slices a page that ends at ${s.readerPageBottom}",
                    s.readerPageBottom <= s.readerPageClipBottom + 0.01f)
            }
        }
    }
}
