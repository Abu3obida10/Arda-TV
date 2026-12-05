package com.uobidah.madridtv.screendetails

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.H2hMeeting
import com.uobidah.madridtv.contracts.Side
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertTrue

/**
 * A past meeting is one line: date, home name, score, away name. Home is on the right, away on the left, so the number
 * a reader pairs with a name is the one next to it. That pairing is decided by the bidi run, not by the order of the
 * characters in the string, so it is measured on the laid-out text: the position of each digit, not a render.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class H2hRowDirectionTest {

    private val nothing = object : DetailsImages {
        override fun crest(side: Side, header: HeaderUi) = null
        override fun playerPhoto(playerId: String?, playerName: String, imageUrl: String) = null
    }

    private fun h2hLine(homeGoals: Int, awayGoals: Int): TextView {
        RuntimeEnvironment.setQualifiers("w1575dp-h728dp-land-260dpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        val d = Fixtures.bareDetails().copy(
            h2h = listOf(H2hMeeting("2026-01-02T00:00:00Z", "كأس", "إيفرتون", "ليفربول", homeGoals, awayGoals))
        )
        val ui = DetailsModel.build(Fixtures.card(), DataResult.Ok(d))
        val v = DetailsView(ctx)
        v.bind(ui, nothing)
        repeat(2) {
            v.measure(View.MeasureSpec.makeMeasureSpec(2560, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1183, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, 2560, 1183)
        }
        var found: TextView? = null
        fun walk(x: View) {
            if (found != null) return
            if (x is TextView && x.visibility == View.VISIBLE && x.text.contains(" - ") && x.text.contains("إيفرتون")) found = x
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v)
        return found ?: throw AssertionError("no head-to-head line on the page")
    }

    @Test fun theHomeGoalsSitNextToTheHomeName() {
        val tv = h2hLine(2, 1)
        val t = tv.text.toString()
        val L = tv.layout
        val scoreAt = t.indexOf("2 - 1")
        val xHomeName = L.getPrimaryHorizontal(t.indexOf("إيفرتون"))
        val xAwayName = L.getPrimaryHorizontal(t.indexOf("ليفربول"))
        val xHomeDigit = L.getPrimaryHorizontal(scoreAt)
        val xAwayDigit = L.getPrimaryHorizontal(scoreAt + 4)
        println("LINE=$t")
        println("xHomeName=$xHomeName xAwayName=$xAwayName xHomeDigit=$xHomeDigit xAwayDigit=$xAwayDigit")
        assertTrue(xHomeName > xAwayName, "home name is on the right: home=$xHomeName away=$xAwayName")
        assertTrue(xHomeDigit > xAwayDigit, "home goals sit next to the home name: home=$xHomeDigit away=$xAwayDigit")
    }
}
