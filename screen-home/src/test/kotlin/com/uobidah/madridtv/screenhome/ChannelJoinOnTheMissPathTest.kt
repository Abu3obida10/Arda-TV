package com.uobidah.madridtv.screenhome

import com.uobidah.madridtv.contracts.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The club's match is found even when the favourite's slug does not match the card's, which is the case that printed "لسه"
 * under القناة on all three of his cards while match_channels.json carried بي إن سبورت 1/3/2 on the very same match keys.
 *
 * This test goes red if the join is wrong in either direction: the slug here is deliberately different, so the card can
 * only be found by its Arabic name or by the published match key, and the favourites file carries a fixture with the same
 * key but no channel, so a fallback to that file shows up as a null channel instead of passing quietly.
 */
class ChannelJoinOnTheMissPathTest {
    private val now = 1_796_000_000_000L
    private val hour = 3_600_000L
    private val key = "2026-12-05|15:00|manchester-united|coventry-city"

    private fun card() = MatchCard(
        key, now + hour, "الدوري الإنجليزي الممتاز", "الجولة 15", "مانشستر يونايتد", "كوفنتري سيتي",
        "manchester-united", "coventry-city", "1", "2", null, emptyList(),
        listOf(ChannelPair("\u0628\u064A \u0625\u0646 \u0633\u0628\u0648\u0631\u062A 1", null, null, Origin.YS, setOf(Origin.YS), null, 1)),
        CommentatorState.NOT_ANNOUNCED_YET, null, "confirmed"
    )

    private fun input() = HomeInput(
        nowMs = now,
        tzOffsetMinutes = 120,
        // The slug is the app's own short form, never the card's: this is the miss path.
        favourites = listOf(Favourite("man_utd", "\u0645\u0627\u0646\u0634\u0633\u062A\u0631 \u064A\u0648\u0646\u0627\u064A\u062A\u062F")),
        matches = DataResult.Ok(listOf(MatchDay("2026-12-05", listOf(card())))),
        prayer = DataResult.Failure(FailureReason.OFFLINE, "x"),
        weather = DataResult.Failure(FailureReason.OFFLINE, "x"),
        // The same fixture as the favourites file publishes it: right key, no channel of its own.
        favouriteFixtures = listOf(FavFixture(key, "\u0645\u0627\u0646\u0634\u0633\u062A\u0631 \u064A\u0648\u0646\u0627\u064A\u062A\u062F", "\u0643\u0648\u0641\u0646\u062A\u0631\u064A \u0633\u064A\u062A\u064A", now + hour, "\u0627\u0644\u062F\u0648\u0631\u064A"))
    )

    @Test
    fun thePublishedChannelSurvivesAFavouriteWhoseSlugDoesNotMatch() {
        val card = HomeModelBuilder.build(input()).cards.single()
        assertEquals("the card must come from the match, not from the favourites file", "\u0628\u064A \u0625\u0646 \u0633\u0628\u0648\u0631\u062A 1", card.channel)
        assertNull("the feed announced no commentator, so none is drawn", card.commentator)
        assertEquals("the opponent comes from the match, not from the fixture fallback", "\u0643\u0648\u0641\u0646\u062A\u0631\u064A \u0633\u064A\u062A\u064A", card.oppName)
    }
}
