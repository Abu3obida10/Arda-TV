package com.uobidah.madridtv.screenallmatches

import android.view.View
import android.widget.TextView
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDay
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The published rows say which side is home. This reads the real published file and checks that the first-listed
 * team is the home side in the row, in the data, and on the right of the drawn card.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmDataMappingTest {

    private fun published(): JSONArray {
        val f = File("../fixtures/match_live.json")
        assertTrue("fixture missing at ${f.absolutePath}", f.isFile)
        return JSONObject(f.readText()).getJSONArray("rows")
    }

    private fun status(s: String): LiveStatus = when (s) {
        "live" -> LiveStatus.LIVE
        "finished" -> LiveStatus.FINISHED
        "not_started" -> LiveStatus.NOT_STARTED
        else -> LiveStatus.UNKNOWN
    }

    private fun int(o: JSONObject, key: String): Int? = if (o.isNull(key)) null else o.getInt(key)

    /** Three short-named published matches, moved onto today so the screen's tabs can show them. */
    private fun picked(): List<JSONObject> {
        val arr = published()
        val out = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.isNull("home_ar") || o.isNull("away_ar")) continue
            if (o.getString("home_ar").length > 18 || o.getString("away_ar").length > 18) continue
            out += o
            if (out.size == 3) break
        }
        assertEquals(3, out.size)
        return out
    }

    private fun cardOf(o: JSONObject, hour: Int): MatchCard = Samples.card(
        key = o.getString("match_key"),
        at = Samples.ms(Samples.TODAY, hour),
        home = o.getString("home_ar"),
        away = o.getString("away_ar"),
        hs = null,
        aslug = null,
        live = Samples.live(o.getString("match_key"), status(o.optString("status")), int(o, "score_home"), int(o, "score_away"), o.optString("minute").ifEmpty { null }),
        pairs = emptyList(),
        comp = o.optString("competition_ar").ifEmpty { null },
        round = null
    )

    @Test fun thePublishedHomeSideIsTheRowsHomeSide() {
        for ((i, o) in picked().withIndex()) {
            val card = cardOf(o, 15 + i)
            val row = AmRows.build(card, emptySet(), Samples.cairo, Samples.nowMs, Samples.TODAY)
            assertEquals(o.getString("home_ar"), row.homeName)
            assertEquals(o.getString("away_ar"), row.awayName)
            assertEquals(int(o, "score_home"), row.scoreHome)
            assertEquals(int(o, "score_away"), row.scoreAway)
        }
    }

    @Test fun thePublishedHomeSideIsDrawnOnTheRight() {
        val cards = picked().mapIndexed { i, o -> cardOf(o, 15 + i) }
        for (l in AmLayout.values()) {
            val s = Harness.screen(Harness.tv, l, DataResult.Ok(listOf(MatchDay(Samples.TODAY, cards))), emptySet())
            for (card in cards) {
                val shell = Harness.byTag<View>(s, "card:${card.matchKey}")
                assertNotNull("$l drew no card for ${card.matchKey}", shell)
                val home = Harness.byTag<View>(shell!!, "name:home") as TextView
                val away = Harness.byTag<View>(shell, "name:away") as TextView
                assertEquals("$l home name", card.homeNameAr, home.text.toString())
                assertEquals("$l away name", card.awayNameAr, away.text.toString())
                assertTrue(
                    "$l: ${card.homeNameAr} should be right of ${card.awayNameAr}",
                    Harness.absRect(home, s).left > Harness.absRect(away, s).left
                )
            }
        }
    }

    @Test fun aPublishedNullScoreIsAbsentNotZero() {
        val arr = published()
        var found = false
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.isNull("home_ar") || o.isNull("away_ar") || !o.isNull("score_home")) continue
            val card = cardOf(o, 15)
            val row = AmRows.build(card, emptySet(), Samples.cairo, Samples.nowMs, Samples.TODAY)
            assertNull("no score is published, so none is shown", row.scoreHome)
            val s = Harness.screen(Harness.tv, AmLayout.GRID, DataResult.Ok(listOf(MatchDay(Samples.TODAY, listOf(card)))), emptySet())
            val shell = Harness.byTag<View>(s, "card:${card.matchKey}")
            assertNotNull(shell)
            assertNull("no score view for a match without a published score", Harness.byTag<View>(shell!!, "score:home"))
            assertNull(Harness.byTag<View>(shell, "score:away"))
            found = true
            break
        }
        assertTrue("the published file has a row with no score", found)
    }
}
