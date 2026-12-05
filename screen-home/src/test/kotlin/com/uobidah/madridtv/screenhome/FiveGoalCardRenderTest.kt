package com.uobidah.madridtv.screenhome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The minute fix, asserted on the string the card draws, so no later head can drop it silently. */
class MinuteDrawnOrderTest {
    @Test fun theMinuteAndItsApostropheKeepTheirOrder() {
        val line = MatchCardView.goalLine(ScorerModel("ماركوس راشفورد", "45+2"))
        assertEquals("ماركوس راشفورد  \u200E45+2\u200E\u200E'\u200E", line)
        assertTrue("the apostrophe is drawn after the minute: " + line, line.indexOf("'") > line.indexOf("45+2"))
    }

    @Test fun aGoalWithNoMinuteDrawsTheNameAlone() {
        val line = MatchCardView.goalLine(ScorerModel("ماركوس راشفورد", ""))
        assertEquals("ماركوس راشفورد", line)
        assertTrue("no apostrophe on its own: " + line, !line.contains("'"))
    }
}
