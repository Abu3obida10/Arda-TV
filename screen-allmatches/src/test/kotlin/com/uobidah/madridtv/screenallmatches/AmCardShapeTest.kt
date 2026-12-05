package com.uobidah.madridtv.screenallmatches

import android.view.View
import android.widget.TextView
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.contracts.Side
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The card in the shape he asked for by voice note on 2026-12-05: the two clubs facing each other, each club's goals
 * under that club and on that club's own side, the live minute between the two clubs, and the channel and commentator
 * together as one block at the far edge, where they are reference and not headline.
 *
 * Every assertion here is a position measured on the laid-out view, not a reading of the code: a merged scorer line,
 * one club's goals drifting under the other club, or the channel block walking into the middle of the card fails here.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmCardShapeTest {
    private val d = Harness.tv

    private fun card(s: View, key: String): View = Harness.byTag<View>(s, "card:$key") ?: error("no card $key")

    private fun rect(s: View, parent: View, tag: String) =
        Harness.absRect(Harness.byTag<View>(parent, tag) ?: error("no $tag under ${parent.tag}"), s)

    private fun unnamedDay(): List<MatchDay> {
        // الداخلية × طنطا, 2-2 in tonight's feed: the events name only the away goals, and the two home goals are
        // published with empty player names. The data lane is right not to invent them.
        val card = Samples.card("u1", Samples.ms(Samples.TODAY, 20), "\u0627\u0644\u062F\u0627\u062E\u0644\u064A\u0629", "\u0637\u0646\u0637\u0627",
            live = Samples.live("u1", LiveStatus.FINISHED, 2, 2),
            goals = listOf(
                Samples.goal("", Side.HOME, 23), Samples.goal("", Side.HOME, 67),
                Samples.goal("\u0645\u062D\u0645\u062F \u0635\u0644\u0627\u062D", Side.AWAY, 40),
                Samples.goal("\u0645\u062D\u0645\u062F \u0635\u0644\u0627\u062D", Side.AWAY, 55)
            ))
        return listOf(MatchDay(Samples.TODAY, listOf(card)))
    }

    @Test fun aSideThatScoredWithNobodyNamedShowsTheCountNotABlank() {
        for (l in AmLayout.values()) {
            val s = Harness.screen(d, l, result = DataResult.Ok(unnamedDay()))
            val c = card(s, "u1")
            val home = Harness.byTag<TextView>(c, "scorers:home")
                ?: error("$l drew no line for a side that scored twice with nobody named")
            val t = home.text.toString()
            assertTrue("$l: the count is not the dual form: $t", t.contains(s.context.getString(R.string.am_goal_dual)))
            assertTrue("$l: the published minutes are not drawn: $t", t.contains("23") && t.contains("67"))
            val away = Harness.byTag<TextView>(c, "scorers:away") ?: error("$l lost the away scorers")
            assertTrue("$l: the away side drew nothing: ${away.text}", away.text.toString().isNotEmpty())
            assertTrue("$l: the count is not inside the home column",
                Harness.absRect(Harness.byTag<View>(c, "column:home")!!, s).contains(Harness.absRect(home, s)))
        }
    }

    @Test fun eachClubsGoalsSitUnderThatClubOnItsOwnSide() {
        for (l in AmLayout.values()) {
            // m3 is finished 2-2, one goal a side, so each side has a line of its own to place.
            val s = Harness.screen(d, l)
            val c = card(s, "m3")
            val homeCol = rect(s, c, "column:home")
            val awayCol = rect(s, c, "column:away")
            val home = rect(s, c, "scorers:home")
            val away = rect(s, c, "scorers:away")
            assertTrue("$l: the home column is not to the right of the away column: $homeCol vs $awayCol",
                homeCol.left > awayCol.right)
            assertTrue("$l: the home goals are not inside the home column: $home not in $homeCol", homeCol.contains(home))
            assertTrue("$l: the away goals are not inside the away column: $away not in $awayCol", awayCol.contains(away))
            val homeName = rect(s, c, "name:home")
            val awayName = rect(s, c, "name:away")
            assertTrue("$l: the home goals are not under the home name: $home vs $homeName", home.top >= homeName.bottom - 1)
            assertTrue("$l: the away goals are not under the away name: $away vs $awayName", away.top >= awayName.bottom - 1)
            val centre = rect(s, c, "centre")
            assertTrue("$l: the minute is not between the two clubs: $centre, home $homeCol, away $awayCol",
                centre.right <= homeCol.left + 1 && centre.left >= awayCol.right - 1)
        }
    }

    @Test fun theChannelBlockSitsAtTheFarEdgeWhereTheCardIsWideEnough() {
        for (l in listOf(AmLayout.LIST, AmLayout.COMPACT)) {
            val s = Harness.screen(d, l)
            val c = card(s, "m1")
            val block = rect(s, c, "broadcast")
            val cardRect = Harness.absRect(c, s)
            val clubs = rect(s, c, "clubs")
            // The card's own padding is 12dp, 16px at this density: the block starts at the card's far edge, not in
            // the middle of it, and it sits on the same line as the clubs rather than under them.
            assertTrue("$l: the channel block is not at the far edge: $block in $cardRect",
                block.left >= cardRect.left && block.left - cardRect.left <= 20)
            assertTrue("$l: the channel block is not on the clubs' line: $block vs $clubs", block.top < clubs.bottom)
        }
    }

    @Test fun theGridPutsTheChannelUnderTheClubsBecauseFourElementsDoNotFitAHalfCard() {
        // At 1280x720 a grid card is 573px inside its padding. Two club columns, the minute between them and a
        // channel block at the far edge need more than that: the block alone is 220dp, 293px. So the grid keeps the
        // channel on its own line under the clubs, which is the same ranking read downwards.
        val s = Harness.screen(d, AmLayout.GRID)
        val c = card(s, "m1")
        val block = rect(s, c, "broadcast")
        val clubs = rect(s, c, "clubs")
        val cardRect = Harness.absRect(c, s)
        assertTrue("the grid's channel block is not under the clubs: $block vs $clubs", block.top >= clubs.bottom - 1)
        assertTrue("the grid's channel block is not the width of the card: ${block.width()} of ${cardRect.width()}",
            block.width() >= cardRect.width() - 40)
    }
}
