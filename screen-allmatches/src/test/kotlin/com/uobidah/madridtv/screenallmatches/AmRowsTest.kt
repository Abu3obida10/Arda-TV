package com.uobidah.madridtv.screenallmatches

import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmRowsTest {
    private val cairo = Samples.cairo
    private val now = Samples.nowMs
    private fun card(key: String) = Samples.stressDay(Samples.TODAY).cards.first { it.matchKey == key }
    private fun row(key: String, favs: Set<String> = emptySet(), nowMs: Long = now) =
        AmRows.build(card(key), favs, cairo, nowMs, Samples.TODAY)

    @Test fun notStartedHasNoScoreNotZeroZero() {
        val r = row("m2")
        assertNull(r.scoreHome); assertNull(r.scoreAway); assertEquals(AmPhase.NOT_STARTED, r.phase)
    }

    @Test fun finishedAndLiveShowScore() {
        assertEquals(2 to 2, row("m3").let { it.scoreHome to it.scoreAway })
        assertEquals(5 to 4, row("m1").let { it.scoreHome to it.scoreAway })
    }

    @Test fun noLiveRowMeansNoScore() {
        val r = AmRows.build(Samples.card("x", 1, "أ", "ب"), emptySet(), cairo, now)
        assertNull(r.scoreHome); assertEquals(AmPhase.UNKNOWN, r.phase)
    }

    @Test fun aStaleMinuteIsWithheld() {
        assertEquals("75'", row("m1").minuteText)
        assertNull("the source clock is stale, so no minute", row("m5").minuteText)
    }

    @Test fun duplicateBroadcastLinesAreMergedAndNoSourceIsNamed() {
        val r = row("m1")
        assertEquals(listOf("بي إن سبورت 1 HD - عصام الشوالي", "أون تايم سبورتس - خالد الغندور", "الكأس HD"), r.broadcastLines)
        assertTrue(r.broadcastUncertain)
        assertFalse(row("m3").broadcastUncertain)
    }

    @Test fun theNotAnnouncedNoteDisappearsAfterKickoff() {
        val c = card("m2")
        assertEquals(AmNote.NOT_ANNOUNCED, AmRows.build(c, emptySet(), cairo, c.kickoffUtcMs - 1).note)
        assertEquals(AmNote.NONE, AmRows.build(c, emptySet(), cairo, c.kickoffUtcMs + 1).note)
        assertEquals(CommentatorState.NOT_ANNOUNCED_YET, c.commentatorState)
    }

    @Test fun anUnknownKickoffAndNamesStayAbsent() {
        val r = row("m4")
        assertNull(r.timeText); assertNull(r.homeName); assertNull(r.awayName); assertNull(r.homeSlug); assertNull(r.competition)
        assertEquals(AmNote.NO_BROADCAST_INFO, r.note)
    }

    @Test fun kickoffIsTheZonesClock() {
        assertEquals("18:00", row("m1").timeText)
        assertEquals("22:00", row("m8").timeText)
    }

    @Test fun favouritesAreMatchedBySlug() {
        val r = row("m1", setOf("zamalek"))
        assertFalse(r.homeFavourite); assertTrue(r.awayFavourite)
        assertFalse(row("m4", setOf("", "null")).homeFavourite)
    }

    @Test fun theFavouritesFilterKeepsOnlyFavouriteMatches() {
        val day = Samples.stressDay(Samples.TODAY)
        val all = AmRows.rowsFor(day, setOf("al-ahly"), false, cairo, now)
        val fav = AmRows.rowsFor(day, setOf("al-ahly"), true, cairo, now)
        assertEquals(6, all.size); assertEquals(listOf("m1"), fav.map { it.matchKey })
        assertTrue(AmRows.rowsFor(day, emptySet(), true, cairo, now).isEmpty())
        assertTrue(AmRows.rowsFor(null, emptySet(), false, cairo, now).isEmpty())
    }

    @Test fun rowsAreInKickoffOrder() {
        val rows = AmRows.rowsFor(Samples.stressDay(Samples.TODAY), emptySet(), false, cairo, now)
        assertEquals(listOf("m6", "m1", "m2", "m3", "m5", "m8"), rows.map { it.matchKey })
    }

    @Test fun aRowWithoutBothTeamsIsNotDrawn() {
        assertTrue("no team at all", row("m4").isEmpty)
        assertTrue("a time and a league without teams is not a match", row("m7").isEmpty)
        assertFalse("one known team is still a match", row("m6").isEmpty)
    }

    @Test fun anEmptyDayHasNoRows() =
        assertTrue(AmRows.rowsFor(MatchDay("d", emptyList()), emptySet(), false, cairo, now).isEmpty())

    @Test fun todayShowsOnlyTodaysRows() {
        val s = AmState(days = Samples.days(), today = Samples.TODAY, tab = AmTab.TODAY)
        val rows = AmRows.rowsForTab(s, emptySet(), cairo, now)
        assertEquals(6, rows.size)
        assertTrue(rows.all { it.date == Samples.TODAY })
    }

    @Test fun anotherTabShowsThatDay() {
        val s = AmState(days = Samples.days(), today = Samples.TODAY, tab = AmTab.TOMORROW)
        val rows = AmRows.rowsForTab(s, emptySet(), cairo, now)
        assertEquals(6, rows.size)
        assertTrue(rows.all { it.date == Samples.TOMORROW })
    }

    @Test fun theScheduleShowsEveryListedDayInDateOrder() {
        val s = AmState(days = Samples.days(), today = Samples.TODAY, tab = AmTab.SCHEDULE)
        val rows = AmRows.rowsForTab(s, emptySet(), cairo, now)
        assertEquals(24, rows.size)
        assertEquals(rows.map { it.date }, rows.map { it.date }.sorted())
        assertEquals(
            listOf(Samples.YESTERDAY, Samples.TODAY, Samples.TOMORROW, Samples.IN_TWO_DAYS),
            rows.map { it.date }.distinct()
        )
    }

    @Test fun aTabWithoutAListedDayIsEmpty() {
        val s = AmState(days = listOf(Samples.stressDay(Samples.TODAY)), today = Samples.TODAY, tab = AmTab.TOMORROW)
        assertTrue(AmRows.rowsForTab(s, emptySet(), cairo, now).isEmpty())
    }

    @Test fun everyRowCarriesItsOwnDay() {
        val s = AmState(days = Samples.days(), today = Samples.TODAY, tab = AmTab.SCHEDULE)
        val rows = AmRows.rowsForTab(s, emptySet(), cairo, now)
        val expected = listOf(Samples.YESTERDAY, Samples.TODAY, Samples.TOMORROW, Samples.IN_TWO_DAYS).flatMap { d -> List(6) { d } }
        assertEquals(expected, rows.map { it.date })
    }

    @Test fun theLiveTokenIsUsedForLiveMatches() {
        assertEquals(AmPhase.LIVE, row("m1").phase)
        assertEquals(AmPhase.FINISHED, row("m3").phase)
        assertEquals(AmPhase.NOT_STARTED, row("m2").phase)
        assertNull("nothing before kickoff", row("m2").minuteText)
        assertEquals(LiveStatus.LIVE, card("m1").live?.status)
    }
}
