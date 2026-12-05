package com.uobidah.madridtv.screendetails

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.designkit.PageFit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The page as he sees it on the first frame, not the settled one.
 *
 * Every other test in this module lays the page out, forces a full re-layout and lays it out twice more before it looks
 * at anything, so a page that draws nothing on its first traversal passes all of them. That is how a page whose rows are
 * built during layout shipped looking empty: by the third traversal it is fine, and nobody looks at the first.
 *
 * So: one measure, one layout, at his window, nothing forced afterwards, then the content must be there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1575dp-h728dp-land-260dpi")
class FirstFrameAtHisWindowTest {
    private val kickoff = 1_795_953_600_000L

    private fun texts(v: View, out: MutableList<TextView> = ArrayList()): List<TextView> {
        if (v is TextView) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    /** The page in the host the app puts it in, measured and laid out exactly once, the way a window does it. */
    private fun firstFrame(): Pair<DetailsScreen, PageFit> {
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
        return s to fit
    }

    @Test
    fun theGoalRowsAreOnThePageAfterOneMeasureAndOneLayout() {
        val (s, _) = firstFrame()
        val goal = texts(s).firstOrNull { it.text.toString().contains("\u0643\u0627\u0644\u0641\u0631\u062a \u0644\u0648\u064a\u0646") }
        assertNotNull("the goal row is not on the page after one traversal", goal)
        assertTrue("the goal row has no width after one traversal: " + goal!!.width, goal.width > 0)
    }

}
