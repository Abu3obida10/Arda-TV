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
            assertEquals("${status.name}: drawn controls", s.controller.controls(), s.drawnControls)
            assertEquals("${status.name}: plan controls", s.controller.controls(), RadioLayout.drawnControls(s.lastPlan))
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
