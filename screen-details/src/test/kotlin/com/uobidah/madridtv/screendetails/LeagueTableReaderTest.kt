package com.uobidah.madridtv.screendetails

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The league table, read from real published rows. What is asserted here is the contract the file states about itself
 * and the join that finds his match's league: by team id, never by name, and nothing drawn for a league the publisher
 * has marked as not drawable.
 */
class LeagueTableReaderTest {

    private val root = JSONObject(File("../fixtures/match_table_sample.json").readText())

    private fun table(home: String?, away: String? = null) = LeagueTableReader.find(root, home, away)

    @Test
    fun theTableIsFoundByTeamIdAndCarriesTheWholeLeague() {
        val t = table("9825") ?: error("no table for the Premier League's first club")
        assertEquals("Premier League", t.leagueLatin)
        assertEquals(20, t.rows.size)
        assertEquals(listOf(1, 2, 3), t.rows.take(3).map { it.rank })
        assertTrue("the rows are not in rank order", t.rows.mapNotNull { it.rank } == t.rows.mapNotNull { it.rank }.sorted())
        val first = t.rows.first()
        assertEquals("أرسنال", first.name)
        assertEquals(30, first.points)
    }

    @Test
    fun theTwoSidesOfTheMatchAreMarkedAndNobodyElseIs() {
        val t = table("9825", "9826") ?: error("no table")
        assertEquals(2, t.highlighted)
        assertTrue(t.rows.first { it.isMatchSide }.name.isNotBlank())
        assertEquals(1, table("9825")!!.highlighted)   // one side known: one row highlighted, not two
    }

    @Test
    fun aLeagueThePublisherMarkedNotDrawableIsNeverDrawn() {
        // The file's own note: only "ok" may be drawn, and incomplete_names, error and no_rows must not be drawn until
        // the names exist. The rows below are real ones, published under each of those states.
        for (state in listOf("incomplete_names", "error", "no_rows")) {
            val one = JSONObject(
                """{"schema":1,"tables":[{"league_id":"47","league_name_latin":"Premier League","state":"$state",
                   "rows":[{"rank":1,"ys_team_id":"9825","name_ar":"أرسنال","points":30}]}]}"""
            )
            assertNull("a $state league was drawn", LeagueTableReader.find(one, "9825", null))
        }
    }

    @Test
    fun anIdInNoDrawableTableGetsNoBlock() {
        assertNull(table("no-such-team"))
        assertNull(table(null, null))
        assertNull(LeagueTableReader.find(null, "9825", null))
        val broken = JSONObject("""{"schema": 2, "tables": []}""")
        assertNull("a schema other than 1 is not read half-way", LeagueTableReader.find(broken, "9825", null))
    }

    @Test
    fun aCupTieBetweenTwoLeaguesDrawsNoTableAtAll() {
        // A Premier League club against a Championship club, each id sitting in its own drawable table. Neither table
        // holds both, so the file cannot say which league this fixture is in. Drawing the Premier League under a cup
        // tie would put the wrong twenty rows, with the wrong points, under his match - worse than drawing nothing.
        assertNull("a cross-league fixture drew a table", table("9825", "8549"))
        assertNull("a cross-league fixture drew a table", table("8549", "9825"))
    }

    @Test
    fun oneIdInTwoDrawableTablesDrawsNothingBecauseTheFileCannotSayWhichLeague() {
        // The same club listed in a league table and in a group table, both drawable: this is the shape that put a
        // group table under a league match. One known side and a tie at the top means no answer.
        val two = JSONObject(
            """{"schema":1,"tables":[
               {"league_id":"1","league_name_latin":"Premier League","state":"ok",
                "rows":[{"rank":1,"ys_team_id":"900","name_ar":"نادي أ","points":30},
                        {"rank":2,"ys_team_id":"901","name_ar":"نادي ب","points":27}]},
               {"league_id":"2","league_name_latin":"Grp. A","state":"ok",
                "rows":[{"rank":1,"ys_team_id":"900","name_ar":"نادي أ","points":6},
                        {"rank":2,"ys_team_id":"950","name_ar":"نادي ج","points":3}]}]}"""
        )
        assertNull("a club in two drawable tables drew one of them", LeagueTableReader.find(two, "900", null))
        // With both sides known the league table wins on both ids, which is the answer the file does support.
        val t = LeagueTableReader.find(two, "900", "901")
        assertEquals("Premier League", t?.leagueLatin)
        assertEquals(2, t?.highlighted)
    }

    @Test
    fun theLongestNameInTheLeagueIsCarriedWhole() {
        // The clipping assertions are measured with this name, so it has to survive the reader first.
        // Preston North End is the longest Arabic club name the file publishes, and it is in the Championship.
        val champId = root.getJSONArray("tables").getJSONObject(1).getJSONArray("rows").getJSONObject(0).getString("ys_team_id")
        val t = table(champId)!!
        val longest = t.rows.maxByOrNull { it.name.length }!!
        assertEquals(17, longest.name.length)
        assertEquals("بريستون نورث إيند", longest.name)
    }
}
