package com.uobidah.madridtv.screendetails

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The penalties row of the team card: each side's own player with the most penalties the file publishes, with his
 * count. Checked on the model, which is what the view draws.
 *
 * The rules these pin: a side is joined by its own team id and never by a name, a published zero is drawn as zero,
 * a side the file does not list gets no line rather than a zero, a player of the other side can never land on this
 * one, and a face is only ever attached through a published player id.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PenaltiesRowTest {

    private val home = TeamSeason(
        ysTeamId = "8315", competitionAr = "الدوري الإسباني", position = 9, played = 13, won = 5,
        drawn = 4, lost = 4, goalsFor = 19, points = 19,
        scorers = listOf(PlayerLine(15, "أليكس بيرينغر", 5, "574629"))
    )
    private val away = TeamSeason(
        ysTeamId = "8633", competitionAr = "الدوري الإسباني", position = 2, played = 15, won = 12,
        drawn = 0, lost = 3, goalsFor = 38, points = 36,
        scorers = listOf(PlayerLine(2, "كيليان مبابي", 14, "701154"), PlayerLine(18, "جود بيلينغهام", 5, "1077894"))
    )

    private fun card(h: TeamSeason?, a: TeamSeason?, league: LeagueScorers?) =
        DetailsModel.teamStatsSection("أتلتيك بلباو", "ريال مدريد", TeamStatsMatch("k", h, a), null, league)
            ?: error("the card was dropped")

    private fun penalties(s: SectionUi.TeamStats): TeamBlockUi.Players? =
        s.blocks.filterIsInstance<TeamBlockUi.Players>().firstOrNull { it.title == Ar.BLOCK_PENALTIES }

    private fun row(playerId: String, name: String, teamId: String, penalties: Int?, photo: String? = null) =
        LeagueScorerRow(playerId, name, teamId, penalties, photo)

    @Test fun eachSideDrawsItsOwnLeadingPenaltyScorer() {
        val league = LeagueScorers(listOf(
            row("701154", "كيليان مبابي", "8633", 3),
            row("1077894", "جود بيلينغهام", "8633", 0),
            row("574629", "أليكس بيرينغر", "8315", 1)
        ))
        val b = penalties(card(home, away, league)) ?: error("no penalties block")
        assertEquals(listOf("أليكس بيرينغر"), b.home.map { it.name })
        assertEquals(listOf("1"), b.home.map { it.value })
        assertEquals(listOf("كيليان مبابي"), b.away.map { it.name })
        assertEquals(listOf("3"), b.away.map { it.value })
    }

    /**
     * A zero is not a leader and is not drawn.
     *
     * The row reads as "the team's leading penalty scorer", and the file behind it is the competition's top fifteen
     * scorers. A 0 in that list means the listed players have scored no penalties; it does not mean nobody in the squad
     * has. Drawing "someone 0" would put a leading value on the card that the file cannot support, which is the one
     * thing that must never happen. So this is the deliberate exception to "a published zero draws as zero": that rule
     * is for a stat, and this row is a leader. Do not "fix" this by drawing the zero - if the row is ever to show a 0,
     * it needs a source that covers the whole squad first.
     */
    @Test fun aZeroIsNotDrawnAsALeader() {
        val league = LeagueScorers(listOf(row("1077894", "جود بيلينغهام", "8633", 0)))
        assertNull(penalties(card(home, away, league)))
    }

    @Test fun aSideTheFileDoesNotListGetsNoLineRatherThanAZero() {
        val league = LeagueScorers(listOf(row("701154", "كيليان مبابي", "8633", 2)))
        val b = penalties(card(home, away, league)) ?: error("no penalties block")
        assertTrue("the home side has no rows and must not be given a 0", b.home.isEmpty())
        assertEquals(listOf("2"), b.away.map { it.value })
    }

    @Test fun aPlayerWhoseCountIsMissingIsNotAZero() {
        // The row exists but carries no count: the file did not say, so the side gets no line at all.
        val league = LeagueScorers(listOf(row("701154", "كيليان مبابي", "8633", null)))
        assertNull(penalties(card(home, away, league)))
    }

    @Test fun noCountForEitherSideMeansNoRow() {
        assertNull(penalties(card(home, away, LeagueScorers(emptyList()))))
        assertNull(penalties(card(home, away, null)))
    }

    @Test fun aPlayerOfTheOtherSideNeverLandsOnThisOne() {
        // Same name, different team id: the join is by id, so the away side's man cannot appear under the home name.
        val league = LeagueScorers(listOf(row("999", "كيليان مبابي", "8315", 1)))
        val b = penalties(card(home, away, league)) ?: error("no penalties block")
        assertEquals(listOf("كيليان مبابي"), b.home.map { it.name })
        assertTrue("the away side must not borrow the home side's player", b.away.isEmpty())
    }

    @Test fun aRepeatedPlayerIsOneLineWithHisHighestCount() {
        val league = LeagueScorers(listOf(
            row("701154", "كيليان مبابي", "8633", 1),
            row("701154", "كيليان مبابي", "8633", 3)
        ))
        val b = penalties(card(home, away, league)) ?: error("no penalties block")
        assertEquals(1, b.away.size)
        assertEquals("3", b.away.first().value)
    }

    @Test fun thePenaltiesRowFollowsTheScorersAndAssistsRows() {
        val league = LeagueScorers(listOf(row("701154", "كيليان مبابي", "8633", 3)))
        val s = card(home, away, league)
        val titles = s.blocks.map { it.title }
        val p = titles.indexOf(Ar.BLOCK_PENALTIES)
        assertTrue("the penalties row is missing", p >= 0)
        val sc = titles.indexOf(Ar.BLOCK_SCORERS)
        val asst = titles.indexOf(Ar.BLOCK_ASSISTS)
        if (sc >= 0) assertTrue("penalties is not below the scorers row", p > sc)
        if (asst >= 0) assertTrue("penalties is not below the assists row", p > asst)
    }

    @Test fun aFaceIsOnlyAttachedThroughAPublishedPlayerId() {
        val league = LeagueScorers(listOf(
            row("701154", "كيليان مبابي", "8633", 3, "https://images.fotmob.com/image_resources/playerimages/701154.png")
        ))
        val s = card(home, away, league)
        val b = penalties(s) ?: error("no penalties block")
        assertEquals("https://images.fotmob.com/image_resources/playerimages/701154.png", b.away.first().photoUrl)
        // The home scorer's id is not in the league rows, so he carries no face rather than someone else's.
        val scorers = s.blocks.filterIsInstance<TeamBlockUi.Players>().firstOrNull { it.title == Ar.BLOCK_SCORERS }
        assertNotNull(scorers)
        assertNull(scorers!!.home.first().photoUrl)
    }

    @Test fun aScorersFaceComesFromHisOwnId() {
        val league = LeagueScorers(listOf(
            row("574629", "أليكس بيرينغر", "8315", 1, "https://images.fotmob.com/image_resources/playerimages/574629.png")
        ))
        val s = card(home, away, league)
        val scorers = s.blocks.filterIsInstance<TeamBlockUi.Players>().firstOrNull { it.title == Ar.BLOCK_SCORERS }
            ?: error("no scorers block")
        assertEquals("https://images.fotmob.com/image_resources/playerimages/574629.png", scorers.home.first().photoUrl)
    }
}
