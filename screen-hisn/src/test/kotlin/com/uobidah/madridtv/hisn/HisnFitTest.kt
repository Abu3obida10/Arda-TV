package com.uobidah.madridtv.hisn

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Proves the voweled Arabic does not clip, by drawing it and finding where the ink lands. Harness render, not a device. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class HisnFitTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val book by lazy { HisnEntry.loadBook(ctx) }
    private val kufi by lazy { HisnFonts.kufi(ctx, false) }
    private val kufiB by lazy { HisnFonts.kufi(ctx, true) }
    private val pad = 24

    /** Ink bounds (left, top, right, bottom) of the layout drawn on an empty bitmap with [pad] around the box. */
    private fun ink(f: Fit, w: Int): IntArray {
        val bmp = Bitmap.createBitmap(w + 2 * pad, f.height + 2 * pad, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.translate(pad.toFloat(), pad.toFloat()); f.layout.draw(c)
        var l = bmp.width; var t = bmp.height; var r = -1; var b = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) if ((bmp.getPixel(x, y) ushr 24) > 8) {
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
        }
        return intArrayOf(l - pad, t - pad, r - pad, b - pad)
    }

    @Test fun everyDhikrFitsItsRowAtOrAboveTheFloorWithNoInkOutsideTheBox() {
        val w = HisnScreen.ROW_TEXT_W.toInt()
        var worst = 0; var smallest = 99f; var grown = 0
        for (d in book.chapters.flatMap { it.items }) {
            val f = HisnText.fit(d.text, w, 15f, HisnText.FLOOR_SP, 2, kufi, 0xFFFFFFFF.toInt())
            assertTrue("${d.key} drawn at ${f.sp}sp", f.sp >= HisnText.FLOOR_SP)
            // two lines at 15sp down to 11sp, and only then does the row grow
            if (f.lines > 2) { assertEquals(HisnText.FLOOR_SP, f.sp, 0f); grown++ }
            val i = ink(f, w)
            assertTrue("${d.key} ink left ${i[0]}", i[0] >= 0); assertTrue("${d.key} ink right ${i[2]} > $w", i[2] <= w)
            assertTrue("${d.key} ink top ${i[1]}", i[1] >= 0); assertTrue("${d.key} ink bottom ${i[3]} > ${f.height}", i[3] <= f.height)
            val row = maxOf(88, f.height + 24); worst = maxOf(worst, row); smallest = minOf(smallest, f.sp)
        }
        // growth never exceeds the content area, so no row needs an inner scroll at 1280x720 (viewport 114..662)
        assertTrue("tallest row $worst", worst <= 662 - 114)
        println("HISN-FIT rows: tallest=$worst smallest=$smallest grown=$grown")
    }

    @Test fun everyChapterNameFitsItsCardAndTheCountLineBelow() {
        for (ch in book.chapters) {
            val n = HisnText.fit(ch.title, 286, 15f, HisnText.FLOOR_SP, 1, kufiB, 0xFFFFFFFF.toInt())
            val k = HisnText.fit(HisnText.dhikrCount(ch.items.size), 286, 11f, HisnText.FLOOR_SP, 1, kufi, 0xFFFFFFFF.toInt())
            assertTrue("${ch.id} sp ${n.sp}", n.sp >= HisnText.FLOOR_SP)
            assertTrue("${ch.id} height ${n.height + k.height}", n.height + k.height <= 84 - 8)
            val i = ink(n, 286)
            assertTrue(i[0] >= 0 && i[2] <= 286 && i[1] >= 0 && i[3] <= n.height)
        }
    }

    @Test fun searchResultsFitTheirRowAbovethe_ChapterName() {
        val s = HisnSearch(book)
        for (q in listOf("الملك", "الله", "اللهم", "رب", "ذكر", "بسم")) for (h in s.search(q)) {
            val f = HisnText.fit(h.dhikr.text.take(260), 640, 15f, HisnText.FLOOR_SP, 2, kufi, 0xFFFFFFFF.toInt(), maxHeight = HisnScreen.RESULT_TEXT_H)
            assertTrue(f.sp >= HisnText.FLOOR_SP)
        }
    }

    @Test fun smallLabelsAreAtLeast12spAndFitTheirBoxes() {
        assertEquals(12f, HisnText.SMALLEST_SP, 0f)
        // counter label in the 112 wide pill, in every form it takes
        for (lab in listOf("من 100", "من 33", "مرة واحدة", "استمر بالضغط")) {
            val f = HisnText.fit(lab, 112, HisnText.SMALLEST_SP, HisnText.SMALLEST_SP, 1, kufi, 0xFFFFFFFF.toInt())
            assertEquals(lab, 1, f.lines); assertTrue("label height ${f.height}", f.height <= 28)
            val i = ink(f, 112); assertTrue(i[0] >= 0 && i[2] <= 112 && i[1] >= 0 && i[3] <= f.height)
        }
        // chapter name under a favourites row and under a search result: one line at 12sp, in the 976 / 640 box
        for (ch in book.chapters) {
            assertEquals(ch.title, 1, HisnText.fit(ch.title, 640, 12f, 12f, 1, kufi, 0).lines)
        }
        println("HISN-MIN smallest=12sp = 18px at 1080p")
    }
}
