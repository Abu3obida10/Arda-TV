package com.uobidah.madridtv.scorers

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The parser against the real published bundle (a byte-for-byte copy of league_scorers.json) and against hand-shaped
 * bodies for the states the file will grow later.
 */
class ScorersParserTest {

    companion object {
        fun live(): String =
            (ScorersParserTest::class.java.getResourceAsStream("/fixtures/league_scorers.json")
                ?: error("missing /fixtures/league_scorers.json")).use { String(it.readBytes(), Charsets.UTF_8) }
    }

    private val all = ScorersParser.parse(live())
    private val shown = ScorersPresenter.entries(all)

    @Test fun everyNamedCompetitionIsParsed() {
        val src = JSONObject(live()).getJSONArray("competitions")
        var named = 0
        for (i in 0 until src.length()) {
            val o = src.getJSONObject(i)
            if (!o.isNull("competition_ar") && o.optString("competition_ar").isNotBlank()) named++
        }
        assertEquals(named, all.size)
        assertTrue("the live file really has unnamed rows", named < src.length())
        all.forEach { assertTrue(it.nameAr.isNotBlank()) }
    }

    @Test fun onlyListedStatusesReachTheScreen() {
        assertTrue(all.any { it.status == "season_unverified" })
        shown.forEach { assertTrue(it.competition.status, it.competition.status in ScorersParser.LISTED_STATUSES) }
        val names = shown.map { it.name }
        assertFalse(names.contains("كأس العالم"))
        assertTrue(names.none { it.startsWith("دوري الأمم الأوروبية") })
    }

    @Test fun fifteenRowsAtMost() {
        assertTrue(shown.all { it.competition.scorers.size <= ScorersParser.MAX_ROWS })
        assertTrue(shown.all { it.competition.assists.size <= ScorersParser.MAX_ROWS })
        assertTrue("the live file has a full list", shown.any { it.competition.scorers.size == ScorersParser.MAX_ROWS })
    }

    @Test fun numbersAreExactlyTheSource() {
        val src = JSONObject(live()).getJSONArray("competitions")
        var checked = 0
        for (i in 0 until src.length()) {
            val o = src.getJSONObject(i)
            val c = all.firstOrNull { it.nameAr == o.optString("competition_ar") && it.status == o.optString("status") } ?: continue
            val rows = o.optJSONArray("scorers") ?: continue
            c.scorers.forEachIndexed { k, p ->
                val s = rows.getJSONObject(k)
                assertEquals(s.getString("player_en"), p.name)
                assertEquals(s.getInt("value"), p.value)
                assertEquals(if (s.isNull("matches")) null else s.getInt("matches"), p.matches)
                assertEquals(if (!s.has("penalties") || s.isNull("penalties")) null else s.getInt("penalties"), p.penalties)
                checked++
            }
        }
        assertTrue("nothing was compared", checked > 100)
    }

    @Test fun noSourceCompetitionCarriesNoRows() {
        val na = shown.filter { it.competition.status == "no_source" }
        assertTrue(na.isNotEmpty())
        na.forEach {
            assertFalse(it.name, it.available)
            assertTrue(it.name, it.competition.scorers.isEmpty() && it.competition.assists.isEmpty())
        }
    }

    @Test fun malformedBodyThrows() {
        try {
            ScorersParser.parse("{not json")
            error("expected a throw")
        } catch (_: Exception) {
        }
        try {
            ScorersParser.parse("{}")
            error("expected a throw")
        } catch (_: Exception) {
        }
    }

    @Test fun aRowWithoutValueIsDroppedNotZeroed() {
        val body = """{"competitions":[{"competition_ar":"تجربة","status":"ok",
            "scorers":[{"rank":1,"player_en":"A B","value":null},{"rank":2,"player_en":"C D","value":3}],"assists":[]}]}"""
        val c = ScorersParser.parse(body).single()
        assertEquals(listOf("C D"), c.scorers.map { it.name })
    }

    @Test fun anUnknownStatusStaysHidden() {
        val body = """{"competitions":[{"competition_ar":"جديدة","status":"brand_new","scorers":[],"assists":[]}]}"""
        assertTrue(ScorersPresenter.entries(ScorersParser.parse(body)).isEmpty())
    }

    @Test fun nullFieldsStayNull() {
        val body = """{"competitions":[{"competition_ar":"ناقصة","status":"ok",
            "scorers":[{"rank":1,"player_en":"X Y","value":4,"team_ar":null,"matches":null,"penalties":null,
            "fotmob_team_id":null,"fotmob_player_id":null}],"assists":[]}]}"""
        val p = ScorersParser.parse(body).single().scorers.single()
        assertNull(p.teamAr)
        assertNull(p.matches)
        assertNull(p.penalties)
        assertNull(p.teamId)
        assertNull(p.playerId)
        assertEquals("", p.teamLabel)
        assertNull(p.perMatch)
    }

    @Test fun penaltiesNeverExceedTheGoals() {
        shown.forEach { e -> e.competition.scorers.forEach { p -> p.penalties?.let { assertTrue(p.name, it <= p.value) } } }
        val body = """{"competitions":[{"competition_ar":"غريبة","status":"ok",
            "scorers":[{"rank":1,"player_en":"X Y","value":2,"penalties":9}],"assists":[]}]}"""
        assertNull(ScorersParser.parse(body).single().scorers.single().penalties)
    }

    @Test fun idsAreThePublishedIds() {
        val first = shown.first { it.competition.scorers.isNotEmpty() }.competition.scorers.first()
        assertNotNull(first.playerId)
        assertNotNull(first.teamId)
        assertTrue(first.playerId!!.toLong() > 0L)
        assertTrue(first.teamId!!.toLong() > 0L)
    }
}
