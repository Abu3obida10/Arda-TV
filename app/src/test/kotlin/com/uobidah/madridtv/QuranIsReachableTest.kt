package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.quran.QuranEntry
import com.uobidah.madridtv.quran.QuranScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * The module passing its own tests proves the screen draws. It does not prove the app can reach it, and the first cut of
 * this port shipped a module nothing in the app depended on: no gradle edge, no route, no menu row. These tests walk the
 * app's own path - the menu row, the host callback, the registration in MainActivity - and end with the screen on screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w3990dp-h2240dp-mdpi")
class QuranIsReachableTest {
    private val ctx = RuntimeEnvironment.getApplication()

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

    /** The control a person presses: the nearest clickable ancestor of the row's label. */
    private fun controlAround(v: View): View? {
        var p: View? = v
        while (p != null && !p.isClickable) p = p.parent as? View
        return p
    }

    @Test
    fun theMenuHasARowForTheQuranAndItCallsTheHost() {
        var opened = 0
        val menu = SideMenu(ctx, object : SideMenu.Host {
            override fun openHisn() {}
            override fun openAllMatches() {}
            override fun openPlayer() {}
            override fun openChannels() {}
            override fun openIptv() {}
            override fun openQuran() { opened++ }
        })
        android.widget.FrameLayout(ctx).addView(menu, android.widget.FrameLayout.LayoutParams(-1, -1))
        val label = findText(menu, Dest.QURAN.titleAr)
        assertTrue("no menu row is labelled ${Dest.QURAN.titleAr}", label != null)
        val control = controlAround(label!!)
        assertTrue("the Quran row is drawn but is not a control", control != null)
        control!!.performClick()
        assertEquals("the row does not reach the host", 1, opened)
    }

    @Test
    fun theAppOpensTheQuranScreenFromTheMenu() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = a.window.decorView as ViewGroup
        val menu = firstOf(root, SideMenu::class.java)
        assertTrue("the app has no side menu", menu != null)
        val label = findText(menu!!, Dest.QURAN.titleAr)
        assertTrue("no menu row is labelled ${Dest.QURAN.titleAr}", label != null)
        controlAround(label!!)!!.performClick()
        ShadowLooper.idleMainLooper()
        val screen = firstOf(root, QuranScreen::class.java)
        assertTrue("the menu row closed the menu and opened nothing", screen != null)
    }

    @Test
    fun theAppBuildsTheScreenThroughTheModulesOwnEntry() {
        // The gradle edge and the entry point in one assertion: this test cannot compile without the dependency.
        val v = QuranEntry.create(ctx)
        assertTrue(v is QuranScreen)
        QuranEntry.release(v)
    }
}
