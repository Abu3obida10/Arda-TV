package com.uobidah.madridtv.screenhome

import com.uobidah.madridtv.contracts.*
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A goal belongs to the side it was scored for, and a card's club scorers are the goals of whichever side the club is on.
 *
 * The club-side fix decided that side from the match's own slugs and names, so a card the join found by name still knew
 * which club was home. The scorers must follow that same answer and nothing else. Read off the favourite instead, and a
 * Coventry goal is printed under Manchester United's name, which is the mirror of the bug that fix closed.
 */
class ScorersFollowTheClubSideTest {
    private val now = 1_796_000_000_000L
    private val hour = 3_600_000L
    private val key = "2026-12-05|15:00|manchester-united|coventry-city"
    private val united = "\u0645\u0627\u0646\u0634\u0633\u062A\u0631 \u064A\u0648\u0646\u0627\u064A\u062A\u062F"
    private val coventry = "\u0643\u0648\u0641\u0646\u062A\u0631\u064A \u0633\u064A\u062A\u064A"

    private fun goal(name: String, side: Side, min: Int) = Goal(name, side, min, null, "goal", null, null, GoalState.CONFIRMED)

    private fun card() = MatchCard(
        key, now + hour, "x", "x", united, coventry, "manchester-united", "coventry-city", "1", "2", null,
        listOf(goal("\u0628\u0631\u0648\u0646\u0648 \u0641\u0631\u0646\u0627\u0646\u062F\u064A\u0632", Side.HOME, 12), goal("\u0647\u0627\u062C\u064A \u0631\u0627\u064A\u062A", Side.AWAY, 30), goal("\u0631\u0627\u0634\u0641\u0648\u0631\u062F", Side.AWAY, 70)),
        emptyList(), CommentatorState.NOT_ANNOUNCED_YET, null, "confirmed"
    )

    private fun cardFor(favName: String, favSlug: String): CardModel = HomeModelBuilder.build(HomeInput(
        nowMs = now, tzOffsetMinutes = 120,
        favourites = listOf(Favourite(favSlug, favName)),
        matches = DataResult.Ok(listOf(MatchDay("2026-12-05", listOf(card())))),
        prayer = DataResult.Failure(FailureReason.OFFLINE, "x"),
        weather = DataResult.Failure(FailureReason.OFFLINE, "x"),
        favouriteFixtures = listOf(FavFixture(key, united, coventry, now + hour, "x"))
    )).cards.single()

    /** The club is the away side here, so its scorers are the away goals and the opponent's are the home ones. */
    @Test fun aClubOnTheAwaySideTakesTheAwayGoals() {
        val c = cardFor(coventry, "cov")
        assertEquals(listOf("\u0647\u0627\u062C\u064A \u0631\u0627\u064A\u062A", "\u0631\u0627\u0634\u0641\u0648\u0631\u062F"), c.clubScorers.map { it.name })
        assertEquals(listOf("\u0628\u0631\u0648\u0646\u0648 \u0641\u0631\u0646\u0627\u0646\u062F\u064A\u0632"), c.oppScorers.map { it.name })
    }

    @Test fun aClubOnTheHomeSideTakesTheHomeGoals() {
        val c = cardFor(united, "man_utd")
        assertEquals(listOf("\u0628\u0631\u0648\u0646\u0648 \u0641\u0631\u0646\u0627\u0646\u062F\u064A\u0632"), c.clubScorers.map { it.name })
        assertEquals(listOf("\u0647\u0627\u062C\u064A \u0631\u0627\u064A\u062A", "\u0631\u0627\u0634\u0641\u0648\u0631\u062F"), c.oppScorers.map { it.name })
    }
}
