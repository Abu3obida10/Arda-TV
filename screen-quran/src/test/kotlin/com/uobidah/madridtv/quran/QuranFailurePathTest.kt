package com.uobidah.madridtv.quran

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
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
 * The menu row must never take the app down. The screen is built from a click handler, so anything that can fail while
 * reading the bundled data or building the player used to throw straight into that click: the row looked dead and the app
 * closed with no message. create() now returns a view either way, and the failure view says what happened and takes BACK.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class QuranFailurePathTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun aMissingAssetGivesTheFailureViewAndNotAnException() {
        val v = QuranEntry.create(ctx, surahAsset = "quran/does-not-exist.json")
        assertTrue("a missing surah asset threw instead of returning the failure view", v is QuranFailureView)
    }

    @Test
    fun theFailureViewSaysWhatHappenedAndTakesBack() {
        val f = QuranEntry.create(ctx, surahAsset = "quran/does-not-exist.json") as QuranFailureView
        var exited = 0
        f.onExit = { exited++ }
        // draw a real frame: the words have to be on it, not just in a field
        f.measure(View.MeasureSpec.makeMeasureSpec(1559, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        f.layout(0, 0, 1559, 720)
        f.draw(Canvas(Bitmap.createBitmap(1559, 720, Bitmap.Config.ARGB_8888)))
        val texts = f.drawn.map { it.first }
        assertTrue("the failure message is not on the frame: $texts", texts.any { it == f.message })
        assertTrue("the advice is not on the frame: $texts", texts.any { it == f.advice })
        assertTrue("the failing asset is not named on the frame: $texts", texts.any { it.contains("does-not-exist") })
        f.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        assertEquals("BACK on the failure view does not leave it", 1, exited)
        // The chip is a control: the remote's OK has to do the same thing BACK does, or it is a dead control on the one
        // screen that exists because something already went wrong.
        f.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals("OK on the failure view does not leave it", 2, exited)
    }
}
