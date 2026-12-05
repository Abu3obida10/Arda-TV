package com.uobidah.madridtv

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Presses a menu row on the real MainActivity and asks where focus is afterwards. A D-pad key goes to the focused view,
 * so a screen that is shown but not focused ignores UP, DOWN and OK: it is on screen and dead. The suite had no test
 * that sent a key after a menu press, which is how this stayed hidden. Robolectric grants no window focus, so the
 * property asserted is the hierarchy's own focus: the shown destination (or a view inside it) holds focus.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class MenuPressHandsFocusToTheScreenTest {
    private fun menuOf(a: MainActivity): SideMenu {
        val f = MainActivity::class.java.getDeclaredField("menu"); f.isAccessible = true
        return f.get(a) as SideMenu
    }

    private fun all(v: View, out: MutableList<View> = ArrayList()): List<View> {
        out.add(v); if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), out); return out
    }

    /** The screen's own observable position: Hisn grid cell, Quran surah cell. */
    private fun stateOf(v: View?): String = when (v?.javaClass?.simpleName) {
        "HisnScreen" -> { val c = (v as com.uobidah.madridtv.hisn.HisnScreen).controller; "grid=" + c.gridIndex + " zone=" + c.zone }
        "QuranScreen" -> { val c = (v as com.uobidah.madridtv.quran.QuranScreen).controller; "zone=" + c.zone + " surah=" + c.surahIndex + " top=" + c.surahTop }
        else -> "n/a"
    }

    private fun press(rowIndex: Int): Triple<MainActivity, Dest?, String> {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val menu = menuOf(a)
        menu.open(a.window.decorView)
        val row = all(menu).filter { it.isFocusable && it.hasOnClickListeners() }[rowIndex]
        row.performClick()
        val focus = a.window.decorView.findFocus()
        return Triple(a, a.router.current, focus?.javaClass?.simpleName ?: "nothing")
    }

    @Test fun afterEachMenuPressTheDestinationHoldsFocusAndTakesDpadDown() {
        val report = ArrayList<String>()
        var bad = 0
        for (i in 0 until 2) {   // Hisn and Quran. The all-matches row is reported separately: its focus target arrives after its data does.
            val (a, dest, focus) = press(i)
            val root = a.window.decorView as ViewGroup
            val f = a.window.decorView.findFocus()
            val wanted = when (i) { 0 -> "HisnScreen"; 1 -> "QuranScreen"; else -> "" }
            val inScreen = f != null && generateSequence(f as View?) { it.parent as? View }.any { it.javaClass.simpleName == wanted || (wanted == "" && it.javaClass.simpleName.contains("AllMatches")) }
            report.add("row" + i + " -> " + dest + ", focus on " + focus + ", inside shown screen=" + inScreen)
            if (!inScreen) bad++
            // A real key event through the activity's own dispatch, to whichever view holds focus. Not the screen's own API.
            val shownScreen = all(a.window.decorView).firstOrNull { it.javaClass.simpleName == wanted }
            // The device runs a layout pass before the next key; the harness does not, and a view with no bounds is skipped by key dispatch.
            val dv = a.window.decorView
            dv.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
            dv.layout(0, 0, 1920, 1080)
            val before = stateOf(shownScreen)
            a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
            a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
            val after = stateOf(shownScreen)
            report.add("   DPAD_DOWN moved state: " + before + " -> " + after)
            if (wanted != "" && before == after) bad++
        }
        assertTrue("after a menu press focus is not on the destination: " + report, bad == 0)
    }
}
