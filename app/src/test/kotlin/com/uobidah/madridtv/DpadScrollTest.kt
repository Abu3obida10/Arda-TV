package com.uobidah.madridtv

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.hisn.HisnScreen
import com.uobidah.madridtv.quran.QuranScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * A press that produces nothing is the worst failure on a television: no mouse, no fallback. These walk the path a person
 * walks - the side menu row, the host callback, the router - and then press DOWN on the remote and check the list moved.
 * A scrolling test that calls the scroll API proves the API, not the remote; this one sends KEYCODE_DPAD_DOWN.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w3990dp-h2240dp-mdpi")
class DpadScrollTest {
    private fun <T : View> firstOf(v: View, cls: Class<T>): T? {
        if (cls.isInstance(v)) return cls.cast(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) firstOf(v.getChildAt(i), cls)?.let { return it }
        return null
    }

    private fun findText(v: View, s: String): View? {
        if (v is TextView && v.text.toString() == s) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), s)?.let { return it }
        return null
    }

    private fun controlAround(v: View): View? {
        var p: View? = v
        while (p != null && !p.isClickable) p = p.parent as? View
        return p
    }

    private fun press(a: MainActivity, key: Int, times: Int = 1) {
        repeat(times) {
            a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            ShadowLooper.idleMainLooper()
        }
    }

    private fun open(a: MainActivity, label: String): View? {
        val root = a.window.decorView as ViewGroup
        val menu = firstOf(root, SideMenu::class.java) ?: return null
        val row = findText(menu, label) ?: return null
        controlAround(row)?.performClick()
        ShadowLooper.idleMainLooper()
        return root
    }

    @Test
    fun theHisnScreenTakesTheDpadAndItsListMoves() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = open(a, "\u0627\u0644\u0623\u0630\u0643\u0627\u0631")
        assertNotNull("the أذكار row is not in the menu", root)
        val hisn = firstOf(root!!, HisnScreen::class.java)
        assertNotNull("the أذكار row opened nothing", hisn)
        assertTrue("the screen did not take focus, so the remote cannot reach it", hisn!!.isFocused)
        // The screen opens on the chapter grid, so DOWN walks the grid and the grid's top row is what scrolls.
        assertEquals("the screen did not open on the chapter grid", com.uobidah.madridtv.hisn.Zone.GRID, hisn.controller.zone)
        val firstIndex = hisn.controller.gridIndex
        val before = hisn.controller.gridTopRow
        press(a, KeyEvent.KEYCODE_DPAD_DOWN, 7)
        assertTrue("DOWN seven times left the grid on card $firstIndex: the screen does not take the D-pad",
            hisn.controller.gridIndex > firstIndex)
        assertTrue("the grid focus moved but the list did not scroll: top row stayed at $before",
            hisn.controller.gridTopRow > before)
    }

    @Test
    fun theQuranEntryShowsTheScreen() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = open(a, Dest.QURAN.titleAr)
        assertNotNull("the القرآن الكريم row is not in the menu", root)
        assertNotNull("the القرآن الكريم row opened nothing", firstOf(root!!, QuranScreen::class.java))
        val q = firstOf(root, QuranScreen::class.java)!!
        assertTrue("the Quran screen did not take focus, so the remote cannot reach it", q.isFocused)
        press(a, KeyEvent.KEYCODE_DPAD_DOWN, 2)
        assertTrue("DOWN did nothing on the Quran screen", q.controller.surahIndex > 0)
        // Focus alone is not the whole question: the 114 surahs must also move the grid's top row, not just the cursor.
        press(a, KeyEvent.KEYCODE_DPAD_DOWN, 15)
        assertTrue("the surah grid never scrolled: top row stayed at 0 after 17 DOWNs", q.controller.surahTop > 0)
    }
}
