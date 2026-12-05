package com.uobidah.madridtv.screendetails

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * team_stats.json is read row by row, and absence is the rule that matters most: a field the file does not publish
 * comes back null, never zero, and a real 0 comes back as 0. A file that cannot be read whole is not read at all.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TeamStatsReaderTest {

    @Test
    fun readsTheFullRowByItsMatchKey() {
        val m = TeamStatsFixtures.full
        assertEquals(TeamStatsFixtures.FULL_KEY, m.matchKey)
        val h = m.home!!
        assertEquals("8315", h.ysTeamId)
        assertEquals("الدوري الإسباني", h.competitionAr)
        assertEquals(9, h.position)
        assertEquals(13, h.played)
        assertEquals(5, h.won)
        assertEquals(4, h.drawn)
        assertEquals(4, h.lost)
        assertEquals(19, h.goalsFor)
        assertEquals(15, h.goalsAgainst)
        assertEquals(4, h.goalDiff)
        assertEquals(19, h.points)
        assertEquals(5, h.cleanSheets)
        assertEquals(26, h.yellowCards)
        assertEquals(2, h.redCards)
        assertEquals(2, h.penalties)
        assertEquals(1, h.penaltiesMissed)
        assertEquals(6, h.woodwork)
        assertEquals(54.54, h.possession!!, 0.001)
        assertEquals(15.08, h.shots!!, 0.001)
        assertEquals(4.54, h.shotsOnTarget!!, 0.001)
        assertEquals(3, h.form.size)
        assertEquals("W", h.form[0].result)
        assertEquals(1, h.scorers.size)
        assertEquals("أليكس بيرينغر", h.scorers[0].name)
        assertEquals(5, h.scorers[0].value)
        assertEquals(15, h.scorers[0].rank)
        assertEquals(1, h.assists.size)
        assertEquals(4, h.assists[0].value)
        assertEquals("إيدين تيرزيتش", h.coach)
        assertEquals(26, h.squad!!.size)
        assertEquals(5, h.squad!!.foreign)
        assertEquals(26.2, h.squad!!.avgAge!!, 0.001)
        assertEquals("€ 229.8M", h.squad!!.marketValue)
    }

    @Test
    fun readsTheAwaySideOfTheSameRow() {
        val a = TeamStatsFixtures.full.away!!
        assertEquals("8633", a.ysTeamId)
        assertEquals(2, a.position)
        assertEquals(12, a.won)
        assertEquals(0, a.drawn)
        assertEquals(38, a.goalsFor)
        assertEquals(13, a.goalsAgainst)
        assertEquals(36, a.points)
        assertEquals(55.53, a.possession!!, 0.001)
        assertEquals(2, a.scorers.size)
        assertEquals("كيليان مبابي", a.scorers[0].name)
        assertEquals(14, a.scorers[0].value)
        assertEquals(4, a.assists.size)
        assertEquals("جوزيه مورينيو", a.coach)
        assertEquals(27, a.squad!!.size)
        assertEquals("€ 1.4B", a.squad!!.marketValue)
    }

    @Test
    fun findsTheRowByYsMatchIdWhenTheCardHasNoMatchKey() {
        val m = TeamStatsFixtures.fullById
        assertEquals(TeamStatsFixtures.FULL_KEY, m.matchKey)
        assertEquals(2, m.away!!.position)
    }

    @Test
    fun aSideWithNoSeasonBlockKeepsItsStandingsRowAndInventsNothing() {
        val h = TeamStatsFixtures.half.home!!
        assertEquals(2, h.position)
        assertEquals(0, h.played)
        assertEquals(0, h.goalsFor)
        // Absent on this side, and never computed from the other numbers.
        assertNull(h.goalsAgainst)
        assertNull(h.cleanSheets)
        assertNull(h.yellowCards)
        assertNull(h.possession)
        assertNull(h.coach)
        assertNull(h.squad)
        assertTrue(h.scorers.isEmpty())
        assertEquals(3, h.form.size)
        val a = TeamStatsFixtures.half.away!!
        assertEquals(0, a.goalsAgainst)
        assertEquals(47.0, a.possession!!, 0.001)
    }

    @Test
    fun aFixtureWithNeitherStandingsNorSeasonReadsOnlyWhatItHas() {
        val m = TeamStatsFixtures.neither
        assertNull(m.home!!.position)
        assertNull(m.home!!.played)
        assertNull(m.away!!.position)
        assertNull(m.home!!.coach)
        assertEquals("روبرت إليوت", m.away!!.coach)
        assertEquals(3, m.home!!.form.size)
        assertTrue(m.home!!.scorers.isEmpty())
    }

    @Test
    fun aSchemaOtherThanOneIsNotReadHalfWay() {
        val root = TeamStatsFixtures.root(TeamStatsFixtures.FULL_ID, TeamStatsFixtures.FULL_JSON, schema = 2)
        assertNull(TeamStatsReader.find(root, TeamStatsFixtures.FULL_KEY, null))
        assertNull(TeamStatsReader.find(root, null, TeamStatsFixtures.FULL_ID))
    }

    @Test
    fun aFileThatCannotBeReadWholeIsNotReadAtAll() {
        assertNull(TeamStatsReader.find(null, TeamStatsFixtures.FULL_KEY, null))
        assertNull(TeamStatsReader.find(JSONObject("{\"schema\":1,\"matches\":[]}"), TeamStatsFixtures.FULL_KEY, null))
        assertNull(TeamStatsReader.find(JSONObject("{\"schema\":1}"), TeamStatsFixtures.FULL_KEY, null))
        assertNull(TeamStatsReader.find(JSONObject("{\"schema\":1,\"matches\":{}}"), TeamStatsFixtures.FULL_KEY, null))
    }

    @Test
    fun anUnknownFixtureIsNull() {
        val root = TeamStatsFixtures.root(TeamStatsFixtures.FULL_ID, TeamStatsFixtures.FULL_JSON)
        assertNull(TeamStatsReader.find(root, "2026-12-06|15:15|other|match", "999"))
    }

    @Test
    fun aRowWithNoSideAtAllIsNull() {
        val root = JSONObject("{\"schema\":1,\"matches\":{\"1\":{\"match_key\":\"k\"}}}")
        assertNull(TeamStatsReader.find(root, "k", "1"))
    }

    @Test
    fun numbersPrintedAsTextAreRead() {
        val row = "{\"match_key\":\"k\",\"home\":{\"ys_team_id\":\"1\",\"avg_possession\":\"52.46%\",\"shots_per_match\":\"1,234\",\"position\":\"7\",\"top_scorers\":[{\"rank\":\"3\",\"player_ar\":\"لاعب\",\"value\":\"9\"}]}}"
        val m = TeamStatsReader.find(TeamStatsFixtures.root("1", row), "k", null)!!
        val h = m.home!!
        assertEquals(52.46, h.possession!!, 0.001)
        assertEquals(1234.0, h.shots!!, 0.001)
        assertEquals(7, h.position)
        assertEquals(9, h.scorers[0].value)
        assertEquals(3, h.scorers[0].rank)
    }

    @Test
    fun aValueThatArrivesInArabicIndicDigitsIsConvertedBeforeItIsDrawn() {
        // The app draws Latin digits: in the kit's font the Arabic-Indic five is a ring that reads as a zero. The digits
        // below are JSON escapes because they are the input to this test, never something the module writes or draws.
        val row = """{"match_key":"k","home":{"ys_team_id":"1","position":"\u0667","avg_possession":"\u0665\u0662.\u0664\u0666%","coach":{"name_ar":"مدرب \u0665"},"squad":{"market_value":"€ \u0661\u0662\u0663M"},"top_scorers":[{"rank":"\u0663","player_ar":"لاعب \u0669","value":"\u0665"}]}}"""
        val h = TeamStatsReader.find(TeamStatsFixtures.root("1", row), "k", null)!!.home!!
        assertEquals(7, h.position)
        assertEquals(52.46, h.possession!!, 0.001)
        assertEquals("مدرب 5", h.coach)
        assertEquals("€ 123M", h.squad!!.marketValue)
        assertEquals(3, h.scorers[0].rank)
        assertEquals("لاعب 9", h.scorers[0].name)
        assertEquals(5, h.scorers[0].value)
    }

    @Test
    fun aScorerLineWithoutANameIsDroppedRatherThanDrawnEmpty() {
        val row = "{\"match_key\":\"k\",\"home\":{\"ys_team_id\":\"1\",\"position\":2,\"top_scorers\":[{\"rank\":3,\"value\":9},{\"rank\":4,\"player_ar\":\"لاعب\",\"value\":1}]}}"
        val m = TeamStatsReader.find(TeamStatsFixtures.root("1", row), "k", null)!!
        assertEquals(1, m.home!!.scorers.size)
        assertEquals("لاعب", m.home!!.scorers[0].name)
    }
}
