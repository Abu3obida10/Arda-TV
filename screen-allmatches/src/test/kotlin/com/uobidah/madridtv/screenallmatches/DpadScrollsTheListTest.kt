package com.uobidah.madridtv.screenallmatches

import android.app.Activity
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.widget.ScrollView
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The guard the app did not have: a real D-pad press, sent the way the television sends it, has to move the list.
 * Every scrolling test before this one called the scroller's own API, so a screen that took no focus passed them all
 * while the remote did nothing on his TV.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w959dp-h443dp-land-260dpi")
class DpadScrollsTheListTest {
    private val device = Harness.Device("hisWindow", "w959dp-h443dp-land-260dpi", 1559, 720, 959)

    private class Shown(val act: Activity, val screen: AllMatchesScreen, val scroll: ScrollView)

    private fun shown(): Shown {
        val s = Harness.screen(device)
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        act.setContentView(s)
        Harness.idle()
        Harness.settle(s, device)
        return Shown(act, s, Harness.byTag<View>(s, "scroll") as ScrollView)
    }

    /** A press with no focused view is dropped by the window, so this goes to the window, not to a view we picked. */
    private fun down(act: Activity) {
        val now = SystemClock.uptimeMillis()
        val decor = act.window.decorView
        decor.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, 0))
        decor.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN, 0))
        Harness.idle()
    }

    private fun inside(v: View, root: View): Boolean {
        var n: View? = v
        while (n != null) { if (n === root) return true; n = n.parent as? View }
        return false
    }

    @Test
    fun theListHoldsTheFocusWhenItIsShown() {
        val sh = shown()
        val f = sh.screen.findFocus()
        assertNotNull("nothing holds focus after the screen is shown: every D-pad press is dropped", f)
        assertTrue("focus landed outside the list, so a DOWN press cannot move it", inside(f!!, sh.scroll))
    }

    @Test
    fun aRealDownPressScrollsTheList() {
        val sh = shown()
        val before = sh.scroll.scrollY
        repeat(3) { down(sh.act) }
        assertTrue(
            "three real DOWN presses left the list at " + before + " and the window at " + sh.scroll.scrollY +
                ": the press never reached the list",
            sh.scroll.scrollY > before
        )
    }

    @Test
    fun theBackChipLeadsIntoTheList() {
        val sh = shown()
        val back = Harness.byTag<View>(sh.screen, "back")
        assertNotNull("no back chip on the screen", back)
        val below = back!!.focusSearch(View.FOCUS_DOWN)
        assertNotNull("nothing below the back chip: the list cannot be reached from the top bar", below)
        assertTrue("the back chip leads outside the list", inside(below!!, sh.scroll))
    }

    @Test
    fun theListStillScrollsAfterAFreshBind() {
        val sh = shown()
        sh.screen.bind(com.uobidah.madridtv.contracts.DataResult.Ok(Samples.days()), Samples.favourites, AmLayout.GRID)
        Harness.idle()
        Harness.settle(sh.screen, device)
        val before = (Harness.byTag<View>(sh.screen, "scroll") as ScrollView).scrollY
        repeat(3) { down(sh.act) }
        val after = (Harness.byTag<View>(sh.screen, "scroll") as ScrollView).scrollY
        assertTrue("a rebind left the list unscrollable ($before to $after)", after != before || before > 0)
    }
}
