package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDetails
import com.uobidah.madridtv.contracts.DataResult
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The page on the sheets the feed published at 2026-12-05 09:31Z, not on a hand-written fixture: one match whose
 * starters carry layout coordinates, and one whose side has no sheet yet. Nothing here is invented; the coordinates
 * are the feed's own, published as "layout", so the grid is a formation diagram and is never described as tracked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RealLineupRenderTest {

    private val out = File("build/renders").apply { mkdirs() }

    private fun rows(): List<JSONObject> {
        val t = RealLineupRenderTest::class.java.getResourceAsStream("/real/ys_lineups_1205_0931.json")!!.bufferedReader().readText()
        val a = JSONObject(t).getJSONArray("rows")
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    private fun placed(r: JSONObject): Boolean = listOf("home", "away").all { k ->
        val st = r.optJSONObject(k)?.optJSONArray("starters") ?: return@all false
        st.length() == 11 && (0 until st.length()).all { i ->
            val p = st.getJSONObject(i)
            p.has("x") && !p.isNull("x") && p.has("y") && !p.isNull("y")
        }
    }

    /** The fixture as the detail payload hands it over: one key, one lineup object, the row's own sides inside it. */
    private fun lineupOf(r: JSONObject): LineupXi? {
        val root = JSONObject()
        val fixture = JSONObject()
        val lineup = JSONObject()
        val status = r.optString("lineup_status")
        for (k in listOf("home", "away")) {
            val side = JSONObject(r.getJSONObject(k).toString())
            if (status.isNotEmpty() && !side.has("lineup_status")) side.put("lineup_status", status)
            lineup.put(k, side)
        }
        fixture.put("lineup", lineup)
        root.put(r.getString("id"), fixture)
        return LineupReader.forMatch(root, r.getString("id"))
    }

    private fun card(r: JSONObject) = MatchCard(
        "real|" + r.getString("id"), java.time.Instant.parse(r.getString("kickoff_utc")).toEpochMilli(),
        "", "", r.getString("home_name"), r.getString("away_name"), "", "",
        null, null, null, emptyList(), emptyList(), CommentatorState.UNKNOWN, null
    )

    private fun details(r: JSONObject) = MatchDetails(
        "real|" + r.getString("id"), java.time.Instant.parse(r.getString("kickoff_utc")).toEpochMilli(),
        null, null, null, null, emptyList(), null, null, null
    )

    private fun render(name: String, r: JSONObject, lineup: LineupXi?) {
        RuntimeEnvironment.setQualifiers("w1575dp-h728dp-land-260dpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        val v = DetailsView(ctx)
        v.bind(DetailsModel.build(card(r), DataResult.Ok(details(r)), lineup = lineup))
        val w = 2532
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, w, v.measuredHeight)
        val bmp = Bitmap.createBitmap(w, v.measuredHeight, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(out, "real-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("REAL " + name + " height=" + v.measuredHeight)
    }

    @Test
    fun thePageOnThePublishedSheetWithCoordinates() {
        val r = rows().first { it.getString("home_name") == "تشيلسي" }
        val lu = lineupOf(r) ?: error("the published row did not read")
        assertEquals(11, lu.home.starters.size)
        assertEquals(11, lu.away.starters.size)
        val all = lu.home.starters + lu.away.starters
        // an explicit JSON null name is absent, so the Latin name is the name, and it is not the word "null"
        assertEquals(true, all.none { it.name == "null" })
        assertEquals(22, all.count { it.from == NameSource.LATIN })
        // every placed starter kept both coordinates as published, on the 0..100 grid
        assertEquals(22, all.count { it.x != null && it.y != null })
        assertEquals(true, all.all { it.x != null && it.y != null && it.x in 0..100 && it.y in 0..100 })
        render("placed", r, lu)
    }

    @Test
    fun aMatchWhoseSheetHasNotBeenPublishedKeepsTheWaitingBlock() {
        val r = rows().first { (it.optJSONObject("home")?.optJSONArray("starters")?.length() ?: 0) == 0 }
        assertEquals(null, lineupOf(r))
        render("waiting", r, null)
    }
}
