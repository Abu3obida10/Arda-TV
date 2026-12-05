package com.uobidah.madridtv.screenallmatches

import android.app.Activity
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.widget.ScrollView
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The landing is a card, not the scroller: a press has to arrive on something he can see the frame move on. The scroller
 * being focusable was what let a screen with no landing place pass a structural test and still ignore his remote.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w959dp-h443dp-land-260dpi")
class AmFocusLandingTest {
    private val device = Harness.Device("hisWindow", "w959dp-h443dp-land-260dpi", 1559, 720, 959)

    private fun shown(): Pair<Activity, AllMatchesScreen> {
        val s = Harness.screen(device)
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        act.setContentView(s)
        Harness.idle()
        Harness.settle(s, device)
        return act to s
    }

    private fun down(act: Activity) {
        val now = SystemClock.uptimeMillis()
        val decor = act.window.decorView
        decor.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, 0))
        decor.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN, 0))
        Harness.idle()
    }

    @Test fun theFocusLandsOnACardNotOnTheScroller() {
        val (_, s) = shown()
        val f = s.findFocus()
        assertTrue("nothing holds focus", f != null)
        assertTrue(
            "focus landed on ${f!!.javaClass.simpleName} with tag ${f.tag}, not on a card: a press would move the scroller and no frame",
            (f.tag as? String)?.startsWith("card:") == true
        )
    }

    @Test fun aPressKeepsACardFocusedWhileTheListMoves() {
        val (act, s) = shown()
        val scroll = Harness.byTag<View>(s, "scroll") as ScrollView
        val before = scroll.scrollY
        repeat(3) { down(act) }
        val f = s.findFocus()
        assertTrue("a press left nothing focused", f != null)
        assertTrue("focus left the cards after a press: ${f!!.tag}", (f.tag as? String)?.startsWith("card:") == true)
        assertTrue("the list did not move: $before -> ${scroll.scrollY}", scroll.scrollY > before)
    }
}
