package com.uobidah.madridlauncher.harness

import com.uobidah.madridlauncher.data.MatchJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The live tick file carries every match, and the app has to read the row for
 * each club it follows, not only the one match it picked for the island.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class LiveTicksAllTest {

    private val raw = """
    {
      "generated_utc": "2026-12-08T18:34:10Z",
      "matches": {
        "2026-12-08|18:15|al-ahly|zamalek": {
          "status": "live", "minute": 34, "home_goals": 1, "away_goals": 0,
          "status_text": null, "coverage": "full", "events": []
        },
        "2026-12-08|20:00|real-madrid|sevilla": {
          "status": "live", "minute": 12, "home_goals": 0, "away_goals": 2,
          "coverage": "full", "events": []
        },
        "2026-12-09|20:00|manchester-united|chelsea": {
          "status": "scheduled", "minute": null, "home_goals": null, "away_goals": null,
          "coverage": "full", "events": []
        }
      }
    }
    """.trimIndent()

    @Test
    fun everyRowIsRead() {
        val all = MatchJson.liveTicks(raw)
        assertEquals("every match in the file is read, not one", 3, all.size)
        assertEquals(1, all["2026-12-08|18:15|al-ahly|zamalek"]?.homeGoals)
        assertEquals(34, all["2026-12-08|18:15|al-ahly|zamalek"]?.minute)
        assertEquals(2, all["2026-12-08|20:00|real-madrid|sevilla"]?.awayGoals)
        assertNull(all["2026-12-09|20:00|manchester-united|chelsea"]?.homeGoals)
        println("LIVETICKS keys=" + all.keys)
    }

    @Test
    fun oneRowReadStillMatchesTheWholeFile() {
        val one = MatchJson.liveTick(raw, "2026-12-08|18:15|al-ahly|zamalek")
        val all = MatchJson.liveTicks(raw)
        assertNotNull(one)
        assertEquals(one, all["2026-12-08|18:15|al-ahly|zamalek"])
        assertNull("a key the file does not carry is null, not a blank tick", MatchJson.liveTick(raw, "nope"))
        assertNull(MatchJson.liveTicks(raw)["nope"])
    }
}
