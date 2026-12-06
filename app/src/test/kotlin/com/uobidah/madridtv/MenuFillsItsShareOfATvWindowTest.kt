package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * His TV reports a window about 3990dp wide (1920px at its density), and the menu was drawn in raw dp: a 360dp strip is
 * 9% of that window, so on the recording the blur and the scrim showed and the panel read as missing. The panel now sits
 * on the home's own design surface and is scaled with it. This window is his, not a phone's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w3990dp-h2240dp-mdpi")
class MenuFillsItsShareOfATvWindowTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private fun texts(v: View, out: MutableList<String> = ArrayList()): List<String> {
        if (v is TextView && v.text.isNotEmpty()) out.add(v.text.toString())
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    private fun stageAround(v: View): MenuStage? {
        var p: View? = v.parent as? View
        while (p != null) {
            if (p is MenuStage) return p
            p = p.parent as? View
        }
        return null
    }

    @Test
    fun thePanelIsAFullPanelOnATvSizedWindow() {
        val menu = SideMenu(ctx, object : SideMenu.Host {
            override fun openHisn() {}
            override fun openAllMatches() {}
            override fun openPlayer() {}
            override fun openChannels() {}
            override fun openIptv() {}
override fun openQuran() {}
        })
        val home = View(ctx)
        val wrap = FrameLayout(ctx)
        wrap.addView(home, FrameLayout.LayoutParams(-1, -1))
        wrap.addView(menu, FrameLayout.LayoutParams(-1, -1))
        val w = 3990
        val h = 2240
        fun lay() {
            wrap.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            wrap.layout(0, 0, w, h)
        }
        lay()
        menu.open(home)
        lay()

        assertTrue("the menu is not open", menu.isOpen)
        assertEquals("the menu is not visible", View.VISIBLE, menu.visibility)

        val stage = stageAround(menu.panel)
        assertTrue("the panel is not drawn on a design surface, so it is sized in raw dp", stage != null)
        val scale = stage!!.scaleFor(h, ctx.resources.displayMetrics.density)
        val share = menu.panel.width * scale / w
        assertTrue("the panel covers only " + (share * 100).toInt() + "% of the window", share >= 0.25f)

        // A panel that draws and holds nothing is the same failure one layer in.
        val items = texts(menu.panel)
        assertTrue("the panel draws no rows: " + items, items.contains("\u0627\u0644\u0623\u0630\u0643\u0627\u0631"))
        assertTrue("the panel draws no rows: " + items, items.contains("\u0643\u0644 \u0627\u0644\u0645\u0628\u0627\u0631\u064a\u0627\u062a"))
    }
}
