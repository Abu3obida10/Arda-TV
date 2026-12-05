package com.uobidah.madridtv.scorers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScorersFormatTest {

    private fun player(value: Int = 11, matches: Int? = 13, penalties: Int? = null) =
        ScPlayer(rank = 1, name = "Erling Haaland", teamAr = "مان سيتي", teamEn = "Manchester City",
            teamId = "8456", playerId = "737066", value = value, matches = matches, penalties = penalties)

    @Test fun perMatchIsTwoDecimalsFromPublishedNumbers() {
        assertEquals("0.85", ScorersFormat.perMatchText(player()))
        assertEquals("0.00", ScorersFormat.perMatchText(player(value = 0, matches = 5)))
        assertNull(ScorersFormat.perMatchText(player(matches = null)))
        assertNull(ScorersFormat.perMatchText(player(matches = 0)))
    }

    @Test fun statsLineCarriesMatchesAndPerMatch() {
        assertEquals("13 مباراة  ،  0.85", ScorersFormat.statsLine(player()))
        assertEquals("13 مباراة  ،  0.00", ScorersFormat.statsLine(player(value = 0, matches = 13)))
        // A published zero is shown as the source's zero, with no per-match figure invented from it.
        assertEquals("0 مباراة", ScorersFormat.statsLine(ScPlayer(rank = 1, name = "X", teamAr = null, teamEn = null,
            teamId = null, playerId = null, value = 0, matches = 0)))
        assertNull(ScorersFormat.statsLine(player(matches = null)))
    }

    @Test fun penaltyTextIsScorersOnlyAndAboveZero() {
        assertEquals("2 ركلة جزاء", ScorersFormat.penaltyText(player(penalties = 2), ScTab.SCORERS))
        assertNull(ScorersFormat.penaltyText(player(penalties = 0), ScTab.SCORERS))
        assertNull(ScorersFormat.penaltyText(player(penalties = null), ScTab.SCORERS))
        assertNull(ScorersFormat.penaltyText(player(penalties = 2), ScTab.ASSISTS))
    }

    @Test fun easternDigitsNeverReachTheScreen() {
        assertEquals("12 مباراة", ScorersFormat.latinDigits("\u0661\u0662 \u0645\u0628\u0627\u0631\u0627\u0629"))
        assertEquals("2026/2027", ScorersFormat.latinDigits("2026/2027"))
        val easternSet = "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669"
        listOfNotNull(
            ScorersFormat.perMatchText(player()),
            ScorersFormat.statsLine(player()),
            ScorersFormat.penaltyText(player(penalties = 1), ScTab.SCORERS),
            ScorersFormat.topLine(15)
        ).forEach { line ->
            line.forEach { ch -> assertEquals("Eastern digit in: $line", -1, easternSet.indexOf(ch)) }
        }
    }

    @Test fun topLineIsTheDepthOfTheList() {
        assertEquals("أفضل 15", ScorersFormat.topLine(15))
        assertEquals("أفضل 9", ScorersFormat.topLine(9))
    }
}
