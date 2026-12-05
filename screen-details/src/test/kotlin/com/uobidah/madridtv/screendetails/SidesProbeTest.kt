package com.uobidah.madridtv.screendetails

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.designkit.PageFit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Which side the home team is actually drawn on, and which direction the header row resolved to. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1575dp-h728dp-land-260dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SidesProbeTest {
    @Test
    fun whichSideIsHome() {
        val ctx = RuntimeEnvironment.getApplication()
        val s = DetailsScreen(ctx)
        val k = 1_795_953_600_000L
        s.open(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)))
        s.show(DataResult.Ok(Fixtures.fullDetails()), statsAsOfMs = k, nowMs = k + 100 * 60_000L)
        val fit = PageFit(ctx).apply { setContent(s, scrolls = true) }
        fit.measure(View.MeasureSpec.makeMeasureSpec(2560, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1183, View.MeasureSpec.EXACTLY))
        fit.layout(0, 0, 2560, 1183)

        fun all(v: View, out: MutableList<TextView> = ArrayList()): List<TextView> {
            if (v is TextView) out += v
            if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), out)
            return out
        }
        val texts = all(s)
        val everton = texts.firstOrNull { it.text.toString() == "إيفرتون" }
        val liverpool = texts.firstOrNull { it.text.toString() == "ليفربول" }
        fun x(t: TextView?): Int { if (t == null) return -1; var p = 0; var v: View? = t; while (v != null && v !== s) { p += v.left; v = v.parent as? View }; return p }
        val row = everton?.parent as? View
        println("SIDES evertonX=" + x(everton) + " liverpoolX=" + x(liverpool) +
            " rowDir=" + (row?.layoutDirection ?: -9) + " viewDir=" + s.layoutDirection +
            " rtlConst=" + View.LAYOUT_DIRECTION_RTL + " ltrConst=" + View.LAYOUT_DIRECTION_LTR +
            " scoreText=" + texts.firstOrNull { it.text.toString() == "1 - 2" }?.let { x(it) })
    }
}
