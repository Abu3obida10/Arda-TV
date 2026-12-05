package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import com.uobidah.madridtv.designkit.PageFit
import com.uobidah.madridtv.designkit.TvStage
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

        val menu = findMenu(root) ?: return
        // The menu is GONE until it is opened, and a GONE view is never measured: opening it is what puts it on screen.
        menu.javaClass.getMethod("open", View::class.java).invoke(menu, root)
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val stage = findStage(menu)
        val design = (stage as ViewGroup).getChildAt(0)
        val d = ctx.resources.displayMetrics.density
        val stageScale = if (stage is TvStage) stage.scaleFor(w, d) else (stage as PageFit).scale
        println("MENUPROBE host=" + stage.javaClass.simpleName + " window=" + w + "x" + h + " density=" + d +
            " design=" + design.measuredWidth + "x" + design.measuredHeight +
            " hostScale=" + stageScale +
            " pxPerUnit=" + (stageScale * d) +
            " drawnW=" + (design.measuredWidth * stageScale))
        // The panel is the menu's own dp-sized column: its width in px tells the same story a second way.
        val panel = (design as ViewGroup).getChildAt(0)
        println("MENUPROBE panelPx=" + panel.width + " panelUnits=" + (panel.width / d))
    }

    private fun findMenu(v: View): View? {
        if (v.javaClass.simpleName == "SideMenu") return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findMenu(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun findStage(v: View): View {
        if (v is TvStage || v is PageFit) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) {
            val c = findStage(v.getChildAt(i))
            if (c is TvStage || c is PageFit) return c
        }
        return v
    }
}
