package com.uobidah.madridtv.screenallmatches

import android.app.Application
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.MatchDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The screen is bound once per change. A bind that would draw the same thing leaves the tree alone, a crest that
 * arrives later lands in place, a changed feed keeps his scroll position, nothing is drawn before the first bind, and
 * the day on the header is the selected tab's day, read from the clock when the screen is drawn.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmBindTest {
    private val d = Harness.tv

    private fun make(clock: () -> Long = { Samples.nowMs }, crests: AmCrests? = null): AllMatchesScreen {
        RuntimeEnvironment.setQualifiers("+" + d.qualifiers)
        RuntimeEnvironment.setFontScale(1f)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        return AllMatchesScreen(ctx, Samples.cairo, clock = clock, crests = crests)
    }

    private fun ok(days: List<MatchDay> = Samples.days()) = DataResult.Ok(days)

    private fun scroller(s: View): ScrollView = Harness.byTag<View>(s, "scroll") as ScrollView

    @Test fun nothingIsClaimedBeforeTheFirstBind() {
        val s = make()
        Harness.settle(s, d)
        assertNull("an unbound screen drew an empty notice", Harness.byTag<View>(s, "empty"))
        s.bind(ok(emptyList()), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        assertNotNull("a feed with no days says so", Harness.byTag<View>(s, "empty"))
    }

    @Test fun aBindThatWouldDrawTheSameThingLeavesTheTreeAlone() {
        val s = make()
        s.bind(ok(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        val first = scroller(s)
        val body = first.getChildAt(0)
        repeat(3) { s.bind(ok(), Samples.favourites, AmLayout.LIST); Harness.settle(s, d) }
        assertSame("the scroller was rebuilt by an identical bind", first, scroller(s))
        assertSame("the rows were rebuilt by an identical bind", body, scroller(s).getChildAt(0))
    }

    @Test fun aCrestThatArrivesLaterIsPutInPlaceWithoutARebuild() {
        var have = false
        val art = ColorDrawable(Color.WHITE)
        val s = make(crests = AmCrests { if (have) art else null })
        s.bind(ok(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        val slot = Harness.byTag<ImageView>(s, "crest:al-ahly") ?: error("no crest slot for al-ahly")
        assertEquals(View.GONE, slot.visibility)
        val first = scroller(s)
        have = true
        s.bind(ok(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        assertSame("a crest pass rebuilt the screen", first, scroller(s))
        assertSame(slot, Harness.byTag<ImageView>(s, "crest:al-ahly"))
        assertEquals(View.VISIBLE, slot.visibility)
        assertSame(art, slot.drawable)
    }

    @Test fun aChangedFeedRebuildsAndKeepsTheScrollPosition() {
        val s = make()
        s.bind(ok(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        scroller(s).scrollTo(0, 200)
        val before = scroller(s).scrollY
        assertTrue("the list is too short to scroll in this harness", before > 0)
        val changed = Samples.days().map { day -> MatchDay(day.date, day.cards.drop(1)) }
        s.bind(ok(changed), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        assertEquals("a changed feed threw him back to the top", before, scroller(s).scrollY)
    }

    @Test fun theHeaderDateIsTheSelectedDayWhateverTheFirstListedDayIs() {
        val s = make()
        // The first listed day is days later than every tab, so a header that took the list's first day would show it.
        val late = listOf(MatchDay("2026-12-20", Samples.stressDay("2026-12-20").cards))
        s.bind(ok(late), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        for ((tab, want) in listOf(AmTab.TODAY to "4/12", AmTab.TOMORROW to "5/12", AmTab.YESTERDAY to "3/12", AmTab.TWO_DAYS_AGO to "2/12")) {
            Harness.byTag<View>(s, "tab:${tab.name}")!!.performClick()
            Harness.settle(s, d)
            val sub = Harness.byTag<TextView>(s, "subtitle")!!.text.toString()
            val latin = com.uobidah.madridtv.designkit.Digits.toLatin(sub)
            assertTrue("${tab.name}: header says [$sub], want $want", latin.contains(want))
        }
    }

    @Test fun todayIsReadFromTheClockWhenTheScreenIsDrawn() {
        var now = Samples.ms("2026-12-04", 20)
        val s = make(clock = { now })
        s.bind(ok(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        assertTrue(com.uobidah.madridtv.designkit.Digits.toLatin(Harness.byTag<TextView>(s, "subtitle")!!.text.toString()).contains("4/12"))
        now = Samples.ms("2026-12-05", 9)
        Harness.byTag<View>(s, "tab:${AmTab.TOMORROW.name}")!!.performClick()
        Harness.settle(s, d)
        assertTrue("the header did not follow the clock", com.uobidah.madridtv.designkit.Digits.toLatin(Harness.byTag<TextView>(s, "subtitle")!!.text.toString()).contains("6/12"))
    }

    @Test fun todayTabShowsTodaysMatchesWhenTheZoneAndUtcAreOnDifferentDates() {
        // 23:30 UTC on the 4th is 01:30 on the 5th in Cairo. The feed keys its days in Cairo, so today is the 5th.
        val now = java.time.ZonedDateTime.of(2026, 12, 4, 23, 30, 0, 0, java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val s = make(clock = { now })
        s.bind(ok(), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        assertEquals(AmTab.TODAY, s.currentState.tab)
        assertEquals("2026-12-05", s.currentState.today)
        assertEquals("today's tab is empty", Samples.drawn("2026-12-05"), Harness.byPrefix(s, "card:").size)
    }
}
