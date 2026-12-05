package com.uobidah.madridtv.datafeed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Real favorites_fixtures.json of 2026-12-04 (resource favorites_1204.json). */
class BestKnownKickoffTest {
    private val feed = FeedParsers.favorites(BestKnownKickoffTest::class.java.getResourceAsStream("/real/favorites_1204.json")!!.readBytes().toString(Charsets.UTF_8)).value!!
    private fun state(date: String, home: String) = FavoriteState.of(feed.matches.first { it.date == date && it.home.contains(home) })
    private fun ms(s: String) = IsoTime.parse(s)!!

    @Test fun realMadridDec13MajorityBeatsFilgoalMidnight() {
        val s = state("2026-12-13", "ريال")
        assertFalse(s.kickoffSettled)
        assertEquals(ms("2026-12-13T20:00:00Z"), s.bestKnownKickoffMs) // 3 of 4 say 20:00; FilGoal's 00:00 is the minority
    }
    @Test fun alAhlyDec14IsHeldAndPrintsNoTime() {
        val s = state("2026-12-14", "الأهلي")
        assertTrue(s.kickoffHeld); assertNull(s.bestKnownKickoffMs)
    }
    @Test fun settledFixturesHaveNoHold() { assertFalse(state("2026-12-05", "مانشستر").kickoffHeld) }

    private fun fx(src: Map<String, String>) = feed.matches.first().copy(kickoffSources = src, kickoffOutlier = null)
    private fun z(d: String, hhmm: String) = ms("${d}T${hhmm}:00Z")
    /** The 5 unconfirmed rows of kickoff_map generated_at 2026-12-04T19:35:51Z: FilGoal value vs the one other source. Expected = the lane's pick (earliest). */
    @Test fun noMajorityTakesEarliestOnTheLanesFiveRows() {
        val rows = listOf(
            Triple("2026-12-05", "13:00" to "12:00", "12:00"), Triple("2026-12-05", "18:15" to "13:30", "13:30"),
            Triple("2026-12-05", "13:45" to "14:15", "13:45"), Triple("2026-12-05", "16:00" to "16:30", "16:00"),
            Triple("2026-12-06", "21:00" to "19:00", "19:00"))
        for ((d, v, want) in rows) assertEquals(z(d, want), FavoriteState.bestKnown(fx(mapOf("filgoal" to "${d}T${v.first}:00Z", "arbkoora" to "${d}T${v.second}:00Z"))), "$d $v")
    }
    /** The 7 corrected_from_filgoal rows: two agreeing sources against FilGoal. */
    @Test fun twoAgreeingSourcesBeatFilgoal() {
        val rows = listOf(Triple("2026-12-04", "13:00", "13:15"), Triple("2026-12-04", "13:45", "15:00"), Triple("2026-12-04", "16:00", "15:30"), Triple("2026-12-05", "16:00", "13:00"),
            Triple("2026-12-05", "12:30", "19:45"), Triple("2026-12-05", "19:00", "20:00"), Triple("2026-12-07", "13:20", "13:40"))
        for ((d, fg, win) in rows) assertEquals(z(d, win), FavoriteState.bestKnown(fx(mapOf("filgoal" to "${d}T$fg:00Z", "fotmob" to "${d}T$win:00Z", "arbkoora" to "${d}T$win:00Z"))), "$d")
        assertNull(FavoriteState.bestKnown(fx(emptyMap())))
    }
}
