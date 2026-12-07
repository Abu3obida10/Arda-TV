package com.uobidah.madridlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A row whose time the feed does not know used to vanish: getString("kickoff_utc")
 * threw on a JSON null and the parse loop skipped the whole fixture. A dropped
 * row is indistinguishable from a fixture that never existed, so the row has to
 * reach the list with an unknown time instead.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class NullKickoffTest {

    private val feed = """
        {"matches":[
          {"match_key":"caf-1","home_ar":"أورلاندو بايرتس","away_ar":"ستيلينبوش","status":"postponed",
           "kickoff_utc":null,"channel_ar":"بي إن سبورت 1","score_home":null,"score_away":null},
          {"match_key":"caf-2","home_ar":"الأهلي","away_ar":"الهلال","status":"finished",
           "kickoff_utc":null,"score_home":2,"score_away":1},
          {"match_key":"ok-1","home_ar":"ريال مدريد","away_ar":"أوساسونا","status":"not_started",
           "kickoff_utc":"2026-12-13T20:00:00Z"}
        ]}
    """.trimIndent()

    @Test
    fun aRowWithNoKickoffStillReachesTheList() {
        val list = MatchJson.matchList(feed)
        assertEquals("a row with no kickoff was dropped", 3, list.size)
        val postponed = list.first { it.key == "caf-1" }
        assertNull("a postponed row must carry no time, not a made-up one", postponed.kickoff)
        assertEquals("postponed", postponed.status)
        assertEquals("الوقت مش معروف", MatchJson.kickoffLabel(postponed))
        assertEquals("الوقت مش معروف", MatchJson.matchWhenLabel(postponed))
    }

    @Test
    fun aFinishedRowWithNoKickoffKeepsItsScore() {
        val finished = MatchJson.matchList(feed).first { it.key == "caf-2" }
        assertEquals(2, finished.scoreHome)
        assertEquals(1, finished.scoreAway)
        assertEquals("finished", finished.status)
        assertTrue("an unknown time must read as unknown, never as midnight", MatchJson.kickoffLabel(finished).contains("مش معروف"))
    }
}
