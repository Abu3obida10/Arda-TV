package com.uobidah.madridtv.datafeed

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Two rows in the published feed carry an empty home_name_ar / away_name_ar while "home" / "away" name the club
 * (الأهلي × بريميرو دي أغوستو and شباب الأهلي × العين, both 2026-11-29). A blank Arabic name made the card, the
 * details page and the alert fall back to "الفريق" / "الضيف" on a match the feed could name.
 */
class NameFallbackTest {
    private fun row(homeAr: String?, awayAr: String?) = """
        {"schema":2,"updated_at":"2026-12-06T01:41:27Z","matches":[{
          "match_key":"2026-11-29|16:00|ys:101605|ys:101667","date":"2026-11-29","kickoff_gmt":"16:00",
          "kickoff_utc":"2026-11-29T14:00:00Z","home":"الأهلي","away":"بريميرو دي أغوستو",
          ${if (homeAr == null) "" else "\"home_name_ar\":\"$homeAr\","}
          ${if (awayAr == null) "" else "\"away_name_ar\":\"$awayAr\","}
          "status":"confirmed","commentator_state":"none"}]}
    """.trimIndent()

    @Test fun emptyArabicNamesFallBackToTheRowsOwnNames() {
        val r = BroadcastParser.parse(row(null, null)).value!!.first.single()
        assertEquals("الأهلي", r.homeNameAr)
        assertEquals("بريميرو دي أغوستو", r.awayNameAr)
    }

    @Test fun blankArabicNamesFallBackToo() {
        val r = BroadcastParser.parse(row("", "  ")).value!!.first.single()
        assertEquals("الأهلي", r.homeNameAr)
        assertEquals("بريميرو دي أغوستو", r.awayNameAr)
    }

    @Test fun aPresentArabicNameAlwaysWins() {
        val r = BroadcastParser.parse(row("الأهلي المصري", "بريميرو دي أغوستو")).value!!.first.single()
        assertEquals("الأهلي المصري", r.homeNameAr)
    }
}
