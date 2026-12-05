package com.uobidah.madridtv.screendetails

import com.uobidah.madridtv.contracts.DataResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * التشكيل المتوقع has exactly three states and draws exactly one of them: a projection, the confirmed sheet, or the words
 * that say what is coming. The block keeps its place in all three, which is what stops the page moving under him an hour
 * before kickoff.
 */
class LineupSectionTest {

    private fun xi(state: SheetState, arabic: Boolean) = LineupXi(
        home = XiSide("4-2-3-1", state, (1..11).map {
            XiPlayer("h$it", if (arabic) "لاعب $it" else "Player $it", "$it", "GK", 10 * it % 100, 5 * it, if (arabic) NameSource.NAME else NameSource.LATIN)
        }),
        away = XiSide("3-5-2", state, (1..11).map {
            XiPlayer("a$it", if (arabic) "خصم $it" else "Opponent $it", "$it", null, 10 * it % 100, 5 * it, if (arabic) NameSource.NAME else NameSource.LATIN)
        })
    )

    private fun sections(lineup: LineupXi?) =
        DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.fullDetails()), lineup = lineup).sections
            .filterIsInstance<SectionUi.Lineup>()

    @Test fun aProjectionSaysItIsOneAndCarriesBothElevens() {
        val s = sections(xi(SheetState.PROBABLE, arabic = false)).single()
        assertEquals(Ar.SEC_EXPECTED, s.title)
        assertTrue(s.probable)
        assertEquals(11, s.home.starters.size)
        assertEquals(11, s.away.starters.size)
        assertEquals("4-2-3-1", s.home.formation)
    }

    @Test fun theConfirmedSheetReplacesItInPlaceRatherThanSittingBesideIt() {
        val s = sections(xi(SheetState.CONFIRMED, arabic = true)).single()
        assertEquals("there is one lineup block, not two", 1, sections(xi(SheetState.CONFIRMED, arabic = true)).size)
        assertEquals(Ar.SEC_SHEET, s.title)
        assertFalse("a confirmed sheet carries no probable badge", s.probable)
        assertEquals("لاعب 1", s.home.starters[0].name)
    }

    @Test fun noSheetStillDrawsTheBlockAndSaysWhatIsComing() {
        val s = sections(null).single()
        assertEquals(Ar.SEC_SHEET, s.title)
        assertTrue(s.home.starters.isEmpty())
        assertTrue(s.away.starters.isEmpty())
    }

    @Test fun theBlockIsPresentWhateverTheFeedHas() {
        for (l in listOf(null, xi(SheetState.PROBABLE, false), xi(SheetState.CONFIRMED, true))) {
            assertEquals("one lineup block, always", 1, sections(l).size)
        }
    }
}
