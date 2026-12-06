package com.uobidah.madridtv

import com.uobidah.madridtv.datafeed.AlertParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * `match_alerts.json` as the collector publishes it, read into the contract the notifier uses.
 *
 * The kickoff is the field the post-match rule leans on: without it a lineup for a match that finished hours ago looks
 * as fresh as a goal scored a minute ago, because the collector stamps a lineup with the file's own build time.
 */
class AlertFileCarriesTheKickoffTest {
    private val file = """
        {
          "schema": 1,
          "updated_at": "2026-12-05T23:58:40.724Z",
          "window_hours": 24,
          "alerts": [
            {
              "id": "2026-12-05|15:00|manchester-united|coventry-city|lineup",
              "kind": "lineup",
              "match_key": "2026-12-05|15:00|manchester-united|coventry-city",
              "ts_utc": "2026-12-05T23:58:40.724Z",
              "first_seen_utc": "2026-12-05T23:58:40.724Z",
              "kickoff_utc": "2026-12-05T15:00:00Z",
              "competition_ar": "الدوري الإنجليزي",
              "home_name_ar": "مانشستر يونايتد",
              "away_name_ar": "كوفنتري",
              "formation": { "home": "4-2-3-1", "away": "4-2-3-1" }
            },
            {
              "id": "2026-12-05|17:30|a|b|yellow_card",
              "kind": "yellow_card",
              "match_key": "2026-12-05|17:30|a|b",
              "first_seen_utc": "2026-12-05T18:12:00Z",
              "minute": 41,
              "team": "ريال مدريد",
              "player": "كامافينغا"
            }
          ]
        }
    """.trimIndent()

    @Test fun theKickoffAndBothClubNamesAreReadFromTheFile() {
        val feed = AlertParser.parse(file).value!!
        val lineup = feed.alerts.first { it.kind == "lineup" }
        assertEquals(1_796_482_800_000L, lineup.kickoffUtcMs)
        assertEquals("مانشستر يونايتد", lineup.homeNameAr)
        assertEquals("كوفنتري", lineup.awayNameAr)
        assertEquals("4-2-3-1", lineup.formationHome)
    }

    @Test fun anAlertWithoutAKickoffIsStillReadAndCarriesNone() {
        val feed = AlertParser.parse(file).value!!
        val card = feed.alerts.first { it.kind == "yellow_card" }
        assertNull(card.kickoffUtcMs)
        assertEquals(41, card.minute)
        assertEquals("كامافينغا", card.playerAr)
    }
}
