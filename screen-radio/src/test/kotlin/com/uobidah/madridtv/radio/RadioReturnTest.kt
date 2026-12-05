package com.uobidah.madridtv.radio

import android.app.Application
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
 * Coming back to the screen must not restart the stream. He complained tonight about the ticker restarting when he
 * returns from a card; a radio that re-buffers on every return is the same complaint, louder.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class RadioReturnTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun leavingAndReturningDoesNotOpenASecondStream() {
        val e = FakeEngine()
        val c = RadioController(RadioStations.ALL, e)
        val first = RadioScreen(ctx, c) { 0L }
        first.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        first.layout(0, 0, 1280, 720)
        c.select(0)
        e.playing()
        assertEquals(1, e.played.size)

        // Leaving the screen and coming back with a new one, the way the host swaps views.
        val second = RadioScreen(ctx, c) { 0L }
        second.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        second.layout(0, 0, 1280, 720)

        val bmp = android.graphics.Bitmap.createBitmap(1280, 720, android.graphics.Bitmap.Config.ARGB_8888)
        second.draw(android.graphics.Canvas(bmp))
        assertEquals("no second play on return", 1, e.played.size)
        assertEquals(RadioStatus.PLAYING, second.controller.status)
        assertTrue("the returning screen shows the playing station", second.drawnControls.contains(Control.PlayPause))
    }

    @Test
    fun theSessionSurvivesTheScreenBeingDropped() {
        val e = FakeEngine()
        val c = RadioController(RadioStations.ALL, e)
        RadioSession.install(c)
        RadioChip.press(c)
        e.playing()
        RadioSession.install(null)
        assertEquals(RadioStatus.PLAYING, c.status)
        assertEquals(1, e.played.size)
    }
}
