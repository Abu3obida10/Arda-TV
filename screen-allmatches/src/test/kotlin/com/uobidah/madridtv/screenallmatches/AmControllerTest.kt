package com.uobidah.madridtv.screenallmatches

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmControllerTest {
    @Test fun aFreshScreenIsTodayTableWithNoFilter() {
        val s = AmState()
        assertEquals(AmTab.TODAY, s.tab); assertEquals(AmLayout.LIST, s.layout); assertFalse(s.favouritesOnly)
    }

    @Test fun eachTabResolvesToItsDay() {
        assertEquals("2026-12-04", AmController.dateFor(AmTab.TODAY, "2026-12-04"))
        assertEquals("2026-12-05", AmController.dateFor(AmTab.TOMORROW, "2026-12-04"))
        assertEquals("2026-12-03", AmController.dateFor(AmTab.YESTERDAY, "2026-12-04"))
        assertEquals("2026-12-02", AmController.dateFor(AmTab.TWO_DAYS_AGO, "2026-12-04"))
        assertNull("the schedule has no single day", AmController.dateFor(AmTab.SCHEDULE, "2026-12-04"))
    }

    @Test fun tabsCrossAMonthAndAYear() {
        assertEquals("2027-01-01", AmController.dateFor(AmTab.TOMORROW, "2026-12-31"))
        assertEquals("2028-02-29", AmController.dateFor(AmTab.TOMORROW, "2028-02-28"))
        assertEquals("2026-11-30", AmController.dateFor(AmTab.YESTERDAY, "2026-12-01"))
    }

    @Test fun offsetCountsWholeDaysAcrossTheYearEnd() {
        assertEquals(0, AmController.offset("2026-12-04", "2026-12-04"))
        assertEquals(1, AmController.offset("2027-01-01", "2026-12-31"))
        assertEquals(-2, AmController.offset("2026-12-30", "2027-01-01"))
        assertNull(AmController.offset("not-a-date", "2026-12-04"))
    }

    @Test fun tabLayoutAndFilterAreRemembered() {
        var s = AmController.reduce(AmState(), AmEvent.DaysChanged(Samples.days(), Samples.TODAY))
        s = AmController.reduce(s, AmEvent.SelectTab(AmTab.SCHEDULE))
        s = AmController.reduce(s, AmEvent.SetLayout(AmLayout.COMPACT))
        s = AmController.reduce(s, AmEvent.ToggleFavouritesOnly)
        assertEquals(AmTab.SCHEDULE, s.tab); assertEquals(AmLayout.COMPACT, s.layout); assertTrue(s.favouritesOnly)
        s = AmController.reduce(s, AmEvent.ToggleFavouritesOnly)
        assertFalse(s.favouritesOnly)
    }

    @Test fun backTurnsOffTheFilterFirst() {
        var s = AmController.reduce(AmState(), AmEvent.DaysChanged(Samples.days(), Samples.TODAY))
        s = AmController.reduce(s, AmEvent.SelectTab(AmTab.SCHEDULE))
        s = AmController.reduce(s, AmEvent.ToggleFavouritesOnly)
        val r = AmController.back(s)
        assertTrue(r.consumed); assertFalse(r.state.favouritesOnly); assertEquals(AmTab.SCHEDULE, r.state.tab)
    }

    @Test fun backReturnsToTodayFromAnyOtherTab() {
        var s = AmController.reduce(AmState(), AmEvent.SelectTab(AmTab.TWO_DAYS_AGO))
        s = AmController.reduce(s, AmEvent.SetLayout(AmLayout.LIST))
        val r = AmController.back(s)
        assertTrue(r.consumed); assertEquals(AmTab.TODAY, r.state.tab)
        assertEquals("the direction is not a level", AmLayout.LIST, r.state.layout)
    }

    @Test fun backAtTheFirstLevelIsNotConsumed() {
        val s = AmController.reduce(AmState(), AmEvent.DaysChanged(Samples.days(), Samples.TODAY))
        val r = AmController.back(s)
        assertFalse(r.consumed); assertEquals(s, r.state)
    }
}
