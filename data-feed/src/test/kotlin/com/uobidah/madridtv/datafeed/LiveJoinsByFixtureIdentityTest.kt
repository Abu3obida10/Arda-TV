package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.BroadcastRow
import com.uobidah.madridtv.contracts.LiveScore
import com.uobidah.madridtv.contracts.LiveStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * match_live and match_channels write match_key in different shapes and share no key at all, so the string join finds
 * nothing and every card's live score is null. The identity is the same fact in both files: the date and the two
 * ysscores club ids. The string key stays as the first path, for a feed that ever goes back to one shape.
 */
class LiveJoinsByFixtureIdentityTest {

    private fun row() = BroadcastRow(
        matchKey = "2026-11-29|01:30|ys:867280|ys:1427963", date = "2026-11-29", kickoffGmt = "01:30",
        kickoffUtcMs = 1_796_000_000_000L, competitionAr = "الدوري المصري", roundAr = null,
        home = "الأهلي", away = "بيراميدز", homeEn = null, awayEn = null, homeNameAr = "الأهلي", awayNameAr = "بيراميدز",
        homeSlug = "al-ahly", awaySlug = "pyramids", homeAliases = emptyList(), awayAliases = emptyList(),
        fotmobMatchId = null, fotmobHomeId = null, fotmobAwayId = null, filgoalId = null,
        ysMatchId = null, ysChampionshipId = null, status = "confirmed",
        commentatorState = com.uobidah.madridtv.contracts.CommentatorState.UNKNOWN, commentatorNote = null,
        venueAr = null, refereeAr = null, pairs = emptyList()
    )

    private fun live(key: String, homeId: String?, awayId: String?) = LiveScore(
        matchKey = key, ysMatchId = null, date = "2026-11-29", kickoffUtcMs = 1_796_000_000_000L,
        homeAr = "الأهلي", awayAr = "بيراميدز", competitionAr = null, status = LiveStatus.LIVE, minute = "51'",
        scoreHome = 2, scoreAway = 1, stadiumAr = null, refereeAr = null, channelAr = null, commentatorAr = null,
        state = "live", sourceUrl = null, readAtMs = 0L, ysHomeTeamId = homeId, ysAwayTeamId = awayId
    )

    /** A different key, the same fixture: the score still lands. */
    @Test fun aDifferentKeyWithTheSameIdentityStillJoins() {
        val cards = CardJoin.cards(
            listOf(row()),
            listOf(live("2026-11-29|16:00|al-ahly-egypt|pyramids", "867280", "1427963")),
            emptyList(), null, emptyMap(), 1_796_000_000_000L
        )
        assertEquals(1, cards.size)
        assertNotNull(cards[0].live, "the live row should have joined on identity")
        assertEquals(2, cards[0].live!!.scoreHome!!)
        assertEquals(1, cards[0].live!!.scoreAway!!)
    }

    /** No identity on the live row and a different key: nothing joins, and the card stays with no live score. */
    @Test fun noIdentityAndNoKeyLeavesTheCardWithoutALiveScore() {
        val cards = CardJoin.cards(
            listOf(row()),
            listOf(live("2026-11-29|16:00|al-ahly-egypt|pyramids", null, null)),
            emptyList(), null, emptyMap(), 1_796_000_000_000L
        )
        assertEquals(1, cards.size, "the row is never dropped for having no live score")
        assertNull(cards[0].live)
    }

    /** A different fixture is not joined by a shared date alone. */
    @Test fun theSameDateIsNotTheSameFixture() {
        val cards = CardJoin.cards(
            listOf(row()),
            listOf(live("2026-11-29|16:00|zamalek|ismaily", "111", "222")),
            emptyList(), null, emptyMap(), 1_796_000_000_000L
        )
        assertNull(cards[0].live)
    }
}
