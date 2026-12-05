package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The side menu in a window of his size. Unlike the home it draws its panel in raw dp inside the host, so the host's
 * scale is the only scale there is: if the host scale is not 1, the menu is drawn larger than it was designed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w1575dp-h728dp-260dpi")
class SideMenuProbeAtHisWindowTest {
    private val ctx = RuntimeEnvironment.getApplication()

    @Test
    fun theSideMenuAtHisWindow() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = a.findViewById<ViewGroup>(android.R.id.content)
        val w = ctx.resources.displayMetrics.widthPixels
        val h = ctx.resources.displayMetrics.heightPixels
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)

        val menu = findMenu(root) ?: throw AssertionError("the app has no side menu")
        // The menu is GONE until it is opened, and a GONE view is never measured: opening it is what puts it on screen.
        menu.javaClass.getMethod("open", View::class.java).invoke(menu, root)
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val stage = findMenuStage(menu) ?: throw AssertionError("the menu has no MenuStage: the surface it draws on moved, update this probe")
        val design = stage.getChildAt(0)
        val d = ctx.resources.displayMetrics.density
        val stageScale = stage.scaleFor(h, d)
        val pxPerUnit = stageScale * d
        val drawnW = design.measuredWidth * stageScale
        println("MENUPROBE host=" + stage.javaClass.simpleName + " window=" + w + "x" + h + " density=" + d +
            " design=" + design.measuredWidth + "x" + design.measuredHeight + " hostScale=" + stageScale +
            " pxPerUnit=" + pxPerUnit + " drawnW=" + drawnW)
        val panel = (design as ViewGroup).getChildAt(0)
        println("MENUPROBE panelPx=" + panel.width + " panelUnits=" + (panel.width / d))
        // What the menu guarantees at his window: its surface fills the window's width (no strip left or right), is
        // the full height, and draws at the same px per design unit as the home (window height / 720), so a unit is not
        // enlarged. The panel is its 360 units wide on that surface.
        assertEquals("the surface does not fill the window's width", w.toFloat(), drawnW, 2f)
        assertEquals("the surface is not the window's height", h.toFloat(), design.measuredHeight * stageScale, 2f)
        assertEquals("a design unit is not the home's size", h / 720f, pxPerUnit, h / 720f * 0.01f)
        assertEquals("the panel is not 360 units wide", 360f * d, panel.width.toFloat(), 2f)
    }

    private fun findMenu(v: View): View? {
        if (v.javaClass.simpleName == "SideMenu") return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findMenu(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun findMenuStage(v: View): MenuStage? {
        if (v is MenuStage) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findMenuStage(v.getChildAt(i))?.let { return it }
        return null
    }
}
