package com.uobidah.madridtv.screendetails

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone
import kotlin.math.abs

/**
 * The score sits between two crest boxes and must be symmetric about the centre of the row: the gap from the away
 * digit to the left crest box equals the gap from the home digit to the right crest box, to the pixel. Measured on the
 * laid-out views, not on a render, because ink bounding boxes exaggerate a narrow glyph like 1.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScoreSymmetryTest {

    private val images = object : DetailsImages {
        override fun crest(side: com.uobidah.madridtv.contracts.Side, header: HeaderUi) = null
        override fun playerPhoto(playerId: String?, playerName: String, imageUrl: String) = null
    }

    private fun all(v: View, out: MutableList<View> = ArrayList()): List<View> {
        out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), out)
        return out
    }

    private fun gap(home: Int, away: Int, w: Int, h: Int): Pair<Int, Int> {
        RuntimeEnvironment.setQualifiers("w${w / 2}dp-h${h / 2}dp-land-640dpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        val s = DetailsScreen(ctx, images, TimeZone.getTimeZone("Africa/Cairo"))
        s.open(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, home, away)))
        s.show(DataResult.Ok(Fixtures.fullDetails().copy(scoreHome = home, scoreAway = away)))
        repeat(3) {
            s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            s.layout(0, 0, w, h)
            all(s).forEach { it.forceLayout() }
        }
        fun shown(v: View): Boolean {
            var p: View? = v
            while (p != null) { if (p.visibility != View.VISIBLE) return false; if (p === s) return true; p = p.parent as? View }
            return false
        }
        val views = all(s).filter { shown(it) && it.width > 0 }
        // Absolute x of a view in the screen.
        fun x(v: View): Int { var p = v; var x = 0; while (p !== s) { x += p.left; p = p.parent as View }; return x }
        val cells = views.filter { it.tag == "scoreCell" }.sortedBy { x(it) }
        val slots = views.filter { (it.tag as? String)?.startsWith("crestSlot") == true }.sortedBy { x(it) }
        assertEquals("two score cells", 2, cells.size)
        assertEquals("two crest slots", 2, slots.size)
        val awayView = cells.first()          // RTL: away is on the left
        val homeView = cells.last()
        val awaySlot = slots.first()
        val homeSlot = slots.last()
        println("DBG home=$home away=$away | awaySlot x=${x(awaySlot)} w=${awaySlot.width} | awayDigit x=${x(awayView)} w=${awayView.width} | homeDigit x=${x(homeView)} w=${homeView.width} | homeSlot x=${x(homeSlot)} w=${homeSlot.width}")
        val leftGap = x(awayView) - (x(awaySlot) + awaySlot.width)
        val rightGap = x(homeSlot) - (x(homeView) + homeView.width)
        return leftGap to rightGap
    }

    @Test fun theScoreIsSymmetricAboutTheCentre() {
        for ((w, h) in listOf(2560 to 1183, 1920 to 1080)) {
            val (left, right) = gap(1, 2, w, h)
            assertEquals("at ${w}x$h the two gaps are equal: left $left right $right", 0, abs(left - right))
        }
    }

    @Test fun aTwoDigitScoreStillFitsItsCell() {
        val (left, right) = gap(10, 2, 2560, 1183)
        assertEquals("a 10 does not widen one side: left $left right $right", 0, abs(left - right))
    }
}
