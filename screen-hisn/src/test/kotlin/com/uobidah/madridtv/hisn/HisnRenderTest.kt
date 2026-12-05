package com.uobidah.madridtv.hisn

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Harness renders of the module's own view. They are not screenshots of a TV. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class HisnRenderTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val outDir = File(System.getProperty("am.renderDir") ?: "build/hisn-renders").apply { mkdirs() }
    private var t = 0L

    private fun screen(store: HisnStore = MemoryHisnStore()): HisnScreen {
        val s = HisnScreen(ctx, HisnController(HisnEntry.loadBook(ctx), store)) { t }
        return s
    }

    private fun draw(s: HisnScreen, w: Int, h: Int, name: String): Bitmap {
        s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        s.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        s.draw(Canvas(bmp))
        File(outDir, "${name}_${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun colours(b: Bitmap): Int {
        val set = HashSet<Int>()
        for (y in 0 until b.height step 7) for (x in 0 until b.width step 7) set.add(b.getPixel(x, y))
        return set.size
    }

    private fun both(s: HisnScreen, name: String): List<Bitmap> = listOf(draw(s, 1280, 720, name), draw(s, 1920, 1080, name))

    private fun reader(s: HisnScreen, chapterId: Int) = s.controller.openChapter(chapterId)

    private fun states(): List<Pair<String, HisnScreen>> {
        val out = ArrayList<Pair<String, HisnScreen>>()
        // browse, with the first card focused and then scrolled
        out.add("browse" to screen())
        val sc = screen(); repeat(8) { sc.controller.key(HKey.DOWN, 0) }; out.add("browse_scrolled" to sc)
        // search
        val se = screen(); se.controller.key(HKey.UP, 0); se.controller.key(HKey.LEFT, 0); se.controller.key(HKey.DOWN, 0)
        se.controller.typeText("الملك"); out.add("search" to se)
        val se0 = screen(); se0.controller.key(HKey.UP, 0); se0.controller.key(HKey.LEFT, 0); out.add("search_empty" to se0)
        val se1 = screen(); se1.controller.key(HKey.UP, 0); se1.controller.key(HKey.LEFT, 0); se1.controller.typeText("ضضضضض"); out.add("search_none" to se1)
        // favourites empty and filled
        val fe = screen(); fe.controller.key(HKey.OK, 0); out.add("favs_empty" to fe)
        val store = MemoryHisnStore()
        val book = HisnEntry.loadBook(ctx)
        val ch = book.chapters.first { it.id == 27 }
        store.setPins(ch.items.take(4).map { it.key }.toSet())
        val ff = screen(store); ff.controller.key(HKey.UP, 0); ff.controller.key(HKey.LEFT, 0); ff.controller.key(HKey.LEFT, 0); ff.controller.key(HKey.OK, 0); out.add("favs" to ff)
        // counter states in one chapter
        val ct = screen(store); ct.controller.openChapter(ch.id)
        out.add("reader_zero" to ct)
        return out
    }

    @Test fun everyModeRendersSomethingAtBothSizes() {
        for ((name, s) in states()) for (b in both(s, name)) { assertTrue("$name is not blank (${colours(b)} colours)", colours(b) > 60); b.recycle() }
    }

    @Test fun counterStatesDoneOverlayAndHold() {
        val book = HisnEntry.loadBook(ctx)
        val ch = book.chapters.first { it.id == 27 }
        val store = MemoryHisnStore()
        val s = screen(store); val c = s.controller
        c.openChapter(ch.id)
        // row 0 done, row 1 partway, row 2 untouched
        c.okDown(t); c.okUp(t)
        t += 500; c.tick(t)
        repeat(3) { c.okDown(t); c.okUp(t) }  // row 1 has repeat 3 (hope: the dhikr at index 1)
        both(s, "reader_states")
        // hold on a completed row
        c.key(HKey.UP, t)
        c.okDown(t); t += 700; c.tick(t)
        assertTrue(c.holding)
        both(s, "hisn_reset_hold")
        c.okUp(t)
        // finish the chapter
        c.openChapter(ch.id)
        var guard = 0
        while (!c.overlay && guard++ < 3000) {
            val d = c.rows[c.rowIndex].d
            if (c.isDone(d)) c.key(HKey.DOWN, t) else { c.okDown(t); c.okUp(t) }
            t += 500; c.tick(t)
        }
        assertTrue(c.overlay)
        for (b in both(s, "done")) assertTrue(colours(b) > 60)
    }

    @Test fun rtlFirstCardIsOnTheRightAndStarIsGold() {
        val b = draw(screen(), 1280, 720, "rtl_probe")
        // the first card (مفضلتي) is the right-most: its gold star sits at x ~ 1221, y 162; the left-most card has an ornament at ~ 393
        fun goldish(x0: Int, x1: Int): Int { var n = 0; for (y in 150..175) for (x in x0..x1) { val p = b.getPixel(x, y); if (Color.red(p) > 200 && Color.green(p) > 150 && Color.blue(p) < 120) n++ }; return n }
        assertTrue("star at the right edge", goldish(1205, 1237) > 30)
    }

    @Test fun footerDescribesTheRowsOnScreenAtBothSizes() {
        val s = screen(); val c = s.controller
        assertEquals(1 to 17, c.footerRange())   // 18 cards, one of them مفضلتي, so 17 chapters
        assertTrue(c.moreBelow)
        repeat(30) { c.key(HKey.DOWN, 0) }
        val (a, z) = c.footerRange()
        assertEquals(maxOf(1, c.gridTopRow * 3), a)
        assertEquals(minOf(132, (c.gridTopRow + 6) * 3 - 1), z)
        // 1080p draws the same arithmetic: the footer string is a pure function of the controller, drawn at 1.5x
        for (size in listOf(1280 to 720, 1920 to 1080)) {
            val b = draw(s, size.first, size.second, "footer")
            assertEquals(size.first, b.width)
            assertTrue(s.drawn.any { it.text.startsWith("الأبواب $a – $z من 132") })
        }
    }
}
