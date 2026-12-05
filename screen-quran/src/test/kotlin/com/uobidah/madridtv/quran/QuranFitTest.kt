package com.uobidah.madridtv.quran

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.designkit.Type
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws every row to a bitmap and finds where the ink lands. Harness render, not a device.
 *
 * The sizes here are the kit's tokens, never numbers: the screen draws Type.LABEL for a name and Type.CAPTION for its
 * meta, so the test asks for those and lets the token own the value. Where a size cannot be named, the test asserts the
 * relationship (a name is never smaller than the line under it) instead of a number that breaks when the kit moves.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class QuranFitTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val data by lazy { QuranEntry.loadData(ctx) }
    private val kufi by lazy { QuranFonts.kufi(ctx, false) }
    private val kufiB by lazy { QuranFonts.kufi(ctx, true) }
    private val pad = 24
    /** Glyph overhang past the layout width. Every box here has at least 8 units of free space beyond its edge, and nothing is clipped. */
    private val TOL = 2
    private val white = 0xFFFFFFFF.toInt()

    private fun ink(f: Fit, w: Int): IntArray {
        val bmp = Bitmap.createBitmap(w + 2 * pad, f.height + 2 * pad, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.translate(pad.toFloat(), pad.toFloat()); f.layout.draw(c)
        var l = bmp.width; var t = bmp.height; var r = -1; var b = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) if ((bmp.getPixel(x, y) ushr 24) > 8) {
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
        }
        return intArrayOf(l - pad, t - pad, r - pad, b - pad)
    }

    private fun check(label: String, f: Fit, w: Int, maxLines: Int, maxH: Int = Int.MAX_VALUE) {
        assertTrue("$label sp ${f.sp}", f.sp >= Type.MIN)
        assertTrue("$label lines ${f.lines} > $maxLines", f.lines <= maxLines)
        assertTrue("$label height ${f.height} > $maxH", f.height <= maxH)
        val i = ink(f, w)
        assertTrue("$label ink left ${i[0]}", i[0] >= -TOL); assertTrue("$label ink right ${i[2]} > $w+$TOL", i[2] <= w + TOL)
        assertTrue("$label ink top ${i[1]}", i[1] >= -TOL); assertTrue("$label ink bottom ${i[3]} > ${f.height}", i[3] <= f.height)
    }

    /** A surah row is 84 tall, like the Hisn browse card; 8 units of padding leaves 76 for the text. */
    private val rowH = 76

    /** A card 396 wide: name and meta both get the column beside the badge, 396 - 66 - 16. */
    private val cardText = 314

    @Test fun everySurahRowFitsItsCard() {
        for (s in data.surahs) {
            val n = QuranText.fit(s.name, cardText, Type.LABEL, Type.MIN, 1, kufiB, white)
            val kind = if (s.makki) "مكية" else "مدنية"
            val k = QuranText.fit(QuranText.arabic("$kind · الصفحة ${s.startPage}"), cardText, Type.CAPTION, Type.MIN, 1, kufi, white)
            check("surah ${s.id}", n, cardText, 1, rowH); check("surah ${s.id} sub", k, cardText, 1, rowH)
            assertTrue("surah ${s.id} name is not smaller than its meta", n.sp >= k.sp)
            assertTrue("surah ${s.id} stacked height ${n.height + k.height}", n.height + k.height <= rowH)
        }
    }

    @Test fun everyReciterCardFitsItsBlock() {
        var worst = 0
        for (r in data.reciters) {
            val m = r.moshafs.first()
            val n = QuranText.fit(r.name, 248, Type.LABEL, Type.MIN, 2, kufiB, white, android.text.Layout.Alignment.ALIGN_CENTER)
            val w = QuranText.fit(m.riwaya, 258, Type.CAPTION, Type.MIN, 2, kufi, white, android.text.Layout.Alignment.ALIGN_CENTER)
            val k = QuranText.fit("114 سورة", 258, Type.CAPTION, Type.MIN, 1, kufi, white, android.text.Layout.Alignment.ALIGN_CENTER)
            check("reciter ${r.id} name", n, 248, 2); check("reciter ${r.id} riwaya '${m.riwaya}'", w, 258, 2); check("reciter ${r.id} count", k, 258, 1)
            val total = n.height + w.height + k.height; worst = maxOf(worst, total)
            assertTrue("reciter ${r.id} block $total > 144 (212 - 68)", total <= 144)
            assertTrue("reciter ${r.id} name is not smaller than its riwaya", n.sp >= w.sp)
        }
        println("QURAN-FIT reciter block worst=$worst of 140")
    }

    @Test fun everyReciterAndSurahFitsThePlayerBarTitle() {
        for (s in data.surahs) { val f = QuranText.fit(s.name, 240, Type.LABEL, Type.MIN, 1, kufiB, white); check("bar surah ${s.id}", f, 240, 1) }
        for (r in data.reciters) { val f = QuranText.fit(r.name, 240, Type.CAPTION, Type.MIN, 1, kufi, white); check("bar reciter ${r.id}", f, 240, 1) }
        for (r in data.reciters) for (m in r.moshafs) { val f = QuranText.fit(m.name, 640, Type.LABEL, Type.MIN, 1, kufiB, white); check("moshaf ${m.id}", f, 640, 1) }
    }

    @Test fun everyFrameTheScreenDrawsStaysAtOrAboveTheFloor() {
        val s = QuranScreen(ctx, QuranController(data, MemoryQuranStore(), FakePlayer().also { /* idle */ }))
        for ((w, h) in listOf(1280 to 720, 1559 to 720)) {
            s.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, 1073741824), android.view.View.MeasureSpec.makeMeasureSpec(h, 1073741824)); s.layout(0, 0, w, h)
            repeat(40) {
                s.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
                for (d in s.drawn) { assertTrue("${d.text} ${d.sp}", d.sp >= Type.MIN) }
                s.controller.key(QKey.DOWN)
            }
        }
        s.controller.key(QKey.UP); repeat(20) { s.controller.key(QKey.UP) }; s.controller.key(QKey.LEFT); s.controller.key(QKey.DOWN)
        repeat(30) { s.draw(Canvas(Bitmap.createBitmap(1559, 720, Bitmap.Config.ARGB_8888))); for (d in s.drawn) assertTrue("${d.text} ${d.sp}", d.sp >= Type.MIN); s.controller.key(QKey.DOWN) }
    }

    @Test fun everyItemCardNameFitsBesideThePinStarAndBadge() {
        for (s in data.surahs) { val n = QuranText.fit(s.name, cardText, Type.LABEL, Type.MIN, 1, kufiB, white); check("fav surah ${s.id}", n, cardText, 1, rowH) }
        for (r in data.reciters) {
            val n = QuranText.fit(r.name, cardText, Type.LABEL, Type.MIN, 1, kufiB, white); check("fav reciter ${r.id}", n, cardText, 1, rowH)
            val k = QuranText.fit(QuranText.arabic("قارئ · ${r.moshafs.first().surahs.size} سورة"), cardText, Type.CAPTION, Type.MIN, 1, kufi, white); check("fav reciter ${r.id} meta", k, cardText, 1, rowH)
            assertTrue("fav reciter ${r.id} stacked height ${n.height + k.height}", n.height + k.height <= rowH)
        }
    }

    @Test fun everySearchResultRowFits() {
        // result card 612 wide: name box = 612 - 66 - 190 - 94
        // a result card runs from 640 to the box's right edge: at the 1280 box that is 610 wide, so 610 - 66 - 16
        val resText = 528
        for (s in data.surahs) check("res surah ${s.id}", QuranText.fit(s.name, resText, Type.LABEL, Type.MIN, 1, kufiB, white), resText, 1, rowH)
        for (r in data.reciters) {
            val n = QuranText.fit(r.name, resText, Type.LABEL, Type.MIN, 1, kufiB, white); check("res reciter ${r.id}", n, resText, 1, rowH)
            val k = QuranText.fit(QuranText.arabic("قارئ · ${r.moshafs.first().surahs.size} سورة"), resText, Type.CAPTION, Type.MIN, 1, kufi, white)
            assertTrue("res reciter ${r.id} name is not smaller than its meta", n.sp >= k.sp)
        }
    }
}
