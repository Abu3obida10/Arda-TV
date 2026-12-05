package com.uobidah.madridtv.radio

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
import java.io.File

/**
 * Harness renders of this module's own view. They are not screenshots of a TV: they come from this working copy,
 * not from a build of the app, and the direction of an unattached tree is not resolved (docs/HARNESS-TRAPS.md).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class RadioRenderTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val outDir = File(System.getProperty("am.renderDir") ?: "build/radio-renders").apply { mkdirs() }

    private fun screen(status: RadioStatus): RadioScreen {
        val e = FakeEngine()
        val c = RadioController(RadioStations.ALL, e)
        when (status) {
            RadioStatus.IDLE -> Unit
            RadioStatus.LOADING -> c.select(0)
            RadioStatus.PLAYING -> { c.select(0); e.playing() }
            RadioStatus.PAUSED -> { c.select(0); e.playing(); c.pause() }
            RadioStatus.ERROR -> { c.select(0); e.failed("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"); e.failed("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED") }
        }
        return RadioScreen(ctx, c) { 0L }
    }

    private fun draw(s: RadioScreen, w: Int, h: Int, name: String): Bitmap {
        s.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        s.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        s.draw(Canvas(bmp))
        File(outDir, "radio_${name}_${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    /**
     * No station name may cross its row. The display face's ink is taller than the line box it is laid out in, so the
     * row is sized from the measured ink and this refuses the render if any name reaches its row's top or bottom.
     */
    @Test
    fun noStationNameCrossesItsRow() {
        val s = screen(RadioStatus.PLAYING)
        draw(s, 1280, 720, "rowfit")
        // Every row is the same height, so each name is measured against a row, whichever page it lands on.
        val row = RadioLayout.rowRect(0)
        for (st in RadioStations.ALL) {
            val ink = s.nameInkForTest(st.name, row)
            assertTrue("${st.id}: name ink is empty", ink.h > 8f && ink.w > 8f)
            assertTrue("${st.id}: name ink ${ink.t}..${ink.b} reaches the row top ${row.t}", ink.t >= row.t + 2f)
            assertTrue("${st.id}: name ink ${ink.t}..${ink.b} reaches the row bottom ${row.b}", ink.b <= row.b - 2f)
            assertTrue("${st.id}: name ink ${ink.l}..${ink.r} leaves the row ${row.l}..${row.r}", ink.l >= row.l && ink.r <= row.r)
        }
    }

    /**
     * A row is drawn whole or not at all. Every page of the column is rendered and this refuses the render if a row
     * crosses the top or the bottom edge of the viewport, checked in the plan and then in the pixels: the band just
     * outside the viewport has to be empty background, so nothing bleeds into it.
     */
    @Test
    fun noRowIsHalfDrawnAtTheEdgeOfTheColumn() {
        val e = FakeEngine()
        val c = RadioController(RadioStations.ALL, e)
        c.select(0)
        e.playing()
        val s = RadioScreen(ctx, c) { 0L }
        val pages = c.stations.size - RadioLayout.VISIBLE_ROWS + 1
        for (page in 0 until pages) {
            while (c.firstVisible < page) c.key(HKey.DOWN)
            val b = draw(s, 1280, 720, "page${page + 1}")
            for (r in s.lastPlan.filterIsInstance<Element.Row>()) {
                assertTrue("page ${page + 1}: row ${r.index} starts above the column (${r.rect.t})", r.rect.t >= RadioLayout.VIEW_TOP)
                assertTrue("page ${page + 1}: row ${r.index} ends below the column (${r.rect.b})", r.rect.b <= RadioLayout.VIEW_BOTTOM)
            }
            // At 1280 the stage is 1:1 with the pixels, so the band under the column can be read directly.
            // The last row's own glow reaches a few units under the row, so the band is read under that. The cue
            // lives in that margin on purpose, so its own box is left out of the row check and checked on its own.
            val cueL = ((RadioLayout.LIST_L + RadioLayout.LIST_R) / 2f - RadioLayout.CUE_HALF_W - 4f).toInt()
            val cueR = ((RadioLayout.LIST_L + RadioLayout.LIST_R) / 2f + RadioLayout.CUE_HALF_W + 4f).toInt()
            for (y in RadioLayout.VIEW_BOTTOM.toInt() + 8 until 634) {
                for (x in RadioLayout.LIST_L.toInt() + 2 until RadioLayout.LIST_R.toInt() - 2) {
                    if (x in cueL until cueR) continue
                    assertTrue("page ${page + 1}: something is drawn under the column at $x,$y", near(b.getPixel(x, y), b.getPixel(RadioLayout.LIST_L.toInt() - 8, y)))
                }
            }
            var cueInk = 0
            for (y in (RadioLayout.CUE_CY - RadioLayout.CUE_HALF_H).toInt() until (RadioLayout.CUE_CY + RadioLayout.CUE_HALF_H).toInt()) {
                for (x in cueL until cueR) if (!near(b.getPixel(x, y), b.getPixel(RadioLayout.LIST_L.toInt() - 8, y))) cueInk++
            }
            if (RadioLayout.hasMoreBelow(c)) {
                assertTrue("page ${page + 1}: the cue is not on screen ($cueInk ink pixels)", cueInk > 30)
            } else {
                assertEquals("page ${page + 1}: the cue is drawn on the last page", 0, cueInk)
            }
            // The focused card's own glow reaches a few units above the row, so the band is read above that.
            for (y in 146 until RadioLayout.VIEW_TOP.toInt() - 10) {
                for (x in RadioLayout.LIST_L.toInt() + 2 until RadioLayout.LIST_R.toInt() - 2) {
                    assertTrue("page ${page + 1}: something is drawn above the column at $x,$y", near(b.getPixel(x, y), b.getPixel(RadioLayout.LIST_L.toInt() - 8, y)))
                }
            }
            b.recycle()
        }
    }

    private fun near(a: Int, b: Int): Boolean {
        for (shift in intArrayOf(0, 8, 16)) {
            if (kotlin.math.abs(((a shr shift) and 0xFF) - ((b shr shift) and 0xFF)) > 8) return false
        }
        return true
    }

    /**
     * His window is 1559x720, not 16:9. Scaling the stage by width would push the footer off the bottom edge, so the
     * whole stage is fitted and centred; this refuses the render if the footer is not on screen.
     */
    @Test
    fun theListFitsHisWindow() {
        val e = FakeEngine()
        val c = RadioController(RadioStations.ALL, e)
        c.select(0)
        e.playing()
        val s = RadioScreen(ctx, c) { 0L }
        val b = draw(s, 1559, 720, "window")
        assertEquals(1559, b.width)
        assertEquals(720, b.height)
        var footer = 0
        for (y in 636 until 700) for (x in 200 until 1550) if (!near(b.getPixel(x, y), b.getPixel(10, y))) footer++
        assertTrue("the footer is off the bottom of his window ($footer ink pixels)", footer > 200)
        var bottom = 0
        for (y in 706 until 720) for (x in 0 until 1559) if (!near(b.getPixel(x, y), b.getPixel(10, y))) bottom++
        assertEquals("nothing is cut at the bottom edge", 0, bottom)
    }

    private fun colours(b: Bitmap): Int {
        val set = HashSet<Int>()
        for (y in 0 until b.height step 7) for (x in 0 until b.width step 7) set.add(b.getPixel(x, y))
        return set.size
    }

    @Test
    fun everyStateRendersAtBothSizes() {
        for (status in RadioStatus.values()) {
            val s = screen(status)
            for ((w, h) in listOf(1280 to 720, 1920 to 1080)) {
                val b = draw(s, w, h, status.name.lowercase())
                assertEquals(w, b.width)
                assertEquals(h, b.height)
                assertTrue("${status.name} at $w is not a blank frame (${colours(b)} colours)", colours(b) > 60)
                b.recycle()
            }
        }
    }

    @Test
    fun whatTheViewDrawsIsWhatTheControllerHandles() {
        for (status in RadioStatus.values()) {
            val s = screen(status)
            draw(s, 1280, 720, "controls_${status.name.lowercase()}")
            val expected = RadioLayout.drawnRows(s.controller).map { Control.StationRow(it) } +
                s.controller.controls().filter { it !is Control.StationRow }
            assertEquals("${status.name}: drawn controls", expected, s.drawnControls)
            assertEquals("${status.name}: plan controls", expected, RadioLayout.drawnControls(s.lastPlan))
            assertTrue("${status.name}: nothing is drawn that the controller cannot act on", s.controller.controls().containsAll(s.drawnControls))
        }
    }

    @Test
    fun theErrorStateDrawsTheRetryAndTheIdleStateDoesNot() {
        val err = screen(RadioStatus.ERROR)
        draw(err, 1280, 720, "error_controls")
        assertTrue(err.drawnControls.contains(Control.Retry))
        val idle = screen(RadioStatus.IDLE)
        draw(idle, 1280, 720, "idle_controls")
        assertTrue(idle.drawnControls.none { it is Control.Retry || it == Control.PlayPause })
    }
}
