package com.uobidah.madridtv.screenallmatches

import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The schedule is built a day at a time, each day under its own heading, and a finished match in it carries its day.
 * Five days of 66 matches is about what the real schedule runs to: built whole, that is thousands of views.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmScheduleTest {
    private val d = Harness.tv

    private fun big(): List<MatchDay> = (0 until 5).map { i ->
        val date = java.time.LocalDate.parse(Samples.TODAY).plusDays(i - 3L).toString()
        MatchDay(date, (0 until 66).map { n ->
            Samples.card("k$i-$n", Samples.ms(date, 8 + n % 14, n % 60), "فريق $n", "منافس $n", hs = "h$n", aslug = "a$n",
                live = if (i < 3) Samples.live("k$i-$n", LiveStatus.FINISHED, 1, 0) else null)
        })
    }

    private fun open(layout: AmLayout): AllMatchesScreen {
        val s = Harness.screen(d, layout, result = DataResult.Ok(big()))
        Harness.byTag<View>(s, "tab:SCHEDULE")!!.performClick()
        Harness.settle(s, d)
        return s
    }

    private fun days(s: View): List<String> {
        val out = ArrayList<String>()
        Harness.walk(s) { v -> (v.tag as? String)?.takeIf { it.startsWith("day:") }?.let { out += it.removePrefix("day:") } }
        return out
    }

    @Test fun theScheduleIsNotBuiltWholeAndKeepsItsDayHeadings() {
        for (layout in AmLayout.values()) {
            val s = open(layout)
            val built = Harness.byPrefix(s, "card:").size
            assertTrue("${layout.name}: all 330 rows were built at once ($built)", built in 1..200)
            val shown = days(s)
            assertTrue("${layout.name}: no day heading", shown.isNotEmpty())
            assertEquals("${layout.name}: headings are out of order", shown.sorted(), shown)
            assertEquals("${layout.name}: the first day is not the first heading", big().first().date, shown.first())
            var views = 0; Harness.walk(s) { views++ }
            assertTrue("${layout.name}: $views views built up front", views < 3000)
        }
    }

    @Test fun scrollingToTheEndBuildsTheRestADayAtATime() {
        val s = open(AmLayout.LIST)
        val scroll = Harness.byTag<View>(s, "scroll") as ScrollView
        var last = Harness.byPrefix(s, "card:").size
        var rounds = 0
        while (rounds < 40) {
            scroll.scrollTo(0, scroll.getChildAt(0).height)
            Harness.settle(s, d)
            val now = Harness.byPrefix(s, "card:").size
            if (now == last) break
            last = now; rounds++
        }
        assertEquals("the whole schedule is reachable by scrolling", 330, last)
        assertEquals(big().map { it.date }, days(s))
        assertTrue("it took one step per day, not one jump", rounds >= 2)
    }

    @Test fun theHeaderCountIsTheWholeScheduleNotWhatIsBuilt() {
        val s = open(AmLayout.LIST)
        val count = Harness.byTag<TextView>(s, "count")!!.text.toString()
        assertTrue("count says [$count]", com.uobidah.madridtv.designkit.Digits.toLatin(count).contains("330"))
    }

    @Test fun aFinishedMatchCarriesItsDayInTheScheduleAndOnlyThere() {
        val s = open(AmLayout.LIST)
        val card = Harness.byTag<View>(s, "card:k0-0") ?: error("no card k0-0")
        val day = Harness.byTag<TextView>(card, "finishedDay")
        assertNotNull("a finished match in the schedule has no day", day)
        // k0 is three days before today, so it is written day/month, the form every other row already uses.
        assertEquals("1/12", com.uobidah.madridtv.designkit.Digits.toLatin(day!!.text.toString()))
        assertNotNull(Harness.byTag<View>(card, "phase"))
        val t = Harness.screen(d, AmLayout.LIST, result = DataResult.Ok(big()))
        Harness.byTag<View>(t, "tab:YESTERDAY")!!.performClick()
        Harness.settle(t, d)
        assertFalse("the day tab already says which day it is", Harness.byPrefix(t, "card:").any { Harness.byTag<View>(it, "finishedDay") != null })
    }
}
