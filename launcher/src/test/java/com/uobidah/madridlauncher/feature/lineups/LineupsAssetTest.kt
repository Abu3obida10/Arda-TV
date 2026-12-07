package com.uobidah.madridlauncher.feature.lineups

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The seed file the lineups screen draws from, pinned to what the lane's export
 * actually carries.
 *
 * This exists because the export's shape changed under the app once already: the
 * fixtures array moved under `matches`, the sides moved under `sides`, and the
 * screen went quiet with no error. A count that is wrong here means the shape
 * moved again, and it should fail loudly rather than draw an empty list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class LineupsAssetTest {

    private fun text(v: String?): Boolean = v != null && v.isNotBlank() && v != "null"

    @Test
    fun theSeedCarriesWhatTheScreenDraws() {
        val raw = RuntimeEnvironment.getApplication().assets
            .open("expected_lineups.json").use { it.reader(Charsets.UTF_8).readText() }
        val fixtures = JSONObject(raw).getJSONArray("fixtures")

        var named = 0
        var withPhoto = 0
        var confirmedSides = 0
        var sidesWithPositions = 0
        for (i in 0 until fixtures.length()) {
            val f = fixtures.getJSONObject(i)
            for (key in listOf("home", "away")) {
                val side = f.optJSONObject(key) ?: continue
                if (side.optString("status") == "confirmed") confirmedSides++
                if (side.optBoolean("has_field_positions", false)) sidesWithPositions++
                val starters = side.optJSONArray("starters") ?: continue
                for (j in 0 until starters.length()) {
                    val p = starters.getJSONObject(j)
                    if (text(p.optString("n"))) named++
                    if (text(p.optString("photo"))) withPhoto++
                }
            }
        }

        println("HARNESS lineups seed fixtures=${fixtures.length()} named=$named photos=$withPhoto confirmed=$confirmedSides positions=$sidesWithPositions")
        assertEquals("fixtures in the seed", 48, fixtures.length())
        assertEquals("starters with an Arabic name", 961, named)
        assertEquals("starters with a photo url", 1047, withPhoto)
        assertEquals("sides the feed calls confirmed", 28, confirmedSides)
        assertEquals("sides carrying field positions", 92, sidesWithPositions)
    }
}
