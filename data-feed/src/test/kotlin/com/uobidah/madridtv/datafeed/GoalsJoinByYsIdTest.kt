package com.uobidah.madridtv.datafeed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** match_scorers carries the ysscores match id that match_channels carries, so the goals join on it, never on a name. */
class GoalsJoinByYsIdTest {

    private fun channels(ys: String?) = """{"schema":2,"matches":[{"match_key":"2026-12-06|18:00|new|key","date":"2026-12-06",
        "kickoff_gmt":"18:00","kickoff_utc":"2026-12-06T18:00:00Z","home":"هوم","away":"أواي","status":"confirmed",
        "commentator_state":"none",${if (ys == null) "" else "\"ys_match_id\":\"$ys\","}"pairs":[]}]}""".trimIndent()

    private fun scorers(rows: String) = """{"schema":1,"rows":[$rows]}"""

    private fun row(key: String, ys: String?, player: String) = """{"match_key":"$key",${if (ys == null) "" else "\"ys_match_id\":\"$ys\","}
        "date":"2026-12-06","kickoff_utc":"2026-12-06T18:00:00Z","competition":"c","home_name_ar":"هوم","away_name_ar":"أواي",
        "final_score":[1,0],"scorers":[{"player_name_ar":"$player","side":"home","minute":23}]}"""

    private fun goals(channelsJson: String, scorersJson: String): List<String> {
        val rows = BroadcastParser.parse(channelsJson).value!!.first
        val sc = ScorersParser.parse(scorersJson).value!!.first
        return CardJoin.cards(rows, emptyList(), sc, null, emptyMap(), 0L).single().goals.map { it.playerNameAr }
    }

    @Test
    fun aCardWhoseKeyMissesTakesTheGoalsOfItsOwnYsMatchId() {
        assertEquals(listOf("محمد صلاح"), goals(channels("38158427"), scorers(row("2026-12-06|18:00|old|key", "38158427", "محمد صلاح"))))
    }

    @Test
    fun twoRowsClaimingTheSameYsIdGiveNoGoals() {
        val rows = row("2026-12-06|18:00|a|b", "38158427", "أ") + "," + row("2026-12-06|18:00|c|d", "38158427", "ب")
        assertTrue(goals(channels("38158427"), scorers(rows)).isEmpty())
    }

    @Test
    fun aCardWithoutTheIdKeepsItsOwnKeyOnly() {
        assertTrue(goals(channels(null), scorers(row("2026-12-06|18:00|other|key", "38158427", "ج"))).isEmpty())
    }

    @Test
    fun theExactKeyStillWins() {
        assertEquals(listOf("س"), goals(channels("38158427"), scorers(row("2026-12-06|18:00|new|key", null, "س"))))
    }
}
