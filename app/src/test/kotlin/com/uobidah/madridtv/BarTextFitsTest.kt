package com.uobidah.madridtv

import android.view.View
import android.widget.TextView
import com.uobidah.madridtv.adhkarui.AdhkarBannerView
import com.uobidah.madridtv.designkit.Type
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The two bars draw real strings from the bundle, not placeholders: the longest match the feed publishes, and the
 * adhkar line the controller writes. Each is measured at the width the home actually gives the bar (1280dp minus the two
 * 30dp side margins), and the check is the one that matters: the last line ends at the end of the string, so nothing is
 * dropped in silence, and every line is at or above the 16 sp floor.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-hdpi-notouch")
class BarTextFitsTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val d = ctx.resources.displayMetrics.density

    /** The home's own side margins, taken off the window the way MainActivity takes them. */
    private fun widthPx() = ((1280 - 60) * d).toInt()

    private fun measure(v: View) {
        val w = View.MeasureSpec.makeMeasureSpec(widthPx(), View.MeasureSpec.EXACTLY)
        val h = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        v.measure(w, h)
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
    }

    private fun assertWhole(t: TextView, what: String) {
        val l = t.layout ?: throw AssertionError("$what drew no layout at all")
        val sp = t.textSize / ctx.resources.displayMetrics.scaledDensity
        assertTrue("$what draws at ${sp}sp, under the ${Type.MIN}sp floor", sp >= Type.MIN - 0.5f)
        assertTrue("$what needs ${l.lineCount} lines and maxLines is ${t.maxLines}", l.lineCount <= t.maxLines)
        assertEquals("$what is cut: its last line ends before the end of the string", t.text.length, l.getLineEnd(l.lineCount - 1))
    }

    /** The longest body the match bar can be handed: the longest published pair in the bundle, with a late start's line. */
    @Test fun theLongestMatchBarFits() {
        val v = MatchBannerView(ctx)
        v.show("بدأت المباراة الآن", "جوهور دار التعظيم - دايجون هانا سيتزن\nمتأخرة دقيقتين عن موعدها")
        measure(v)
        assertWhole(v.title, "the match bar's title")
        assertWhole(v.body, "the match bar's body")
        assertWhole(v.hint, "the match bar's hint")
    }

    /** The longest line the adhkar bar writes: the missed note carries a clock, the title is the longer of the two kinds. */
    @Test fun theLongestAdhkarBarFits() {
        val v = AdhkarBannerView(ctx)
        v.show("أذكار المساء", "فاتك موعدها الذي كان في 11:47 م")
        measure(v)
        assertWhole(v.title, "the adhkar bar's title")
        assertWhole(v.body, "the adhkar bar's body")
        assertWhole(v.hint, "the adhkar bar's hint")
    }
}
