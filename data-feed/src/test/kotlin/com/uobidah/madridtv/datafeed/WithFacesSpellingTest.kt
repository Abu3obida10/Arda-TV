package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The face and the kind of a goal come from match_center, joined on the side and the minute, which are the same fact in
 * both files, and on the name, which is only a spelling: the two files are written by two different reads of two
 * different sites. A name that differs by a letter used to lose the face and the kind with no sign anywhere.
 *
 * These go red if the join goes back to demanding the exact spelling, and the last two go red if the fallback starts
 * handing a face to the wrong player when two of them score in the same minute.
 */
class WithFacesSpellingTest {

    private fun goal(name: String, side: Side, minute: Int, image: String? = null) =
        Goal(name, side, minute, null, "goal", null, null, scorerImage = image)

    @Test
    fun aNameSpeltDifferentlyStillTakesTheFaceWhenItIsTheOnlyGoalInThatMinute() {
        val goals = listOf(goal("\u0625\u064A\u0641\u0627\u0646 \u062A\u0648\u0646\u064A", Side.HOME, 21))
        val center = listOf(CenterGoal(true, "\u0625\u064A\u0645\u0627\u0646 \u062A\u0648\u0646\u064A", 21, "penalty_goal", "https://x/21.png"))
        val out = CardJoin.withFaces(goals, center)
        assertEquals("the face must land even when the two files spell the name differently", "https://x/21.png", out[0].scorerImage)
        assertEquals("the kind of goal must land with the face", "penalty", out[0].type)
    }

    @Test
    fun twoGoalsInTheSameMinuteKeepTheirOwnFaces() {
        val goals = listOf(
            goal("\u0644\u0627\u0639\u0628 \u0623", Side.HOME, 21),
            goal("\u0644\u0627\u0639\u0628 \u0628", Side.HOME, 21)
        )
        val center = listOf(
            CenterGoal(true, "\u0644\u0627\u0639\u0628 \u0623", 21, "goal", "https://x/a.png"),
            CenterGoal(true, "\u0644\u0627\u0639\u0628 \u0628", 21, "goal", "https://x/b.png")
        )
        val out = CardJoin.withFaces(goals, center)
        assertEquals("the first goal keeps its own face", "https://x/a.png", out[0].scorerImage)
        assertEquals("the second goal keeps its own face", "https://x/b.png", out[1].scorerImage)
    }

    @Test
    fun twoGoalsInTheSameMinuteWithNoNameMatchDrawNoFace() {
        val goals = listOf(goal("\u0644\u0627\u0639\u0628 \u062C", Side.HOME, 21))
        val center = listOf(
            CenterGoal(true, "\u0644\u0627\u0639\u0628 \u0623", 21, "goal", "https://x/a.png"),
            CenterGoal(true, "\u0644\u0627\u0639\u0628 \u0628", 21, "goal", "https://x/b.png")
        )
        val out = CardJoin.withFaces(goals, center)
        assertNull("two rows in one minute and neither named is a guess, so no face is drawn", out[0].scorerImage)
        assertEquals("the kind is left as it was when the row cannot be identified", "goal", out[0].type)
    }

    @Test
    fun theNameMatchWinsOverAnotherRowInTheSameMinute() {
        val goals = listOf(goal("\u0644\u0627\u0639\u0628 \u0628", Side.HOME, 21))
        val center = listOf(
            CenterGoal(true, "\u0644\u0627\u0639\u0628 \u0623", 21, "goal", "https://x/a.png"),
            CenterGoal(true, "\u0644\u0627\u0639\u0628 \u0628", 21, "own_goal", "https://x/b.png")
        )
        val out = CardJoin.withFaces(goals, center)
        assertEquals("the row that prints the name is the one that belongs to this goal", "https://x/b.png", out[0].scorerImage)
        assertEquals("own_goal", out[0].type)
    }
}
