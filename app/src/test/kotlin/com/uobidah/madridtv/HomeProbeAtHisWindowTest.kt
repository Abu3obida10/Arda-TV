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
 * The home, drawn in a window of his size - 2559x1183 at density 1.625, which is 1575dp x 728dp - and read back from
 * whichever host draws it. Prints one line: the host, the surface it gives the page, the scale, and the pixels per
 * design unit that scale works out to. Design size is 1.625 px per unit; anything above that is drawn too large.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w1575dp-h728dp-260dpi")
class HomeProbeAtHisWindowTest {
    private val ctx = RuntimeEnvironment.getApplication()

    @Test
    fun theHomeAtHisWindow() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = a.findViewById<ViewGroup>(android.R.id.content)
        val w = ctx.resources.displayMetrics.widthPixels
        val h = ctx.resources.displayMetrics.heightPixels
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)

        val host = find(root)
        val page = (host as ViewGroup).getChildAt(0)
        val scale = when (host) {
            is TvStage -> host.scaleFor(w, h, ctx.resources.displayMetrics.density)
            is PageFit -> host.scale
            else -> -1f
        }
        // The home draws itself inside the host: its own design size and its own scale are the other half of the answer.
        fun field(name: String): Float = try {
            page.javaClass.getDeclaredField(name).apply { isAccessible = true }.getFloat(page)
        } catch (e: Exception) { -1f }
        val innerScale = field("scale")
        val designW = field("designW")
        val designH = field("designH")
        val density = ctx.resources.displayMetrics.density
        println("HOMEPROBE host=" + host.javaClass.simpleName + " window=" + w + "x" + h +
            " density=" + density +
            " pageW=" + page.measuredWidth + " pageH=" + page.measuredHeight +
            " hostScale=" + scale + " innerScale=" + innerScale +
            " design=" + designW + "x" + designH +
            " drawnPxPerUnit=" + (scale * innerScale * density) +
            " drawnW=" + (page.measuredWidth * scale))
    }

    private fun find(v: View): View {
        if (v is TvStage || v is PageFit) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) {
            val c = find(v.getChildAt(i))
            if (c is TvStage || c is PageFit) return c
        }
        return v
    }
}
