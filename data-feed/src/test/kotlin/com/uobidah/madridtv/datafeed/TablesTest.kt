package com.uobidah.madridtv.datafeed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TablesTest {

    private val json = """
        {"schema":1,"updated_at":"2026-12-05T19:00:00.000Z","tables":[
          {"league_id":"87","league_name_latin":"LaLiga","state":"ok","rows":[
            {"rank":1,"ys_team_id":"8634","name_ar":"برشلونة","crest":"https://images.example/1.png","points":40,"won":12,"drawn":4,"lost":1,"goals_for":40,"goals_against":12},
            {"rank":2,"name_ar":"ريال مدريد","crest":"http://insecure.example/2.png","points":38,"won":11,"drawn":5,"lost":1,"goals_for":35,"goals_against":10}
          ]},
          {"league_id":"59","league_name_latin":"Eliteserien","state":"incomplete_names","rows":[
            {"rank":1,"name_ar":"فيكينغ","points":10,"won":3,"drawn":1,"lost":0,"goals_for":9,"goals_against":2}
          ]},
          {"league_id":"9322","league_name_latin":"2. Division A","state":"error","rows":[]}
        ]}
    """.trimIndent()

    @Test fun readsTheTablesInFileOrderAndKeepsTheFlag() {
        val read = TableParser.parse(json).value!!
        assertEquals(2, read.tables.size)
        val la = read.tables[0]
        assertEquals("87", la.id); assertTrue(la.complete); assertEquals(2, la.rows.size)
        assertEquals(1, la.rows[0].rank); assertEquals("برشلونة", la.rows[0].nameAr); assertEquals(40, la.rows[0].points)
        assertEquals("https://images.example/1.png", la.rows[0].crestUrl)
        assertFalse(read.tables[1].complete)
    }

    @Test fun aCrestThatIsNotHttpsIsNotKeptAndAMissingNumberIsZero() {
        val row = TableParser.parse(json).value!!.tables[0].rows[1]
        assertNull(row.crestUrl)
        assertNull(row.teamId)
        assertEquals(35, row.goalsFor)
    }

    @Test fun aTableWithNoRowsIsDropped() {
        val read = TableParser.parse(json).value!!
        assertTrue(read.tables.none { it.id == "9322" })
    }
}
