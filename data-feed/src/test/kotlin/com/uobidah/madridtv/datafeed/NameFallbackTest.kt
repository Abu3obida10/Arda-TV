package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.CommentatorState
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

/**
 * A published row can arrive without the commentator's state, without the channel source status and without the
 * kickoff's display string. None of those is a match: the row is kept and those fields stay empty. Dropping the row
 * hid 17 of the 67 rows published for 2026-12-06.
 */
class DetailsAreNotRequiredTest {
    @Test fun aRowWithNoCommentatorStateIsStillAMatch() {
        val json = """{"schema":2,"updated":"2026-12-06T01:50:16Z","matches":[{
          "match_key":"2026-12-06|13:00|ys:10017|ys:1583","date":"2026-12-06",
          "kickoff_utc":"2026-12-06T11:00:00Z","home":"الأهلي","away":"الزمالك"}]}"""
        val p = BroadcastParser.parse(json)
        val row = p.value!!.first.single()
        assertEquals("2026-12-06|13:00|ys:10017|ys:1583", row.matchKey)
        assertEquals(CommentatorState.UNKNOWN, row.commentatorState)
        assertEquals("", row.status)
        // kickoff_utc was published, so the display string is computed from it, never guessed.
        assertEquals("11:00", row.kickoffGmt)
    }

    @Test fun aRowWithNoStatusIsStillAMatch() {
        val json = """{"schema":2,"matches":[{"match_key":"k1","date":"2026-12-06","kickoff_utc":"2026-12-06T11:00:00Z",
          "home":"الأهلي","away":"الزمالك","commentator_state":"announced"}]}"""
        val row = BroadcastParser.parse(json).value!!.first.single()
        assertEquals("", row.status)
        assertEquals(CommentatorState.ANNOUNCED, row.commentatorState)
    }

    @Test fun kickoffGmtIsComputedFromThePublishedUtc() {
        val json = """{"schema":2,"matches":[{"match_key":"k2","date":"2026-12-06","kickoff_utc":"2026-12-06T18:45:00Z",
          "home":"أ","away":"ب","status":"confirmed","commentator_state":"confirmed"}]}"""
        val row = BroadcastParser.parse(json).value!!.first.single()
        assertEquals("18:45", row.kickoffGmt)
    }

    @Test fun kickoffUtcIsComputedFromThePublishedGmt() {
        val json = """{"schema":2,"matches":[{"match_key":"k3","date":"2026-12-06","kickoff_gmt":"18:45",
          "home":"أ","away":"ب"}]}"""
        val row = BroadcastParser.parse(json).value!!.first.single()
        assertEquals(java.time.Instant.parse("2026-12-06T18:45:00Z").toEpochMilli(), row.kickoffUtcMs)
    }

    @Test fun aRowWithNeitherKickoffKeepsZero() {
        val json = """{"schema":2,"matches":[{"match_key":"k4","date":"2026-12-06","home":"أ","away":"ب"}]}"""
        val row = BroadcastParser.parse(json).value!!.first.single()
        assertEquals(0L, row.kickoffUtcMs)
        assertEquals("", row.kickoffGmt)
    }
}
