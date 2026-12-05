package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.designkit.PageFit
import com.uobidah.madridtv.screenallmatches.AllMatchesScreen
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * The list has to be hosted on the kit's 720-unit surface, not laid out at the window's own dp: on his TV that is the
 * difference between the same card sizes as every other screen and a card a third larger. This walks the app's own path
 * to the screen and asserts the host, because a module that draws correctly inside a host that never wraps it is the
 * shape of defect this lane has shipped before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w3990dp-h2240dp-mdpi")
class AllMatchesIsWrappedInTheFitTest {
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

    @Test fun theListIsHostedOnTheFitAndScrollsInsideIt() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = a.window.decorView as ViewGroup
        val label = findText(root, Dest.ALL_MATCHES.titleAr)
        assertTrue("no menu row is labelled ${Dest.ALL_MATCHES.titleAr}", label != null)
        controlAround(label!!)!!.performClick()
        ShadowLooper.idleMainLooper()

        val screen = firstOf(root, AllMatchesScreen::class.java)
        assertTrue("the all-matches screen never reached the window", screen != null)
        val fit = firstOf(root, PageFit::class.java)
        assertTrue("the list is not hosted on the kit's fit: it will lay out at the window's dp", fit != null)
        val f = fit ?: error("no fit")
        assertTrue("the fit does not contain the list", firstOf(f, AllMatchesScreen::class.java) === screen)
        assertTrue("the fit was given a page that does not scroll, so it would shrink the list to the window height", f.scrolls)
    }
}
