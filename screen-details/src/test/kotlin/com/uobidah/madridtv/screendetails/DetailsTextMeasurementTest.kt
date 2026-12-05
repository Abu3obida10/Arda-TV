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

/**
 * The details page's own text, box against string, at his window through the real PageFit. The page was drawn 23 percent
 * too large until alpha.19, so anything on it that was tuned by eye before that was tuned against a wrong scale.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1575dp-h728dp-land-260dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DetailsTextMeasurementTest {
    private val kickoff = 1_795_953_600_000L

    private fun texts(v: View, out: MutableList<TextView> = ArrayList()): List<TextView> {
        if (v is TextView) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    @Test
    fun everyTextOnTheDetailsPageThatIsWiderThanItsBox() {
        val ctx = RuntimeEnvironment.getApplication()
        val s = DetailsScreen(ctx)
        s.open(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)))
        s.show(DataResult.Ok(Fixtures.fullDetails()), statsAsOfMs = kickoff, nowMs = kickoff + 100 * 60_000L)
        val fit = PageFit(ctx).apply { setContent(s, scrolls = true) }
        fit.measure(
            View.MeasureSpec.makeMeasureSpec(2560, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1183, View.MeasureSpec.EXACTLY)
        )
        fit.layout(0, 0, 2560, 1183)
        // A settled pass: the page has had its first traversal, so anything still without a width here is real.
        fit.measure(
            View.MeasureSpec.makeMeasureSpec(2560, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1183, View.MeasureSpec.EXACTLY)
        )
        fit.layout(0, 0, 2560, 1183)

        val all = texts(s)
        var over = 0
        var zero = 0
        var gone = 0
        for (t in all) {
            val str = t.text?.toString() ?: ""
            if (str.isBlank()) continue
            // A GONE subtree is not drawn, so it cannot be cut. The four this probe first flagged were all inside a
            // GONE LinearLayout, which is what a box of 0 and a box of -26 were telling me.
            var vis: View? = t
            var hidden = false
            while (vis != null) { if (vis.visibility != View.VISIBLE) { hidden = true; break }; vis = vis.parent as? View }
            if (hidden) { gone++; continue }
            val box = (t.width - t.paddingLeft - t.paddingRight).toFloat()
            val needed = t.paint.measureText(str)
            val ell = t.layout?.getEllipsisCount(0) ?: 0
            if (needed - box > 0.5f) {
                over++
                println("DETAILBOX OVER text=\"" + str + "\" box=" + box + " needed=" + needed + " over=" + (needed - box) + " ellipsis=" + ell + " w=" + t.width + " h=" + t.height + " vis=" + t.visibility)
                var anc: View? = t
                var depth = 0
                while (anc != null && depth < 8) {
                    println("DETAILBOX   anc" + depth + " " + anc.javaClass.simpleName + " " + anc.width + "x" + anc.height + " vis=" + anc.visibility + " tag=" + anc.tag)
                    anc = anc.parent as? View
                    depth++
                }
            } else if (Math.abs(needed - box) <= 0.5f) zero++
        }
        println("DETAILBOX total=" + all.size + " over=" + over + " fittedToTheBox=" + zero + " gone=" + gone + " pageW=" + s.measuredWidth + " pageH=" + s.measuredHeight + " scale=" + fit.scale)
    }
}
