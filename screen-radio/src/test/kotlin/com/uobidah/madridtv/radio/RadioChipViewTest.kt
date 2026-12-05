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

/** The chip component itself: what it says, how wide it is, that a press reaches the stream, and that it draws. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class RadioChipViewTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val outDir = File(System.getProperty("am.renderDir") ?: "build/radio-renders").apply { mkdirs() }

    private fun chip(budget: Float, playing: Boolean): Pair<RadioChipView, FakeEngine> {
        val e = FakeEngine()
        val c = RadioController(RadioStations.ALL, e)
        val v = RadioChipView(ctx, c)
        v.availableDp = budget
        if (playing) { c.select(0); e.playing() }
        return v to e
    }

    @Test
    fun idleShowsTheWordAndPlayingShowsTheStationName() {
        val (idle, _) = chip(215f, playing = false)
        assertEquals("الراديو", idle.shownLabel)
        val (playing, _) = chip(215f, playing = true)
        assertEquals("إذاعة القرآن الكريم من القاهرة", playing.shownLabel)
    }

    @Test
    fun theChipIsAsWideAsThePolicySaysInEachBar() {
        val (wide, _) = chip(215.4f, playing = true)
        val (narrow, _) = chip(75.9f, playing = true)
        val (none, _) = chip(30f, playing = true)
        assertTrue("name chip is wider than the word chip", wide.preferredWidthDp > narrow.preferredWidthDp)
        assertTrue("word chip is wider than the glyph", narrow.preferredWidthDp > none.preferredWidthDp)
        assertEquals(30f, none.preferredWidthDp, 0.01f)
    }

    @Test
    fun pressingTheChipStartsTheStation() {
        val (v, e) = chip(215f, playing = false)
        assertTrue(v.performClick())
        assertEquals(listOf(RadioStations.CAIRO_QURAN.urls.first()), e.played)
        assertEquals(RadioStatus.LOADING, v.controller.status)
    }

    @Test
    fun theChipDrawsInBothBarWidths() {
        for ((name, budget) in listOf("bar1559" to 215.4f, "bar1280" to 75.9f)) {
            for (playing in listOf(false, true)) {
                val (v, _) = chip(budget, playing)
                val w = (v.preferredWidthDp * 1f).toInt()
                v.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(30, View.MeasureSpec.EXACTLY)
                )
                v.layout(0, 0, w, 30)
                val bmp = Bitmap.createBitmap(w, 30, Bitmap.Config.ARGB_8888)
                v.draw(Canvas(bmp))
                val colours = HashSet<Int>()
                for (y in 0 until 30) for (x in 0 until w) colours.add(bmp.getPixel(x, y))
                assertTrue("$name playing=$playing draws (${colours.size} colours)", colours.size > 5)
                File(outDir, "chip_${name}_${if (playing) "playing" else "idle"}_${w}x30.png").outputStream()
                    .use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
            }
        }
    }
}
