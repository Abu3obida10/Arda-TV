package com.uobidah.madridtv.screenallmatches

import android.app.Application
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.designkit.Digits
import com.uobidah.madridtv.designkit.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * A read that fails never takes the screen away from him. What is already drawn stays, and the bar says the read failed
 * and how old the cards are. A screen that was never fed says it has no days, which is then true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmKeepDaysTest {
    private val d = Harness.tv

    private fun make(clock: () -> Long = { Samples.nowMs }): AllMatchesScreen {
        RuntimeEnvironment.setQualifiers("+" + d.qualifiers)
        RuntimeEnvironment.setFontScale(1f)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        return AllMatchesScreen(ctx, Samples.cairo, clock = clock)
    }

    private fun ok(days: List<MatchDay> = Samples.days()) = DataResult.Ok(days)
    private fun fail() = DataResult.Failure<List<MatchDay>>(FailureReason.OFFLINE, "boom", null, null)

    private fun notice(s: View): TextView? = Harness.byTag(s, "notice")
    private fun count(s: View): String = Digits.toLatin(Harness.byTag<TextView>(s, "count")!!.text.toString())

    @Test fun aFailedReadKeepsTheCardsAndSaysHowOldTheyAre() {
        val s = make()
        s.bind(ok(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        val cards = Harness.byPrefix(s, "card:").size
        val countBefore = count(s)
        assertTrue("the feed drew nothing to keep", cards > 0)

        s.bind(fail(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        assertEquals("a failed read took the cards away", cards, Harness.byPrefix(s, "card:").size)
        assertEquals("a failed read changed the count", countBefore, count(s))
        val n = notice(s)
        assertNotNull("a failed read said nothing", n)
        val text = n!!.text.toString()
        assertTrue("the bar does not say the read failed: [$text]", text.contains(s.context.getString(R.string.am_err_offline)))
        assertTrue("the bar does not say the cards are old: [$text]", text.contains(s.context.getString(R.string.am_old_data)))
        assertTrue("the bar does not say when they last arrived: [$text]", text.contains("آخر تحديث"))
        assertEquals("the bar is not the failure bar", Palette.liveSoft, (n.background as ColorDrawable).color)

        // A second failure in a row changes nothing and still does not empty the screen.
        s.bind(fail(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        assertEquals(cards, Harness.byPrefix(s, "card:").size)
    }

    @Test fun aGoodReadAfterAFailureClearsTheBarAndKeepsTheCards() {
        val s = make()
        s.bind(ok(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        val cards = Harness.byPrefix(s, "card:").size
        s.bind(fail(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        s.bind(ok(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        assertEquals(cards, Harness.byPrefix(s, "card:").size)
        val n = notice(s)
        if (n != null) assertTrue("the bar outlived the failure: [${n.text}]", !n.text.toString().contains(s.context.getString(R.string.am_err_offline)))
    }

    @Test fun aScreenThatWasNeverFedSaysItHasNoDaysAndSaysWhy() {
        val s = make()
        s.bind(fail(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        val empty = Harness.byTag<TextView>(s, "empty")
        assertNotNull("a screen with no days drew no message", empty)
        assertEquals(s.context.getString(R.string.am_no_days), empty!!.text.toString())
        assertNotNull("a failed first read said nothing", notice(s))
        assertEquals("0", Digits.toLatin(count(s)).filter { it.isDigit() })
    }

    @Test fun theHeaderStaysTheClockDateWhenNoDayMatchesIt() {
        // The box says 5 December; the feed he was served stops at 4 December. Today has no day, and the header must
        // still say today, not the last day the feed carries.
        val at = LocalDate.parse("2026-12-05").atTime(9, 46).atZone(Samples.cairo).toInstant().toEpochMilli()
        val s = make(clock = { at })
        val feed = listOf("2026-11-29", "2026-12-03", "2026-12-04").map { date ->
            MatchDay(date, listOf(Samples.card("k-$date", Samples.ms(date, 18), "الأهلي", "الزمالك")))
        }
        s.bind(ok(feed), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        assertEquals("5/12", Digits.toLatin(Harness.byTag<TextView>(s, "subtitle")!!.text.toString()).filter { it.isDigit() || it == '/' })
        val empty = Harness.byTag<TextView>(s, "empty")
        assertNotNull("today has no day and the screen said nothing", empty)
        assertEquals(s.context.getString(R.string.am_empty_day), empty!!.text.toString())
        assertEquals("0", Digits.toLatin(count(s)).filter { it.isDigit() })
        Harness.byTag<View>(s, "tab:SCHEDULE")!!.performClick()
        Harness.settle(s, d)
        assertEquals("the schedule lost the days it does have", 3, Harness.byPrefix(s, "card:").size)
    }
}
