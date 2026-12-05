package com.uobidah.madridtv.island

import com.uobidah.madridtv.contracts.*
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class IslandTest {
    private val cairo = ZoneId.of("Africa/Cairo")
    private val t0 = ZonedDateTime.of(2026, 12, 4, 21, 0, 0, 0, cairo).toInstant().toEpochMilli()
    private val fav = setOf("real-madrid")

    private fun live(status: LiveStatus = LiveStatus.LIVE, h: Int? = 2, a: Int? = 1, minute: String? = "67", stale: Boolean = false, read: Long = t0 - 20_000L, kickoff: Long = t0 - 4_000_000L) =
        LiveScore("k", null, "2026-12-04", kickoff, "ريال مدريد", "مانشستر", "دوري الأبطال", status, minute, h, a, null, null, null, null, "two_source_agree", null, read, stale)

    private fun card(live: LiveScore? = live(), home: String? = "real-madrid", away: String? = "man-utd", goals: List<Goal> = emptyList()) =
        MatchCard("k", live?.kickoffUtcMs ?: 0, "دوري الأبطال", null, "ريال مدريد", "مانشستر", home, away, null, null, live, goals, emptyList(), CommentatorState.UNKNOWN, null)

    private fun goal(side: Side = Side.HOME, state: GoalState = GoalState.CONFIRMED, added: Int? = 2) =
        Goal("بيلينغهام", side, 45, added, "goal", null, null, state)

    private fun ctl(now: () -> Long = { t0 }) = IslandController(now, cairo).also { it.favourites = fav }
    private fun ok(vararg c: MatchCard, cached: Boolean = false, age: Long = 0) = DataResult.Ok(c.toList(), cached, null, age)

    @Test fun liveScoreOfAFavouriteShowsWithItsMinute() {
        val s = ScoreLane.state(ok(card()), fav, t0, cairo)!!
        assertEquals(2, s.scoreHome); assertEquals("67", s.minute); assertFalse(s.offline); assertNull(s.lastReadText)
    }

    @Test fun otherTeamsNeverShow() {
        assertNull(ScoreLane.state(ok(card(home = "a", away = "b")), fav, t0, cairo))
        assertNull(ScoreLane.state(ok(card(home = null, away = null)), fav, t0, cairo))
    }

    @Test fun finishedOrScorelessIsAbsent() {
        assertNull(ScoreLane.state(ok(card(live(status = LiveStatus.FINISHED))), fav, t0, cairo))
        assertNull(ScoreLane.state(ok(card(live(h = null))), fav, t0, cairo))
        assertNull(ScoreLane.state(ok(card(live = null)), fav, t0, cairo))
    }

    @Test fun staleMinuteIsWithheldButScoreStays() {
        val s = ScoreLane.state(ok(card(live(stale = true))), fav, t0, cairo)!!
        assertNull(s.minute); assertEquals(1, s.scoreAway)
    }

    @Test fun cacheOlderThanFiveMinutesIsOfflineWithLastReadTime() {
        val read = ZonedDateTime.of(2026, 12, 4, 20, 40, 0, 0, cairo).toInstant().toEpochMilli()
        val s = ScoreLane.state(ok(card(live(read = read)), cached = true, age = 5 * 60_000L), fav, t0, cairo)!!
        assertTrue(s.offline); assertEquals("20:40", s.lastReadText); assertNull(s.minute)
        val fresh = ScoreLane.state(ok(card(), cached = true, age = 4 * 60_000L), fav, t0, cairo)!!
        assertFalse(fresh.offline)
    }

    @Test fun theLastReadTimeIsWrittenWithAColonAndLatinDigits() {
        val read = ZonedDateTime.of(2026, 12, 4, 20, 40, 0, 0, cairo).toInstant().toEpochMilli()
        val s = ScoreLane.state(ok(card(live(read = read)), cached = true, age = 5 * 60_000L), fav, t0, cairo)!!
        // No formatter stands between the clock and the string, so no device locale can change the colon or the digits.
        assertEquals("20:40", s.lastReadText)
        assertTrue(s.lastReadText!!.all { it.code < 128 })
    }

    @Test fun failureWithFallbackShowsLastScoreMarkedOffline() {
        val f = DataResult.Failure(FailureReason.OFFLINE, "no network", null, DataResult.Ok(listOf(card()), true, null, 9 * 60_000L))
        val s = ScoreLane.state(f, fav, t0, cairo)!!
        assertTrue(s.offline); assertEquals(2, s.scoreHome)
    }

    @Test fun failureWithNothingIsAbsentNotInvented() {
        assertNull(ScoreLane.state(DataResult.Failure(FailureReason.OFFLINE, "x"), fav, t0, cairo))
        assertNull(ScoreLane.state(null, fav, t0, cairo))
    }

    @Test fun aMatchCachedAsLiveHoursAgoIsDropped() {
        val old = card(live(kickoff = t0 - ScoreLane.MAX_LIVE_SPAN_MS - 1))
        assertNull(ScoreLane.state(DataResult.Failure(FailureReason.OFFLINE, "x", null, DataResult.Ok(listOf(old), true)), fav, t0, cairo))
    }

    @Test fun goalWinsThenExpiresIntoTheScore() {
        var now = t0
        val c = ctl { now }
        val k = card(goals = listOf(goal()))
        c.matches = ok(k)
        c.onEvent(LiveEvent.ScoreChanged("k", 1, 1, 2, 1), k)
        val g = c.state() as IslandState.Goal
        assertEquals("بيلينغهام", g.scorer); assertEquals("45+2", g.minute); assertEquals("ريال مدريد", g.scoringTeamName)
        now = t0 + IslandController.GOAL_ALERT_MS - 1
        assertTrue(c.state() is IslandState.Goal)
        now = t0 + IslandController.GOAL_ALERT_MS
        assertTrue(c.state() is IslandState.LiveScore)
    }

    @Test fun goalWithoutScorerKeepsOnlyWhatIsKnown() {
        val c = ctl(); val k = card()
        c.onEvent(LiveEvent.ScoreChanged("k", 1, 1, 2, 1), k)
        val g = c.state() as IslandState.Goal
        assertNull(g.scorer); assertNull(g.minute)
    }

    @Test fun unconfirmedCancelledAndOtherTeamsGiveNoAlert() {
        for (st in listOf(GoalState.UNCONFIRMED, GoalState.CANCELLED)) {
            val c = ctl(); val k = card(goals = listOf(goal(state = st)))
            c.onEvent(LiveEvent.ScoreChanged("k", 1, 1, 2, 1), k)
            assertNull(c.state())
        }
        val c = ctl(); val k = card(home = "a", away = "b")
        c.onEvent(LiveEvent.ScoreChanged("k", 1, 1, 2, 1), k)
        assertNull(c.state())
    }

    @Test fun aScoreThatDidNotRiseIsNotAGoal() {
        val c = ctl(); val k = card()
        c.onEvent(LiveEvent.ScoreChanged("k", 2, 1, 1, 1), k)
        c.onEvent(LiveEvent.StatusChanged("k", LiveStatus.UNKNOWN, LiveStatus.FINISHED), k)
        c.onEvent(LiveEvent.MinuteChanged("k", "66", "67"), k)
        assertNull(c.state())
    }

    @Test fun awayGoalNamesTheAwayTeam() {
        val c = ctl(); val k = card(goals = listOf(goal(Side.AWAY)))
        c.onEvent(LiveEvent.ScoreChanged("k", 2, 1, 2, 2), k)
        assertEquals("مانشستر", (c.state() as IslandState.Goal).scoringTeamName)
    }

    private val playing = PlaybackSnapshot("سورة الإخلاص", "مشاري العفاسي", 1000, 5000, true)
    private val times = PrayerTimes("04:50", "06:20", "11:55", "14:40", "17:15", "18:40", cairo.id, null, null)

    @Test fun audioOutranksPrayer() {
        val c = ctl { ZonedDateTime.of(2026, 12, 4, 14, 41, 0, 0, cairo).toInstant().toEpochMilli() }
        c.prayer = times
        assertTrue(c.state() is IslandState.PrayerNow)
        c.playback = playing
        assertTrue(c.state() is IslandState.Audio)
    }

    @Test fun liveScoreOutranksAudioWhenFresh() {
        val c = ctl(); c.playback = playing; c.matches = ok(card())
        assertTrue(c.state() is IslandState.LiveScore)
    }

    @Test fun audioIsBackgroundOnly() {
        val c = ctl(); c.playback = playing
        assertTrue(c.state() is IslandState.Audio)
        c.launcherInFront = true
        assertNull(c.state())
    }

    @Test fun prayerWindows() {
        fun at(h: Int, m: Int, s: Int = 0) = ZonedDateTime.of(2026, 12, 4, h, m, s, 0, cairo).toInstant().toEpochMilli()
        assertNull(PrayerLane.state(times, at(14, 24, 59), cairo))
        val soon = PrayerLane.state(times, at(14, 25), cairo) as IslandState.PrayerSoon
        assertEquals("العصر", soon.prayerName); assertEquals(15 * 60_000L, soon.remainingMs); assertEquals("14:40", soon.timeText)
        assertTrue(PrayerLane.state(times, at(14, 40), cairo) is IslandState.PrayerNow)
        assertTrue(PrayerLane.state(times, at(14, 44, 59), cairo) is IslandState.PrayerNow)
        assertNull(PrayerLane.state(times, at(14, 45), cairo))
        assertNull("sunrise is not a prayer", PrayerLane.state(times, at(6, 20), cairo))
        assertNull(PrayerLane.state(null, at(14, 40), cairo))
    }

    @Test fun unreadablePrayerTimeIsSkippedNotGuessed() {
        val bad = times.copy(asr = "--", dhuhr = "25:00")
        val now = ZonedDateTime.of(2026, 12, 4, 14, 40, 0, 0, cairo).toInstant().toEpochMilli()
        assertNull(PrayerLane.state(bad, now, cairo))
    }

    @Test fun geometryAndSizes() {
        assertEquals(listOf(40, 48, 56), IslandSize.values().map { it.restUnits })
        assertEquals(listOf(20f, 24f, 28f), IslandSize.values().map { it.textUnits })
        assertEquals(6 + 56 + 6 + 2, IslandGeometry.stackUnits(IslandSize.LARGE, true))
        for (s in IslandSize.values()) assertEquals(6, IslandGeometry.bodyUnits(s, true) - IslandGeometry.bodyUnits(s, false))
        assertEquals(IslandSize.SMALL, IslandSize.of(null))
        assertEquals(IslandSize.SMALL, IslandSize.of("huge"))
        assertEquals(IslandSize.LARGE, IslandSize.of("large"))
    }

    @Test fun nothingToShowIsNull() = assertNull(ctl().state())

    @Test fun kickoffAndFullTimeAreMomentsForFavouritesOnly() {
        var now = t0
        val c = ctl { now }; val k = card()
        c.onEvent(LiveEvent.StatusChanged("k", LiveStatus.NOT_STARTED, LiveStatus.LIVE), k)
        assertEquals(IslandState.Moment.Kind.KICKOFF, (c.state() as IslandState.Moment).kind)
        c.onEvent(LiveEvent.StatusChanged("k", LiveStatus.LIVE, LiveStatus.FINISHED), k)
        val m = c.state() as IslandState.Moment
        assertEquals(IslandState.Moment.Kind.FULL_TIME, m.kind); assertEquals(2, m.scoreHome)
        now = t0 + IslandController.GOAL_ALERT_MS
        assertNull(c.state())
        val o = ctl(); o.onEvent(LiveEvent.StatusChanged("k", LiveStatus.NOT_STARTED, LiveStatus.LIVE), card(home = "a", away = "b"))
        assertNull(o.state())
        o.onEvent(LiveEvent.StatusChanged("k", LiveStatus.UNKNOWN, LiveStatus.LIVE), k)
        assertNull(o.state())
    }
}
