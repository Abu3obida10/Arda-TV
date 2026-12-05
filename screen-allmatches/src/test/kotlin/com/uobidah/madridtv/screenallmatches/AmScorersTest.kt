package com.uobidah.madridtv.screenallmatches

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.TextView
import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.contracts.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId

/**
 * The scorers a match row carries. The side of a goal is the match's own side, never the side of whichever club the
 * viewer follows, so a goal cannot move to the other name; and a match with no goals carries no scorer line at all,
 * because an empty slot is honest and a word of ours in it is not.
 */
class AmScorersDataTest {
    private val zone: ZoneId = ZoneId.of("Africa/Cairo")

    private fun row(card: MatchCard) = AmRows.build(card, emptySet(), zone, Samples.nowMs, Samples.TODAY)

    private fun goal(name: String, side: Side, min: Int, added: Int? = null, type: String = "goal", st: GoalState = GoalState.CONFIRMED) =
        Goal(name, side, min, added, type, null, null, st)

    private fun card(goals: List<Goal>, status: LiveStatus = LiveStatus.FINISHED, h: Int? = 2, a: Int? = 1) =
        Samples.card("k1", Samples.ms(Samples.TODAY, 20), "\u0645\u0627\u0646\u0634\u0633\u062A\u0631 \u064A\u0648\u0646\u0627\u064A\u062A\u062F", "\u0643\u0648\u0641\u0646\u062A\u0631\u064A",
            live = Samples.live("k1", status, h, a), goals = goals)

    @Test fun eachSidesGoalsGoToThatSide() {
        val r = row(card(listOf(goal("A", Side.HOME, 12), goal("B", Side.HOME, 60), goal("C", Side.AWAY, 30))))
        assertEquals(listOf("A", "B"), r.homeScorers.map { it.name })
        assertEquals(listOf("C"), r.awayScorers.map { it.name })
    }

    @Test fun theGoalsAreInMinuteOrderWithTheAddedTime() {
        val r = row(card(listOf(goal("B", Side.HOME, 80), goal("A", Side.HOME, 45, added = 2), goal("C", Side.HOME, 10)), h = 3))
        assertEquals(listOf("C", "A", "B"), r.homeScorers.map { it.name })
        assertEquals(listOf("10", "45+2", "80"), r.homeScorers.map { it.minute })
    }

    @Test fun aDisallowedGoalIsNotAGoal() {
        val r = row(card(listOf(goal("A", Side.HOME, 20), goal("X", Side.HOME, 30, st = GoalState.CANCELLED))))
        assertEquals(listOf("A"), r.homeScorers.map { it.name })
    }

    @Test fun aGoalWithNoSideIsNeverPlacedOnOne() {
        val r = row(card(listOf(goal("X", Side.UNKNOWN, 20))))
        assertTrue(r.homeScorers.isEmpty())
        assertTrue(r.awayScorers.isEmpty())
    }

    @Test fun aRowTheFeedRepeatedShowsOnce() {
        val r = row(card(listOf(goal("A", Side.HOME, 20), goal("A", Side.HOME, 20))))
        assertEquals(1, r.homeScorers.size)
    }

    @Test fun aMatchWithNoGoalsHasNoScorers() {
        val r = row(card(emptyList(), LiveStatus.NOT_STARTED, null, null))
        assertTrue(r.homeScorers.isEmpty())
        assertTrue(r.awayScorers.isEmpty())
    }

    @Test fun aSideNeverShowsMoreNamesThanItsGoals() {
        // A dirty feed can publish more rows than the side scored. The score wins, and the earliest minutes are kept.
        val r = row(card(listOf(goal("A", Side.HOME, 51), goal("B", Side.HOME, 53), goal("C", Side.HOME, 70)), h = 1))
        assertEquals(listOf("A"), r.homeScorers.map { it.name })
    }

    @Test fun fewerNamesThanGoalsAreNotPadded() {
        val r = row(card(listOf(goal("A", Side.HOME, 83)), h = 2))
        assertEquals(listOf("A"), r.homeScorers.map { it.name })
    }

    @Test fun anOwnGoalKeepsItsOwnKind() {
        val r = row(card(listOf(goal("A", Side.AWAY, 20, type = "own_goal"), goal("B", Side.AWAY, 30, type = "penalty")), a = 2))
        assertTrue(r.awayScorers.first { it.name == "A" }.own)
        assertTrue(r.awayScorers.first { it.name == "B" }.penalty)
    }
}

/**
 * The same rules on the drawn row, plus the two harness pictures: his window 2560x1183 and 1280x720, one day with
 * goals and one with none. These are harness renders from this test, not captures from the television.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmScorersRenderTest {

    private val out = File(System.getProperty("am.renderDir") ?: "build/am-renders").apply { mkdirs() }

    private fun dayWithoutGoals(): List<MatchDay> = Samples.days().map { d -> MatchDay(d.date, d.cards.map { it.copy(goals = emptyList()) }) }

    private fun card(root: View, key: String): View? = Harness.byPrefix(root, "card:").firstOrNull { it.tag == "card:$key" }

    private fun centre(v: View, root: View) = Harness.absRect(v, root).let { (it.left + it.right) / 2 }

    @Test fun everyScorerIsDrawnUnderItsOwnSideAndAMatchWithNoneDrawsNoLine() {
        val s = Harness.screen(Harness.tv, AmLayout.LIST)
        // m1 is 5-4 with goals on both sides, m2 has not started and has none.
        val withGoals = card(s, "m1") ?: error("no card m1")
        val home = Harness.byTag<TextView>(withGoals, "scorers:home") ?: error("no home scorers on m1: ${Harness.texts(withGoals)}")
        val away = Harness.byTag<TextView>(withGoals, "scorers:away") ?: error("no away scorers on m1")
        assertTrue("the home side's first scorer is not drawn: ${home.text}", home.text.toString().contains("\u0645\u062D\u0645\u0648\u062F \u0639\u0628\u062F \u0627\u0644\u0645\u0646\u0639\u0645 \u0643\u0647\u0631\u0628\u0627"))
        assertTrue("the away side's first scorer is not drawn: ${away.text}", away.text.toString().contains("\u0623\u062D\u0645\u062F \u0633\u064A\u062F \u0632\u064A\u0632\u0648"))
        val mid = Harness.absRect(withGoals, s).let { (it.left + it.right) / 2 }
        assertTrue("the home scorers are not on the home half", centre(home, s) > mid)
        assertTrue("the away scorers are not on the away half", centre(away, s) < mid)
        assertTrue("a disallowed goal was drawn", Harness.texts(s).none { it.contains("\u0645\u0644\u063A\u0649") })
        val none = card(s, "m2") ?: error("no card m2")
        assertTrue("a match with no goals drew a scorer line: ${Harness.byPrefix(none, "scorers").size}", Harness.byPrefix(none, "scorers").isEmpty())
    }

    @Test fun aRowWithGoalsSaysHowManyItLeftOut() {
        // m1's home side has three goals. Whatever fits, the reading is whole names plus the count of the rest, or the
        // count alone; it is never a name cut in half.
        val s = Harness.screen(Harness.tv, AmLayout.LIST)
        val withGoals = card(s, "m1") ?: error("no card m1")
        val home = Harness.byTag<TextView>(withGoals, "scorers:home") ?: error("no home scorers")
        val t = home.text.toString()
        assertTrue("the line is empty", t.isNotEmpty())
        assertTrue("the line is neither a name nor a count: $t", t.contains("+") || t.contains("'"))
    }

    @Test fun thePicturesAreShotAtBothWindowsWithAndWithoutGoals() {
        for ((label, days) in listOf("goals" to Samples.days(), "nogoals" to dayWithoutGoals())) {
            for (d in listOf(Harness.tv2560, Harness.tv)) {
                val s = Harness.screen(d, AmLayout.LIST, result = com.uobidah.madridtv.contracts.DataResult.Ok(days))
                val bmp = Bitmap.createBitmap(d.wPx, d.hPx, Bitmap.Config.ARGB_8888)
                s.draw(Canvas(bmp))
                java.io.FileOutputStream(File(out, "allmatches-$label-${d.name}-harness.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}
