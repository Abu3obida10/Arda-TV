package com.uobidah.madridtv.screendetails

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.H2hMeeting
import com.uobidah.madridtv.contracts.LiveStatus
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A past meeting's date is written the way the page writes every date, not as the first ten characters of a timestamp. */
class H2hDateTest {

    private fun rows(vararg m: H2hMeeting) = DetailsModel.build(
        Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)),
        DataResult.Ok(Fixtures.fullDetails().copy(h2h = m.toList()))
    ).sections.filterIsInstance<SectionUi.H2h>().single()

    @Test fun aPastMeetingIsDatedInWords() {
        val r = rows(H2hMeeting("2025-11-29T17:30:00Z", "الدوري الإنجليزي الممتاز", "إيفرتون", "ليفربول", 1, 2))
        assertEquals("السبت 29 نوفمبر", r.rows.single().date)
        assertTrue(r.rows.single().date?.contains("2025") != true, "no ISO year on the page")
    }

    @Test fun anUnreadableDateIsLeftOutRatherThanPrintedRaw() {
        val r = rows(H2hMeeting("not-a-date", null, "إيفرتون", "ليفربول", 0, 0))
        assertEquals(null, r.rows.single().date)
    }

    @Test fun noMeetingsKeepsTheBlockAndSaysSo() {
        val r = rows()
        assertTrue(r.rows.isEmpty())
        assertEquals(Ar.H2H_ABSENT, r.absentNote)
    }
}
