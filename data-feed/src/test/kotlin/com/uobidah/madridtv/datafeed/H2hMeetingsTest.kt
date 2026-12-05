package com.uobidah.madridtv.datafeed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The published match_stats.json carries h2h meetings in camelCase: dateUtc, homeGoals, awayGoals, statusNote. The
 * parser read only the older snake_case shape, so every meeting lost its date, Mapping dropped it, and the details
 * page said "لا توجد مواجهات سابقة منشورة" for a match the file carries six meetings for.
 *
 * These tests parse the real published rows, not a hand-written fixture. The camelCase fixture is the single
 * published row for الفيحاء × الفتح copied verbatim out of the 2026-12-05 publish; the snake_case fixture is the
 * older published copy already in the tree, kept so a cached or reverted producer still reads.
 */
class H2hMeetingsTest {
    private fun res(n: String) = H2hMeetingsTest::class.java.getResourceAsStream("/real/$n")!!.readBytes().toString(Charsets.UTF_8)

    private val key = "2026-12-05|12:15|al-fayha-fc|al-fateh-sc"

    @Test
    fun thePublishedCamelCaseRowYieldsItsSixMeetings() {
        val feed = assertNotNull(FeedParsers.matchStats(res("match_stats_20261205_fayha_fateh.json")).value)
        val m = feed.matches.single { it.matchKey == key }
        val h2h = assertNotNull(m.h2h, "h2h block is missing for $key")
        assertEquals(6, h2h.meetings.size, "meeting count for $key")

        val first = h2h.meetings.first()
        val firstDate = assertNotNull(first.dateUtcMs, "first meeting has no date: every meeting would be dropped from the page")
        assertEquals("2026-01-25T17:30:00.000Z", IsoTime.format(firstDate), "first meeting date")
        assertEquals(2, first.homeGoals, "first meeting home goals")
        assertEquals(0, first.awayGoals, "first meeting away goals")
        assertEquals("الفيحاء", first.home)
        assertEquals("الفتح", first.away)
        assertEquals("الدوري السعودي", first.competition)

        // every meeting keeps its date, which is the field that decides whether it reaches the page at all
        assertTrue(h2h.meetings.all { it.dateUtcMs != null }, "a meeting in the published row has no readable date")
    }

    @Test
    fun thePageEntryKeepsAllSixMeetings() {
        val feed = assertNotNull(FeedParsers.matchStats(res("match_stats_20261205_fayha_fateh.json")).value)
        val entry = assertNotNull(Mapping.statsEntries(feed)[key], "no stats entry for $key")
        assertEquals(6, entry.h2h.size, "meetings reaching the page for $key")

        val first = entry.h2h.first()
        assertEquals("2026-01-25T17:30:00.000Z", first.dateUtc)
        assertEquals(2, first.homeGoals)
        assertEquals(0, first.awayGoals)
    }

    @Test
    fun theOlderSnakeCasePublishStillParses() {
        val feed = assertNotNull(FeedParsers.matchStats(res("match_stats.json")).value)
        val withH2h = feed.matches.filter { (it.h2h?.meetings?.size ?: 0) == 6 }
        assertTrue(withH2h.isNotEmpty(), "the older published copy no longer parses six meetings")
        val first = assertNotNull(withH2h.first().h2h).meetings.first()
        assertNotNull(first.dateUtcMs, "snake_case meeting lost its date")
        assertNotNull(first.homeGoals, "snake_case meeting lost its home goals")
        assertNotNull(first.awayGoals, "snake_case meeting lost its away goals")
    }
}
