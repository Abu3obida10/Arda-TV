package com.uobidah.madridtv.screendetails

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The lineups file carries no history, so a finished match has no lineup row - and it said "التشكيل غير متاح بعد", which
 * reads as "not yet" on a match that ended hours ago. The note now follows the match's state.
 */
class LineupNoteByStateTest {
    private val kickoff = 1_795_953_600_000L

    private fun note(status: LiveStatus, nowMs: Long): String {
        val ui = DetailsModel.build(
            Fixtures.card(Fixtures.live(status, 1, 2)),
            DataResult.Ok(Fixtures.fullDetails().copy(home = null, away = null)),
            nowMs = nowMs
        )
        val lineups = ui.sections.filterIsInstance<SectionUi.Lineups>().single()
        return lineups.home.absentNote ?: "no note"
    }

    @Test
    fun aFinishedMatchDoesNotSayNotYet() {
        assertEquals(Ar.LINEUP_UNAVAILABLE, note(LiveStatus.FINISHED, kickoff + 120 * 60_000L))
    }

    @Test
    fun aMatchThatHasNotKickedOffKeepsTheNotYetLine() {
        assertEquals(Ar.LINEUP_ABSENT, note(LiveStatus.NOT_STARTED, kickoff - 60 * 60_000L))
    }
}
