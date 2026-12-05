package com.uobidah.madridtv.screendetails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The penalties row of the team card: each side's own player with the most penalties his own row prints, with his
 * count. Checked on the model, which is what the view draws.
 *
 * The rules these pin: the count is read off the row the block already draws, a published zero is not drawn as a
 * leader, an absent count is not read as a zero, a side with no such player gets no line rather than a zero, a player
 * repeated on the list is one line with his highest count, and the name drawn is the Arabic name on that same row.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PenaltiesRowTest {

    private val face = "https://images.fotmob.com/image_resources/playerimages/701154.png"

    private fun p(rank: Int, name: String, value: Int, id: String, penalties: Int? = null, photo: String? = null) =
        PlayerLine(rank, name, value, id, photo, penalties)

    private val home = TeamSeason(
        ysTeamId = "8315", competitionAr = "الدوري الإسباني", position = 9, played = 13, won = 5,
        drawn = 4, lost = 4, goalsFor = 19, points = 19,
        scorers = listOf(p(15, "أليكس بيرينغر", 5, "574629", penalties = 1))
    )
    private val away = TeamSeason(
        ysTeamId = "8633", competitionAr = "الدوري الإسباني", position = 2, played = 15, won = 12,
        drawn = 0, lost = 3, goalsFor = 38, points = 36,
        scorers = listOf(
            p(2, "كيليان مبابي", 14, "701154", penalties = 3, photo = face),
            p(18, "جود بيلينغهام", 5, "1077894", penalties = 0)
        )
    )

    private fun card(h: TeamSeason?, a: TeamSeason?) =
        DetailsModel.teamStatsSection("أتلتيك بلباو", "ريال مدريد", TeamStatsMatch("k", h, a), null)
            ?: error("the card was dropped")

    private fun penalties(s: SectionUi.TeamStats): TeamBlockUi.Players? =
        s.blocks.filterIsInstance<TeamBlockUi.Players>().firstOrNull { it.title == Ar.BLOCK_PENALTIES }

    @Test fun eachSideDrawsItsOwnLeadingPenaltyScorer() {
        val b = penalties(card(home, away)) ?: error("no penalties block")
        assertEquals(listOf("أليكس بيرينغر"), b.home.map { it.name })
        assertEquals(listOf("1"), b.home.map { it.value })
        assertEquals(listOf("كيليان مبابي"), b.away.map { it.name })
        assertEquals(listOf("3"), b.away.map { it.value })
    }

    @Test fun aPublishedZeroIsNotDrawnAsALeader() {
        val h = home.copy(scorers = listOf(p(15, "أليكس بيرينغر", 5, "574629", penalties = 0)))
        val a = away.copy(scorers = listOf(p(2, "كيليان مبابي", 14, "701154", penalties = 0)))
        assertNull("a published 0 is a count, and a count of 0 is not a leader", penalties(card(h, a)))
    }

    @Test fun anAbsentCountIsNotAZero() {
        val h = home.copy(scorers = listOf(p(15, "أليكس بيرينغر", 5, "574629", penalties = null)))
        val a = away.copy(scorers = listOf(p(2, "كيليان مبابي", 14, "701154", penalties = null)))
        assertNull("a row with no penalties column must not be read as 0", penalties(card(h, a)))
    }

    @Test fun aSideWithNoCountGetsNoLineRatherThanAZero() {
        val h = home.copy(scorers = listOf(p(15, "أليكس بيرينغر", 5, "574629", penalties = null)))
        val b = penalties(card(h, away)) ?: error("no penalties block")
        assertTrue("the home side has no count and must not be given a 0", b.home.isEmpty())
        assertEquals(listOf("3"), b.away.map { it.value })
    }

    @Test fun noCountForEitherSideMeansNoRow() {
        assertNull(penalties(card(home.copy(scorers = emptyList()), away.copy(scorers = emptyList()))))
    }

    @Test fun aRepeatedPlayerIsOneLineWithHisHighestCount() {
        val a = away.copy(
            scorers = listOf(
                p(2, "كيليان مبابي", 14, "701154", penalties = 1),
                p(9, "كيليان مبابي", 3, "701154", penalties = 3)
            )
        )
        val b = penalties(card(home, a)) ?: error("no penalties block")
        assertEquals(1, b.away.size)
        assertEquals("3", b.away.first().value)
    }

    @Test fun theHigherCountWinsTheSide() {
        val a = away.copy(
            scorers = listOf(
                p(2, "كيليان مبابي", 14, "701154", penalties = 1),
                p(7, "فينيسيوس جونيور", 6, "111", penalties = 2)
            )
        )
        val b = penalties(card(home, a)) ?: error("no penalties block")
        assertEquals(listOf("فينيسيوس جونيور"), b.away.map { it.name })
        assertEquals(listOf("2"), b.away.map { it.value })
    }

    @Test fun thePenaltiesRowFollowsTheScorersAndAssistsRows() {
        val titles = card(home, away).blocks.filterIsInstance<TeamBlockUi.Players>().map { it.title }
        val p = titles.indexOf(Ar.BLOCK_PENALTIES)
        val sc = titles.indexOf(Ar.BLOCK_SCORERS)
        val asst = titles.indexOf(Ar.BLOCK_ASSISTS)
        assertTrue("the penalties row is missing", p >= 0)
        if (sc >= 0) assertTrue("penalties is not below the scorers row", p > sc)
        if (asst >= 0) assertTrue("penalties is not below the assists row", p > asst)
    }

    @Test fun theFaceIsTheOneOnTheSameRowAsTheCount() {
        val b = penalties(card(home, away)) ?: error("no penalties block")
        assertEquals(face, b.away.first().photoUrl)
        // The home leader's own row prints no face, so he carries none rather than someone else's.
        assertNull(b.home.first().photoUrl)
    }

    @Test fun theNameDrawnIsTheArabicNameOnThatRow() {
        val b = penalties(card(home, away)) ?: error("no penalties block")
        assertEquals("كيليان مبابي", b.away.first().name)
        assertTrue(
            "a Latin name reached the row",
            b.away.none { row -> row.name.any { c -> c in 'a'..'z' || c in 'A'..'Z' } }
        )
    }
}
