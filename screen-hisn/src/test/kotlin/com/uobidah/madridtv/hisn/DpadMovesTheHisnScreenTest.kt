package com.uobidah.madridtv.hisn

import android.app.Activity
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A real D-pad press has to move this screen. It is one focusable view that takes every key in onKeyDown, so if it does
 * not hold the focus when the host shows it, the window drops the press and the whole screen sits still.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w959dp-h443dp-land-260dpi")
class DpadMovesTheHisnScreenTest {
    private var t = 0L

    private fun shown(): Pair<Activity, HisnScreen> {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val s = HisnScreen(ctx, HisnController(HisnEntry.loadBook(ctx), MemoryHisnStore())) { t }
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        act.setContentView(s)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        lay(s)
        return act to s
    }

    private fun lay(s: HisnScreen) {
        s.measure(View.MeasureSpec.makeMeasureSpec(1559, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        s.layout(0, 0, 1559, 720)
        s.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(1559, 720, android.graphics.Bitmap.Config.ARGB_8888)))
    }

    private fun down(act: Activity) {
        val now = SystemClock.uptimeMillis()
        val decor = act.window.decorView
        decor.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, 0))
        decor.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN, 0))
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    fun aRealDownPressMovesTheBrowseGrid() {
        val (act, s) = shown()
        val before = s.controller.gridIndex
        repeat(3) { down(act) }
        assertTrue("three real DOWN presses left the grid on card $before", s.controller.gridIndex > before)
    }

    @Test
    fun aRealDownPressScrollsTheBrowseGrid() {
        val (act, s) = shown()
        repeat(8) { down(act); lay(s) }
        assertTrue("eight real DOWN presses left the grid on its first row, so it never scrolled", s.controller.gridTopRow > 0)
    }

    @Test
    fun aRealDownPressMovesTheReaderAndItsOffset() {
        val (act, s) = shown()
        s.controller.openChapter(1)
        lay(s)
        val beforeRow = s.controller.rowIndex
        val beforeY = s.scrollY
        repeat(3) { down(act); lay(s) }
        assertTrue(
            "three real DOWN presses left the reader on row " + beforeRow + " with offset " + beforeY,
            s.controller.rowIndex > beforeRow || s.scrollY > beforeY
        )
    }
}
