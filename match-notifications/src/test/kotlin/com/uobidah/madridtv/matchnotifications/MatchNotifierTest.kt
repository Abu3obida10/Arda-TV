package com.uobidah.madridtv.matchnotifications

import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.LiveScore
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MatchNotifierTest {
    private val kick = 1_800_000_000_000L
    private val min = 60_000L

    private fun live(key: String, st: LiveStatus, h: Int? = 0, a: Int? = 0, minute: String? = null,
                     minuteStale: Boolean = false) = LiveScore(
        key, null, "2026-12-04", kick, "ريال مدريد", "مانشستر يونايتد", "دوري أبطال أوروبا", st, minute, h, a,
        null, null, null, null, "two_source_agree", null, 0L, minuteStale
    )

    private fun card(key: String = "kA", home: String? = "ريال مدريد", comp: String? = "دوري أبطال أوروبا",
                     slugH: String? = "real-madrid", goals: List<Goal> = emptyList(),
                     round: String? = null) = MatchCard(
        key, kick, comp, round, home, "مانشستر يونايتد", slugH, "man-united", null, null,
        null, goals, emptyList(), CommentatorState.NOT_ANNOUNCED_YET, null
    )

    private fun goal(name: String, minute: Int, side: Side = Side.HOME, state: GoalState = GoalState.CONFIRMED) =
        Goal(name, side, minute, null, "normal", null, null, state)

    private class Rig(val s: NotificationSettings = FixedNotificationSettings(), val log: MomentLog = MemoryMomentLog()) {
        val n = MatchNotifier(s, log)
    }

    private fun Rig.at(now: Long, st: LiveStatus?, cards: List<MatchCard> = listOf(card()), fav: Set<String> = emptySet(),
                       watching: Boolean = false, h: Int? = 0, a: Int? = 0, minute: String? = null,
                       minuteStale: Boolean = false) =
        n.evaluate(cards, if (st == null) emptyList() else listOf(live("kA", st, h, a, minute, minuteStale)),
            fav, now, watching)

    @Test fun startFiresAtTheKickoffWhenTheFeedIsSilent() {
        val r = Rig()
        assertTrue(r.at(kick - 1, null).isEmpty())
        val m = r.at(kick, null).single()
        assertEquals(MomentKind.START, m.kind)
        assertNull(m.lateByMinutes)
        assertEquals("دوري أبطال أوروبا", m.competitionAr)
    }

    @Test fun aSlippedKickoffWaitsForTheFeedAndSaysHowLate() {
        val r = Rig()
        r.at(kick - min, LiveStatus.NOT_STARTED)
        assertTrue(r.at(kick + 1_000, LiveStatus.NOT_STARTED).isEmpty())
        assertTrue(r.at(kick + 11 * min, LiveStatus.NOT_STARTED).isEmpty())
        val m = r.at(kick + 12 * min, LiveStatus.LIVE).single()
        assertEquals(12, m.lateByMinutes)
    }

    @Test fun onTimeStartHasNoDelayLine() {
        val r = Rig()
        r.at(kick - min, LiveStatus.NOT_STARTED)
        assertNull(r.at(kick + 20_000, LiveStatus.LIVE).single().lateByMinutes)
    }

    @Test fun aStartTheFeedSawEarlyIsAnnouncedOnce() {
        val r = Rig()
        r.at(kick - 5 * min, LiveStatus.NOT_STARTED)
        assertEquals(1, r.at(kick - 4 * min, LiveStatus.LIVE).size)
        assertTrue(r.at(kick, LiveStatus.LIVE).isEmpty())
    }

    @Test fun neverRepeatsOnLaterTicksOrAfterARestart() {
        val log = MemoryMomentLog()
        val r = Rig(log = log)
        assertEquals(1, r.at(kick, LiveStatus.LIVE).size)
        assertTrue(r.at(kick + 1_000, LiveStatus.LIVE).isEmpty())
        val restarted = Rig(log = log)
        assertTrue(restarted.at(kick + 5 * min, LiveStatus.LIVE).isEmpty())
    }

    @Test fun tooLateToBeNewsIsSettledForGood() {
        val log = MemoryMomentLog()
        val r = Rig(log = log)
        assertTrue(r.at(kick + MatchNotifier.START_WINDOW_MS + 1, LiveStatus.LIVE).isEmpty())
        assertTrue(log.fired(MatchNotifier.key("kA", MomentKind.START)))
    }

    @Test fun aMatchFirstSeenFinishedIsNotAStartOrAnEnd() {
        val r = Rig()
        assertTrue(r.at(kick + 60_000, LiveStatus.FINISHED).isEmpty())
        assertTrue(r.at(kick + 61_000, LiveStatus.FINISHED).isEmpty())
    }

    @Test fun endCarriesTheScoreOnceAndOnlyAfterSeeingItLive() {
        val r = Rig()
        r.at(kick, LiveStatus.LIVE, h = 0, a = 0)
        // The whistle comes in the same read as the last goal, so that read carries both: a goal and the result. They are
        // two different alerts, and the test is about the end one - once, with the score it ended on.
        val atTheWhistle = r.at(kick + 105 * min, LiveStatus.FINISHED, h = 2, a = 1)
        assertEquals(1, atTheWhistle.count { it.kind == MomentKind.END })
        val m = atTheWhistle.first { it.kind == MomentKind.END }
        assertEquals(MomentKind.END, m.kind)
        assertEquals(2, m.scoreHome); assertEquals(1, m.scoreAway)
        assertEquals("ريال مدريد 2 - 1 مانشستر يونايتد", MomentText.score(m))
        assertTrue(r.at(kick + 106 * min, LiveStatus.FINISHED, h = 2, a = 1).isEmpty())
    }

    @Test fun aGoalIsAnnouncedFromTheScoreEvenWithNoGoalRows() {
        // The reviewer's case: a live card at 3-0 whose goal list is empty because match_center has not caught up.
        val r = Rig()
        assertTrue(r.at(kick + 5 * min, LiveStatus.LIVE, h = 0, a = 0).none { it.kind == MomentKind.GOAL })
        val m = r.at(kick + 32 * min, LiveStatus.LIVE, h = 3, a = 0, minute = "32").first { it.kind == MomentKind.GOAL }
        assertEquals(3, m.scoreHome)
        assertEquals(0, m.scoreAway)
        assertEquals("32", m.minuteAr)
        assertTrue(m.goals.isEmpty())
        assertTrue(r.at(kick + 33 * min, LiveStatus.LIVE, h = 3, a = 0).none { it.kind == MomentKind.GOAL },
            "the same 3-0 fired twice")
    }

    @Test fun aGoalStillFiresFromTheGoalRowsWhenTheScoreIsMissing() {
        // The rows are the fallback when the lane carries no score. Like the score path, the first sight of a match says
        // nothing - the count is recorded - and a goal is announced when the count grows. Here the rows grow by one.
        val r = Rig()
        r.n.evaluate(listOf(card(goals = listOf(goal("محمود صلاح", 15)))), listOf(live("kA", LiveStatus.LIVE, null, null)), emptySet(), kick, false)
        val grown = listOf(card(goals = listOf(goal("محمود صلاح", 15), goal("أشرف بنشرقي", 40, Side.AWAY))))
        val m = r.n.evaluate(grown, listOf(live("kA", LiveStatus.LIVE, null, null)), emptySet(), kick + 41 * min, false)
            .first { it.kind == MomentKind.GOAL }
        assertEquals("أشرف بنشرقي", m.lastScorerAr)
        assertEquals(2, m.goals.size)
    }

    @Test fun aResultFirstSeenAfterARestartStillSaysItself() {
        // A restart between the last goal and the whistle must not swallow the final result.
        val r = Rig()
        val m = r.at(kick + 120 * min, LiveStatus.FINISHED, h = 3, a = 0).single()
        assertEquals(MomentKind.END, m.kind)
        assertEquals(3, m.scoreHome)
        assertTrue(r.at(kick + 121 * min, LiveStatus.FINISHED, h = 3, a = 0).isEmpty(), "the result fired twice")
    }

    @Test fun anOldFinishedMatchIsNotAnnouncedAsFreshNews() {
        val r = Rig()
        assertTrue(r.at(kick + 6 * 60 * min, LiveStatus.FINISHED, h = 2, a = 1).isEmpty())
    }

    @Test fun anAbsentScoreStaysAbsent() {
        val r = Rig()
        r.at(kick, LiveStatus.LIVE, h = null, a = null)
        val m = r.at(kick + 100 * min, LiveStatus.FINISHED, h = null, a = null).single()
        assertNull(m.scoreHome)
        assertNull(MomentText.score(m))
        assertEquals("ريال مدريد - مانشستر يونايتد", MomentText.body(m))
    }

    @Test fun aMatchOutsideTheBundleIsNeverConsidered() {
        val r = Rig()
        // the live file has kB, the bundle (his tournaments) does not
        val out = r.n.evaluate(listOf(card("kA")), listOf(live("kB", LiveStatus.LIVE)), emptySet(), kick, false)
        assertTrue(out.none { it.matchKey == "kB" })
    }

    @Test fun favouritesOnlyNarrowsToHisTeams() {
        val only = FixedNotificationSettings(favoritesOnly = true)
        assertTrue(Rig(only).at(kick, LiveStatus.LIVE, fav = setOf("al-ahly")).isEmpty())
        assertEquals(1, Rig(only).at(kick, LiveStatus.LIVE, fav = setOf("real-madrid")).size)
        assertEquals(1, Rig(only).at(kick, LiveStatus.LIVE, fav = setOf("man-united")).size)
    }

    @Test fun everySwitchOffMeansNoAlertOfThatKind() {
        assertTrue(Rig(FixedNotificationSettings(enabled = false)).at(kick, LiveStatus.LIVE).isEmpty())
        assertTrue(Rig(FixedNotificationSettings(onStart = false)).at(kick, LiveStatus.LIVE).isEmpty())
        val r = Rig(FixedNotificationSettings(onEnd = false))
        r.at(kick, LiveStatus.LIVE)
        assertTrue(r.at(kick + 100 * min, LiveStatus.FINISHED).isEmpty())
    }

    @Test fun aFullScreenStreamHoldsTheMomentAndNeverReplaysIt() {
        val r = Rig()
        assertTrue(r.at(kick + 20_000, LiveStatus.LIVE, watching = true).isEmpty())
        assertTrue(r.at(kick + 60_000, LiveStatus.LIVE, watching = false).isEmpty(), "leaving the player replays nothing")
        val on = Rig(FixedNotificationSettings(whileWatching = true))
        assertEquals(1, on.at(kick + 20_000, LiveStatus.LIVE, watching = true).size)
    }

    @Test fun missingNamesMeanNoBannerRatherThanAGuess() {
        val r = Rig()
        val noNames = card(home = null)
        assertTrue(r.n.evaluate(listOf(noNames), emptyList(), emptySet(), kick, false).isEmpty())
    }

    @Test fun absentCompetitionIsLeftOut() {
        val r = Rig()
        val m = r.n.evaluate(listOf(card(comp = null)), emptyList(), emptySet(), kick, false).single()
        assertNull(m.competitionAr)
    }

    @Test fun wordsOfALateStart() {
        val late = Moment("k|START", MomentKind.START, "k", "أ", "ب", null, lateByMinutes = 12)
        assertEquals("انطلقت المباراة", MomentText.title(late))
        assertEquals("متأخرة 12 دقيقة عن موعدها", MomentText.lateLine(12))
        assertEquals("متأخرة دقيقتين عن موعدها", MomentText.lateLine(2))
        assertEquals("متأخرة 5 دقائق عن موعدها", MomentText.lateLine(5))
        assertEquals("انطلقت المباراة الآن", MomentText.title(late.copy(lateByMinutes = null)))
        assertEquals("انتهت المباراة", MomentText.title(late.copy(kind = MomentKind.END)))
    }

    @Test fun aStartCarriesTheKickoffAndBothSlugsAndNoGoals() {
        val m = Rig().at(kick, LiveStatus.LIVE).single()
        assertEquals(kick, m.kickoffUtcMs)
        assertEquals("real-madrid", m.homeSlug)
        assertEquals("man-united", m.awaySlug)
        assertTrue(m.goals.isEmpty())
        assertNull(m.lastScorerAr)
        assertNull(m.assisterNameAr)
        assertNull(m.minuteAr)
    }

    @Test fun anEndCarriesBothSlugsTheCompetitionAndTheScorers() {
        val cards = listOf(card(goals = listOf(goal("محمود صلاح", 15), goal("أشرف بنشرقي", 32, Side.AWAY))))
        val r = Rig()
        r.n.evaluate(cards, listOf(live("kA", LiveStatus.LIVE)), emptySet(), kick, false)
        val atTheWhistle = r.n.evaluate(cards, listOf(live("kA", LiveStatus.FINISHED, 2, 1)), emptySet(), kick + 105 * min, false)
        // The last goal and the whistle arrive in one read: take the end, which is what this test is about.
        assertEquals(1, atTheWhistle.count { it.kind == MomentKind.END })
        val m = atTheWhistle.first { it.kind == MomentKind.END }
        assertEquals("real-madrid", m.homeSlug)
        assertEquals("man-united", m.awaySlug)
        assertEquals("دوري أبطال أوروبا", m.competitionAr)
        assertEquals(2, m.goals.size)
        assertEquals("أشرف بنشرقي", m.lastScorerAr)
        assertEquals(15, m.goals.first().minute)
        assertEquals(Side.AWAY, m.goals.last().side)
        assertEquals(2, m.scoreHome); assertEquals(1, m.scoreAway)
    }

    @Test fun theRoundTravelsWithTheMomentAndStaysAbsentWhenTheBundleHasNone() {
        val withRound = Rig().n.evaluate(listOf(card(round = "دور الـ16")), emptyList(), emptySet(), kick, false).single()
        assertEquals("دور الـ16", withRound.roundAr)
        assertNull(Rig().at(kick, LiveStatus.LIVE).single().roundAr)
    }

    @Test fun aCancelledGoalIsNeverShownAsAScorer() {
        val cards = listOf(card(goals = listOf(goal("محمود صلاح", 15), goal("طاهر محمد طاهر", 84, state = GoalState.CANCELLED))))
        val r = Rig()
        r.n.evaluate(cards, listOf(live("kA", LiveStatus.LIVE)), emptySet(), kick, false)
        val atTheWhistle = r.n.evaluate(cards, listOf(live("kA", LiveStatus.FINISHED, 1, 0)), emptySet(), kick + 100 * min, false)
        assertEquals(1, atTheWhistle.count { it.kind == MomentKind.END })
        val m = atTheWhistle.first { it.kind == MomentKind.END }
        assertEquals(1, m.goals.size)
        assertEquals("محمود صلاح", m.lastScorerAr)
    }

    @Test fun theMinuteComesFromTheFeedAndIsWithheldWhenStale() {
        val r = Rig()
        r.at(kick - min, LiveStatus.NOT_STARTED)
        assertEquals("37'", r.at(kick + 3 * min, LiveStatus.LIVE, minute = "37'").single().minuteAr)
        val stale = Rig()
        stale.at(kick - min, LiveStatus.NOT_STARTED)
        assertNull(stale.at(kick + 3 * min, LiveStatus.LIVE, minute = "37'", minuteStale = true).single().minuteAr)
    }
}
