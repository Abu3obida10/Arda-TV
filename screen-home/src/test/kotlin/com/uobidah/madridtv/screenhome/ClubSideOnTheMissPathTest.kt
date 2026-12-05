package com.uobidah.madridtv.screenhome

import com.uobidah.madridtv.contracts.*
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * When the join finds a club's match by name or by key, the favourite's slug is not the match's slug, and the card used to
 * call the club the away side every time. The club and the opponent came out swapped on any home match. Both sides are
 * checked here, from names the match itself carries.
 */
class ClubSideOnTheMissPathTest {
    private val now = 1_796_000_000_000L
    private val hour = 3_600_000L
    private val key = "2026-12-05|15:00|manchester-united|coventry-city"
    private val united = "\u0645\u0627\u0646\u0634\u0633\u062A\u0631 \u064A\u0648\u0646\u0627\u064A\u062A\u062F"
    private val coventry = "\u0643\u0648\u0641\u0646\u062A\u0631\u064A \u0633\u064A\u062A\u064A"

    private fun card() = MatchCard(
        key, now + hour, "x", "x", united, coventry, "manchester-united", "coventry-city", "1", "2", null, emptyList(),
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

    @Test fun aHomeClubFoundByNameIsStillTheHomeSide() {
        val c = cardFor(united, "man_utd")
        assertEquals(united, c.clubName)
        assertEquals(coventry, c.oppName)
    }

    @Test fun anAwayClubFoundByNameIsStillTheAwaySide() {
        val c = cardFor(coventry, "cov")
        assertEquals(coventry, c.clubName)
        assertEquals(united, c.oppName)
    }
}
