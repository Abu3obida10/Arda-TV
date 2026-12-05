package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import com.uobidah.madridtv.screensettings.Destination
import com.uobidah.madridtv.screensettings.LeaveTo
import com.uobidah.madridtv.screensettings.PrefsStore
import com.uobidah.madridtv.screensettings.Settings
import com.uobidah.madridtv.screensettings.SettingsView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The settings page had no audit of its own shape: the details page was the one photographed in a column on one side, so
 * it got PageFit and this page, which does not go through PageFit, was never measured. It is laid out in dp and it picks
 * its rail and its type from a dp width - and his TV reports 640dp across 1920px, so the branch written for a wide window
 * sends his TV down the narrow one. This window is his: 1920x1080 at density 3, which is the qualifier below.
 *
 * Harness render, not a device. The numbers here are the ones the view lays out with, not pixels off a photograph.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w640dp-h360dp-xxhdpi")
class SettingsFillsHisWindowTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val w = 1920
    private val h = 1080

    private fun page(): SettingsView {
        val v = SettingsView(
            ctx,
            Settings(PrefsStore(ctx)),
            { _: Destination -> },
            { _: LeaveTo -> },
            openable = setOf(Destination.DEVICE_DIAGNOSTICS, Destination.FAVOURITE_TEAMS)
        )
        val wrap = FrameLayout(ctx)
        wrap.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        wrap.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        wrap.layout(0, 0, w, h)
        return v
    }

    private fun scrolls(v: View, out: MutableList<ScrollView> = ArrayList()): List<ScrollView> {
        if (v is ScrollView) out.add(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) scrolls(v.getChildAt(i), out)
        return out
    }

    private fun texts(v: View, out: MutableList<TextView> = ArrayList()): List<TextView> {
        if (v is TextView && v.text.isNotEmpty()) out.add(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    /** Occupancy: the page must fill the window it was given, not sit in a box inside it. */
    @Test
    fun thePageFillsHisWindow() {
        val v = page()
        assertEquals("the page is " + v.width + " of " + w + " wide", w, v.width)
        assertEquals("the page is " + v.height + " of " + h + " tall", h, v.height)
    }

    /**
     * The two panes: the rail is the first scroll view, the page body the second. A rail sized in dp grows with the
     * window's density, so on his TV it is 170dp of 640dp. The band is wide because the rail is a taste call; what it
     * catches is the rail taking the screen - 312dp on a 640dp window is 49% and the page is squeezed into the rest.
     */
    @Test
    fun theRailDoesNotTakeTheWindowAndThePageIsNotAColumn() {
        val v = page()
        val panes = scrolls(v)
        assertTrue("the page has no rail and no body: " + panes.size, panes.size >= 2)
        val rail = panes[0]
        val body = panes[1]
        val railShare = rail.width.toFloat() / w
        assertTrue("the rail takes " + (railShare * 100).toInt() + "% of the window", railShare >= 0.15f && railShare <= 0.40f)
        val bodyShare = body.width.toFloat() / w
        assertTrue("the body is only " + (bodyShare * 100).toInt() + "% of the window", bodyShare >= 0.50f)
    }

    /** Nothing may be laid out past the window's edges: that is the clipping the details page showed. */
    @Test
    fun noTextIsLaidOutPastTheWindow() {
        val v = page()
        val bad = texts(v).filter { it.width > 0 && (it.right > w || it.left < 0) }
            .map { "text " + it.text + " spans " + it.left + ".." + it.right }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** A page that fills the window and draws nothing is the same failure one layer in. */
    @Test
    fun thePageDrawsItsRows() {
        val v = page()
        val rows = texts(v).size
        assertTrue("the page draws " + rows + " pieces of text", rows >= 10)
    }
}
