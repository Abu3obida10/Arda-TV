package com.uobidah.madridtv.screendetails

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lineup is read per fixture, in one shape, with the name falling back the way the feed fills it. */
class PredictedXiTest {

    private fun file() = JSONObject(
        """
        {"fixtures":[
          {"match_key":"other|15:15|a|b","lineup":{"home":{"lineup_status":"confirmed","starters":[
              {"name":"لاعب آخر","slug":"other-player","number":null}]},"away":{"starters":[]}}},
          {"match_key":"mine|20:00|c|d","lineup":{
             "home":{"formation":"4-2-3-1","lineup_status":"probable","starters":[
               {"name":null,"name_latin":"Emiliano Martínez","slug":null,"number":"1","position":"GK","x":10,"y":50},
               {"name":null,"name_latin":"Alexander-Arnold","slug":null,"number":"66","x":29,"y":88},
               {"name":null,"name_latin":null,"slug":"Jindrich-Stanek","number":null,"x":60,"y":35}]},
             "away":{"formation":"3-5-2","lineup_status":"confirmed","starters":[
               {"name":"ستانيك","slug":"Jindrich-Stanek","number":null,"position":"GK","x":50,"y":92}]}}}
        ]}
        """.trimIndent()
    )

    @Test fun theLineupIsTheOneForThisFixture() {
        val l = LineupReader.forMatch(file(), "mine|20:00|c|d")!!
        assertEquals("4-2-3-1", l.home.formation)
        assertEquals(3, l.home.starters.size)
        assertEquals("Emiliano Martínez", l.home.starters[0].name)
        assertEquals("1", l.home.starters[0].number)
        // x is depth and y is across: the keeper is at x 10, the right-back at y 88.
        assertEquals(10, l.home.starters[0].x)
        assertEquals(50, l.home.starters[0].y)
        assertEquals(88, l.home.starters[1].y)
        assertEquals("ستانيك", l.away.starters[0].name)
        assertTrue(l.isProbable)
        // Never the other fixture in the file, whatever it holds.
        assertTrue(l.home.starters.none { it.name == "لاعب آخر" })
    }

    @Test fun theNameFallsBackLatinThenSlugAndSaysWhichItUsed() {
        val l = LineupReader.forMatch(file(), "mine|20:00|c|d")!!
        val latin = l.home.starters[0]
        assertEquals(NameSource.LATIN, latin.from)
        val slugged = l.home.starters.first { it.name.startsWith("Jindrich") }
        assertEquals(NameSource.SLUG, slugged.from)
        assertEquals("a slug is a display name once its hyphens are spaces", "Jindrich Stanek", slugged.name)
        assertEquals(NameSource.NAME, l.away.starters[0].from)
    }

    @Test fun aConfirmedSheetHasNoNumberAndKeepsTheArabicName() {
        val l = LineupReader.forMatch(file(), "mine|20:00|c|d")!!
        assertNull("the confirmed sheet publishes no shirt number", l.away.starters[0].number)
        assertEquals(SheetState.CONFIRMED, l.away.state)
        assertEquals(SheetState.PROBABLE, l.home.state)
    }

    @Test fun thePositionComesFromTheMapOrNotAtAll() {
        val f = JSONObject("""{"position_map":{"11":"GK","32":"RB"},
            "fixtures":[{"match_key":"k","lineup":{"home":{"lineup_status":"probable","starters":[
              {"name":"ب","number":"1","position":"11","x":10,"y":50},
              {"name":"ج","number":"2","position":"32","x":25,"y":88},
              {"name":"د","number":"3","position":"77","x":40,"y":40},
              {"name":"ه","number":"4","x":50,"y":50}]},"away":{"starters":[]}}}]}""")
        val l = LineupReader.forMatch(f, "k")!!
        assertEquals("GK", l.home.starters[0].position)
        assertEquals("RB", l.home.starters[1].position)
        assertNull("a code the map does not know gets no label, never a guess", l.home.starters[2].position)
        assertNull(l.home.starters[3].position)
        // No label must not move the player: his grid position is his own.
        assertEquals(40, l.home.starters[2].x)
        assertEquals(40, l.home.starters[2].y)
    }

    @Test fun aCoordinateIsReadAsPublishedAndNeverRescaled() {
        // A keeper one percent off his own line is x 1, and he must stay there: scaling a small number up to 100 would
        // put him at the opponent's goal in a picture that still looks like a pitch.
        val f = JSONObject("""{"fixtures":[{"match_key":"k","lineup":{"home":{"lineup_status":"probable","starters":[
            {"name":"ح","number":"1","position":"GK","x":1,"y":50},
            {"name":"ط","number":"2","x":0,"y":0},
            {"name":"ي","number":"3","x":101,"y":50},
            {"name":"ك","number":"4","x":50}]},"away":{"starters":[]}}}]}""")
        val l = LineupReader.forMatch(f, "k")!!
        assertEquals(1, l.home.starters[0].x)
        assertEquals(50, l.home.starters[0].y)
        assertEquals(0, l.home.starters[1].x)
        assertNull("outside the grid is no coordinate", l.home.starters[2].x)
        assertNull("a missing axis leaves the player unplaceable", l.home.starters[3].y)
    }

    @Test fun noLineupIsAbsentRatherThanEmpty() {
        assertNull(LineupReader.forMatch(file(), "absent|1|x|y"))
        assertNull(LineupReader.forMatch(null, "mine|20:00|c|d"))
        val bare = JSONObject("""{"fixtures":[{"match_key":"mine|20:00|c|d"}]}""")
        assertNull(LineupReader.forMatch(bare, "mine|20:00|c|d"))
    }

    @Test fun aRowWithNoNameAtAllIsDroppedNotDrawnBlank() {
        val f = JSONObject("""{"fixtures":[{"match_key":"k","lineup":{"home":{"lineup_status":"probable","starters":[
            {"name":null,"name_latin":null,"slug":null,"number":"7","x":10,"y":10},
            {"name":null,"name_latin":"Real Name","number":"8","x":20,"y":20}]},"away":{"starters":[]}}}]}""")
        val l = LineupReader.forMatch(f, "k")!!
        assertEquals(1, l.home.starters.size)
        assertEquals("Real Name", l.home.starters[0].name)
    }
}
