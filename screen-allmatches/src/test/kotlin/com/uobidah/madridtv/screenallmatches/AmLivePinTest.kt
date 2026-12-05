package com.uobidah.madridtv.screenallmatches

import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchDay
import org.junit.Assert.assertEquals
import org.junit.Test

/** A live match is what the viewer came for: it goes first on today, and nowhere else changes. */
class AmLivePinTest {

    private fun day(): MatchDay = MatchDay(
        Samples.TODAY,
        listOf(
            Samples.card("early", Samples.ms(Samples.TODAY, 18), "الأهلي", "الزمالك"),
            Samples.card("mid", Samples.ms(Samples.TODAY, 20), "ريال مدريد", "برشلونة"),
            Samples.card(
                "late", Samples.ms(Samples.TODAY, 22), "ليفربول", "مانشستر يونايتد",
                live = Samples.live("late", LiveStatus.LIVE, 1, 0, "63'")
            )
        )
    )

    @Test
    fun aLiveMatchComesFirstOnTodayEvenWhenItKicksOffLate() {
        val state = AmState(days = listOf(day()), today = Samples.TODAY, tab = AmTab.TODAY)
        val rows = AmRows.rowsForTab(state, emptySet(), Samples.cairo, Samples.nowMs)
        assertEquals(listOf("late", "early", "mid"), rows.map { it.matchKey })
    }

    @Test
    fun thePublisherOrderIsUntouchedOnTheScheduleTab() {
        val state = AmState(days = listOf(day()), today = Samples.TODAY, tab = AmTab.SCHEDULE)
        val rows = AmRows.rowsForTab(state, emptySet(), Samples.cairo, Samples.nowMs)
        assertEquals(listOf("early", "mid", "late"), rows.map { it.matchKey })
    }
}
