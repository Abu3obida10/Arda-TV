package com.uobidah.madridtv.screendetails

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.TeamInfoPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The rules of the team card, checked on the model rather than on pixels: a row exists only when a side holds the
 * value, a real 0 is drawn, nothing is computed, a list whose values are all 0 is not built, and the four teamInfo
 * facts keep their place. The view only draws what this model says, so these are the checks that decide what he sees.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TeamStatsBlockTest {

    private val info = Fixtures.fullDetails().teamInfo

    private fun section(t: TeamStatsMatch, info: TeamInfoPair? = this.info): SectionUi.TeamStats? =
        DetailsModel.teamStatsSection("أتلتيك بلباو", "ريال مدريد", t, info)

    private fun card(t: TeamStatsMatch) = section(t) ?: error("no team card for this fixture")

    private fun block(s: SectionUi.TeamStats, title: String): TeamBlockUi? = s.blocks.firstOrNull { it.title == title }

    private fun compare(s: SectionUi.TeamStats, title: String): TeamBlockUi.Compare =
        block(s, title) as? TeamBlockUi.Compare ?: error("no comparison block $title")

    private fun textBlock(s: SectionUi.TeamStats, title: String): TeamBlockUi.Text =
        block(s, title) as? TeamBlockUi.Text ?: error("no text block $title")

    private fun row(s: SectionUi.TeamStats, label: String): StatUi? =
        s.blocks.filterIsInstance<TeamBlockUi.Compare>().flatMap { it.rows }.firstOrNull { it.label == label }

    private fun textRow(s: SectionUi.TeamStats, label: String): TeamRowUi? =
        s.blocks.filterIsInstance<TeamBlockUi.Text>().flatMap { it.rows }.firstOrNull { it.label == label }

    private fun everyLabel(s: SectionUi.TeamStats): List<String> =
        s.blocks.flatMap { b ->
            when (b) {
                is TeamBlockUi.Compare -> b.rows.map { it.label }
                is TeamBlockUi.Text -> b.rows.map { it.label }
                is TeamBlockUi.Form, is TeamBlockUi.Players, is TeamBlockUi.Note,
                is TeamBlockUi.Cards, is TeamBlockUi.Subs -> emptyList()
            }
        }

    @Test
    fun theCardIsTheTeamCardOfTheSummaryTab() {
        val s = card(TeamStatsFixtures.full)
        assertEquals(Ar.SEC_TEAMS, s.title)
        assertEquals("أتلتيك بلباو", s.homeName)
        assertEquals("ريال مدريد", s.awayName)
        assertTrue(s.blocks.size >= 5)
    }

    @Test
    fun aRowIsDrawnOnlyWhenASideHoldsTheValue() {
        val s = card(TeamStatsFixtures.full)
        val ga = row(s, Ar.GOALS_AGAINST)!!
        assertEquals("15", ga.homeText)
        assertEquals("13", ga.awayText)

        // The same fixture with goals_against removed from both sides: the row is not there at all, and no dash stands in.
        val f = TeamStatsFixtures.full
        val stripped = f.copy(home = f.home!!.copy(goalsAgainst = null), away = f.away!!.copy(goalsAgainst = null))
        assertNull(row(card(stripped), Ar.GOALS_AGAINST))
        assertFalse(everyLabel(card(stripped)).contains(Ar.GOALS_AGAINST))
    }

    @Test
    fun aRealZeroFromTheSourceIsDrawn() {
        val s = card(TeamStatsFixtures.full)
        // 0 own goals on both sides is a fact, not an absence: both cells print it.
        val own = row(s, Ar.OWN_GOALS)!!
        assertEquals("0", own.homeText)
        assertEquals("0", own.awayText)
        // 0 against 4: the zero is drawn on its own side.
        val disallowed = row(s, Ar.DISALLOWED)!!
        assertEquals("0", disallowed.homeText)
        assertEquals("4", disallowed.awayText)
        // A real 0 in a standings row (a side that has played nothing yet).
        val half = card(TeamStatsFixtures.half)
        assertEquals("0", row(half, Ar.PLAYED)!!.homeText)
        assertEquals("1", row(half, Ar.PLAYED)!!.awayText)
    }

    @Test
    fun anAbsentValueIsEmptyAndNeverAZero() {
        val half = card(TeamStatsFixtures.half)
        // Home has no goals_against at all; away published a real 0. The two cells must not look alike.
        val ga = row(half, Ar.GOALS_AGAINST)!!
        assertNull(ga.homeText)
        assertEquals("0", ga.awayText)
        // A bar is drawn only when both sides hold a number.
        assertNull(ga.homeFrac)
        assertNull(ga.awayFrac)
    }

    @Test
    fun aBarIsZeroLengthForARealZeroAndNullForAbsent() {
        val s = card(TeamStatsFixtures.full)
        val own = row(s, Ar.OWN_GOALS)!!
        assertEquals(0f, own.homeFrac!!, 0.0001f)
        assertEquals(0f, own.awayFrac!!, 0.0001f)
        val disallowed = row(s, Ar.DISALLOWED)!!
        assertEquals(0f, disallowed.homeFrac!!, 0.0001f)
        assertEquals(1f, disallowed.awayFrac!!, 0.0001f)
        val halfPlayed = row(card(TeamStatsFixtures.half), Ar.PLAYED)!!
        assertEquals(0f, halfPlayed.homeFrac!!, 0.0001f)
        assertEquals(1f, halfPlayed.awayFrac!!, 0.0001f)
    }

    @Test
    fun aListWhoseValuesAreAllZeroIsNotBuiltAtAll() {
        val s = card(TeamStatsFixtures.zeroAssists)
        assertNull(block(s, Ar.BLOCK_ASSISTS))
        // The scorers list still carries real values and stays.
        assertNotNull(block(s, Ar.BLOCK_SCORERS))
    }

    @Test
    fun aZeroInsideAListWithOtherValuesStillDraws() {
        val s = card(TeamStatsFixtures.mixedAssists)
        val assists = block(s, Ar.BLOCK_ASSISTS) as TeamBlockUi.Players
        assertEquals("0", assists.away[0].value)
        assertTrue(assists.away.any { it.value != null && it.value != "0" })
    }

    @Test
    fun aPlayerLineCarriesItsOwnRankNameAndValue() {
        val s = card(TeamStatsFixtures.full)
        val scorers = block(s, Ar.BLOCK_SCORERS) as TeamBlockUi.Players
        assertEquals(1, scorers.home.size)
        assertEquals("أليكس بيرينغر", scorers.home[0].name)
        assertEquals("5", scorers.home[0].value)
        assertEquals("#15", scorers.home[0].rank)
        assertEquals(2, scorers.away.size)
        assertEquals("كيليان مبابي", scorers.away[0].name)
        assertEquals("14", scorers.away[0].value)
        assertEquals("#2", scorers.away[0].rank)
        assertEquals("جود بيلينغهام", scorers.away[1].name)
        assertEquals("5", scorers.away[1].value)
    }

    @Test
    fun theAveragesBlockSaysInWordsThatTheyArePerMatch() {
        val averages = compare(card(TeamStatsFixtures.full), Ar.BLOCK_AVERAGES)
        assertEquals(Ar.AVERAGE_NOTE, averages.note)
        assertEquals(listOf(Ar.POSSESSION, Ar.SHOTS, Ar.SHOTS_ON_TARGET), averages.rows.map { it.label })
        // The percentage the source prints stays a percentage.
        assertEquals("54.54%", averages.rows[0].homeText)
        assertEquals("55.53%", averages.rows[0].awayText)
        // Every other comparison block carries no note: the words belong to the averages alone.
        val s = card(TeamStatsFixtures.full)
        for (b in s.blocks.filterIsInstance<TeamBlockUi.Compare>()) {
            if (b.title != Ar.BLOCK_AVERAGES) assertNull(b.title, b.note)
        }
    }

    @Test
    fun theRatingBlockCarriesTheFourTeamInfoFacts() {
        val rating = textBlock(card(TeamStatsFixtures.full), Ar.BLOCK_RATING)
        assertEquals(listOf(Ar.RATING, Ar.RATING_RANK, Ar.GPM, Ar.GCPM), rating.rows.map { it.label })
        // Fixtures.fullDetails() holds these four for Everton and none for Liverpool: one-sided rows, empty other cell.
        assertEquals("6.9", rating.rows[0].home)
        assertNull(rating.rows[0].away)
        assertEquals("12", rating.rows[1].home)
        assertEquals("1.1", rating.rows[2].home)
        assertEquals("1.4", rating.rows[3].home)
        for (r in rating.rows) assertNull(r.away)
    }

    @Test
    fun theRatingBlockIsDroppedWhenTeamInfoHoldsNoneOfIt() {
        val s = section(TeamStatsFixtures.full, info = null)!!
        assertNull(block(s, Ar.BLOCK_RATING))
        assertNotNull(block(s, Ar.BLOCK_TABLE))
    }

    @Test
    fun theCoachRowStays() {
        val squad = textBlock(card(TeamStatsFixtures.full), Ar.BLOCK_SQUAD)
        val coach = squad.rows.first { it.label == Ar.COACH }
        assertEquals("إيدين تيرزيتش", coach.home)
        assertEquals("جوزيه مورينيو", coach.away)
        assertEquals("26", squad.rows.first { it.label == Ar.SQUAD_SIZE }.home)
        assertEquals("€ 1.4B", squad.rows.first { it.label == Ar.MARKET_VALUE }.away)
    }

    @Test
    fun aCardIsDrawnEvenWhenOnlyThePredictedBlockHasContent() {
        // The fixture whose file row holds one coach and nothing else, and no teamInfo either. This card used to be
        // dropped for being under a three-row floor; the predicted lineup block is now always drawn, so the card
        // exists and that block is its only content. A reader who sees no lineup block at all reads it as a feature
        // that does not exist, which is worse than a block that says what it is waiting for.
        // التشكيل المتوقع moved out of the card and into its own section, so a card with nothing published is judged on
        // its own data again: the card is still built, and it carries no promise it does not keep.
        val thin = section(TeamStatsFixtures.neither, info = null)!!
        assertTrue(thin.blocks.none { it.title == Ar.BLOCK_PREDICTED })
        // With teamInfo the same fixture does have something to draw - the four rating facts - so the card is built.
        val withInfo = section(TeamStatsFixtures.neither)!!
        // The data blocks keep their order, and the two blocks the feed cannot fill yet ride along as notes.
        assertEquals(
            listOf(Ar.BLOCK_FORM, Ar.BLOCK_SQUAD, Ar.BLOCK_RATING),
            withInfo.blocks.filterNot { it is TeamBlockUi.Note }.map { it.title }
        )
        assertEquals(
            listOf(Ar.BLOCK_CARDS, Ar.BLOCK_SUBS),
            withInfo.blocks.filterIsInstance<TeamBlockUi.Note>().map { it.title }
        )
    }

    @Test
    fun theFormHeaderClaimsNoCount() {
        // It used to carry a count, and that count's Arabic-Indic five reads as a zero: a header that looks like
        // "last 0 matches" over ten result boxes is the kind of wrong number he spots first. isDigit covers both forms.
        val form = block(card(TeamStatsFixtures.full), Ar.BLOCK_FORM) as TeamBlockUi.Form
        assertFalse("the form header carries a number: ${form.title}", form.title.any { it.isDigit() })
        assertEquals(3, form.home.size)
        assertEquals(3, form.away.size)
    }

    @Test
    fun everyFormPillSaysWhichSideTheClubWasOn() {
        // The feed names both clubs on every form line, so the side is read off the file. A pill that cannot say which
        // side the club was on draws no marker at all, which is why the null case is asserted rather than assumed away.
        val form = block(card(TeamStatsFixtures.full), Ar.BLOCK_FORM) as TeamBlockUi.Form
        val pills = form.home + form.away
        assertTrue("no pills", pills.isNotEmpty())
        assertTrue("a pill does not say its side: ${pills.filter { it.atHome == null }}", pills.all { it.atHome != null })
        assertTrue("the fixture has both a home and an away result", pills.any { it.atHome == true } && pills.any { it.atHome == false })
    }

    @Test
    fun noRowLabelIsDrawnTwice() {
        val labels = everyLabel(card(TeamStatsFixtures.full))
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test
    fun everyRowHasAtLeastOneSide() {
        for (t in listOf(TeamStatsFixtures.full, TeamStatsFixtures.half, TeamStatsFixtures.neither)) {
            val s = section(t) ?: continue
            for (r in s.blocks.filterIsInstance<TeamBlockUi.Compare>().flatMap { it.rows }) {
                assertTrue("${r.label} has no side", r.homeText != null || r.awayText != null)
            }
            for (r in s.blocks.filterIsInstance<TeamBlockUi.Text>().flatMap { it.rows }) {
                assertTrue("${r.label} has no side", r.home != null || r.away != null)
            }
        }
    }

    @Test
    fun theLeadingSideIsTheBrightBarAndALevelRowIsMutedOnBoth() {
        // One rule for every row: the bigger value is the bright bar, the smaller is muted, and a level row is muted
        // on both sides. The card never learns that cards are bad and goals are good, so المركز follows the same rule.
        val card = section(TeamStatsFixtures.full, info = null)!!
        val rows = card.blocks.filterIsInstance<TeamBlockUi.Compare>().flatMap { it.rows }
        val goalsFor = rows.first { it.label == Ar.GOALS_FOR }
        assertEquals("goals for 19 against 38: the away side leads", 1, goalsFor.lead)
        val position = rows.first { it.label == Ar.POSITION }
        assertEquals("position 9 against 2: the home side leads", 0, position.lead)
        val own = rows.first { it.label == Ar.OWN_GOALS }
        assertNull("own goals 0 against 0 is a level row", own.lead)
    }

    @Test
    fun theBlockReplacesTheTeamInfoTableInTheSameTab() {
        val card = Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2))
        val details = DataResult.Ok(Fixtures.fullDetails())
        val withFile = DetailsModel.build(card, details, teamStats = TeamStatsFixtures.full)
        assertTrue(withFile.sections.any { it is SectionUi.TeamStats })
        assertFalse(withFile.sections.any { it is SectionUi.Teams })

        // No row for this fixture in the file, or a failed fetch: the teamInfo table is drawn exactly as before.
        val withoutFile = DetailsModel.build(card, details)
        assertFalse(withoutFile.sections.any { it is SectionUi.TeamStats })
        assertTrue(withoutFile.sections.any { it is SectionUi.Teams })

        // A file row too thin to be a card used to leave nothing behind. The card is now drawn for its always-present
        // predicted block, so the page carries that block in place of the old table.
        val thin = DetailsModel.build(card, DataResult.Ok(Fixtures.fullDetails().copy(teamInfo = null)), teamStats = TeamStatsFixtures.neither)
        assertTrue(thin.sections.any { it is SectionUi.TeamStats })
        assertFalse("a page with no teamInfo has no team table either", thin.sections.any { it is SectionUi.Teams })
    }
}
