package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The orientation of published coordinates is an input, not an assumption. The same eleven, written once in this page's
 * frame and once in the live worker's shared frame, must come out as the same picture: if the boundary transform is
 * wrong the away side lands on the home side's half, facing the same way, which is the failure that ships looking fine
 * until the source changes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PitchOrientationTest {

    private val key = "2026-12-06|15:15|athletic-club|real-madrid"
    private val millis = java.time.Instant.parse("2026-12-06T15:15:00Z").toEpochMilli()

    /** The eleven in this page's frame: x is depth from the side's own goal, y is across. */
    private val pageFrame = """
        {"fixtures":[{"match_key":"$key","lineup":{
          "home":{"formation":"4-2-3-1","lineup_status":"confirmed","starters":[
            {"name":"حارس","number":"1","x":10,"y":50},
            {"name":"ظهير أيمن","number":"2","x":29,"y":88},
            {"name":"ظهير أيسر","number":"3","x":29,"y":12},
            {"name":"قلب دفاع","number":"4","x":29,"y":38},
            {"name":"قلب دفاع ثان","number":"5","x":29,"y":62},
            {"name":"محور","number":"6","x":48,"y":30},
            {"name":"محور ثان","number":"8","x":48,"y":70},
            {"name":"جناح أيمن","number":"7","x":68,"y":84},
            {"name":"صانع ألعاب","number":"10","x":68,"y":50},
            {"name":"جناح أيسر","number":"11","x":68,"y":16},
            {"name":"مهاجم","number":"9","x":87,"y":50}]},
          "away":{"formation":"4-4-2","lineup_status":"confirmed","starters":[
            {"name":"حارس خصم","number":"1","x":10,"y":50},
            {"name":"ظهير خصم","number":"2","x":29,"y":88},
            {"name":"مهاجم خصم","number":"9","x":87,"y":50}]}}}]}
    """.trimIndent()

    /** The same eleven in the live worker's shared frame: both sides keeper at y 0, attack at y 99, x across. */
    private fun sharedFrame(): String {
        val page = LineupReader.forMatch(JSONObject(pageFrame), key)!!
        fun sharedX(p: XiPlayer, away: Boolean) = if (away) 100 - p.y!! else p.y!!
        fun sharedY(p: XiPlayer, away: Boolean) = if (away) 100 - p.x!! else p.x!!
        fun side(players: List<XiPlayer>, away: Boolean) = players.joinToString(",") { p ->
            """{"name":"${p.name}","number":"${p.number}","x":${sharedX(p, away)},"y":${sharedY(p, away)}}"""
        }
        return """{"fixtures":[{"match_key":"$key","lineup":{
            "home":{"formation":"4-2-3-1","lineup_status":"confirmed","starters":[${side(page.home.starters, false)}]},
            "away":{"formation":"4-4-2","lineup_status":"confirmed","starters":[${side(page.away.starters, true)}]}}}]}"""
    }

    @Test
    fun theSameElevenReadsTheSameThroughBothFrames() {
        val a = LineupReader.forMatch(JSONObject(pageFrame), key, PitchFrame.PAGE)!!
        val b = LineupReader.forMatch(JSONObject(sharedFrame()), key, PitchFrame.SHARED)!!
        assertEquals("the two frames hold the same home eleven", a.home.starters.size, b.home.starters.size)
        for (i in a.home.starters.indices) {
            val p = a.home.starters[i]
            val q = b.home.starters[i]
            assertEquals("home ${p.name} depth", p.x, q.x)
            assertEquals("home ${p.name} across", p.y, q.y)
        }
        for (i in a.away.starters.indices) {
            val p = a.away.starters[i]
            val q = b.away.starters[i]
            assertEquals("away ${p.name} depth", p.x, q.x)
            assertEquals("away ${p.name} across", p.y, q.y)
        }
    }

    @Test
    fun theAwaySideIsTurnedRoundNotCopied() {
        val page = LineupReader.forMatch(JSONObject(pageFrame), key, PitchFrame.PAGE)!!
        val shared = LineupReader.forMatch(JSONObject(sharedFrame()), key, PitchFrame.SHARED)!!
        // Without the flip both keepers would sit at the same end and the two sides would be drawn on top of each other.
        val sharedRaw = JSONObject(sharedFrame())
        val naive = LineupReader.forMatch(sharedRaw, key, PitchFrame.PAGE)!!
        assertTrue("the raw shared sheet must not already look like the page", naive.away.starters[0].x != page.away.starters[0].x)
        assertEquals("the keeper stands at his own end in both frames", 10, shared.away.starters[0].x)
        assertEquals("and across the middle", 50, shared.away.starters[0].y)
    }

    @Test
    fun bothFramesDrawTheSamePicture() {
        RuntimeEnvironment.setQualifiers("w1575dp-h728dp-land-260dpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        fun shot(json: String, frame: PitchFrame): Bitmap {
            val ui = DetailsModel.build(
                card(), DataResult.Ok(Fixtures.bareDetails().copy(matchKey = key, kickoffUtcMs = millis)),
                lineup = LineupReader.forMatch(JSONObject(json), key, frame)
            )
            val v = DetailsView(ctx)
            v.bind(ui)
            val w = 2532
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            v.layout(0, 0, w, v.measuredHeight)
            val bmp = Bitmap.createBitmap(w, v.measuredHeight, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(bmp))
            return bmp
        }
        val a = shot(pageFrame, PitchFrame.PAGE)
        val b = shot(sharedFrame(), PitchFrame.SHARED)
        assertEquals("the two frames lay the page out at the same height", a.height, b.height)
        assertTrue("the same eleven through both frames is the same picture", a.sameAs(b))
    }

    private fun card() = Fixtures.card(
        Fixtures.live(LiveStatus.NOT_STARTED, null, null).copy(
            matchKey = key, date = "2026-12-06", kickoffUtcMs = millis,
            homeAr = "أتلتيك بلباو", awayAr = "ريال مدريد", competitionAr = "الدوري الإسباني"
        )
    ).copy(
        matchKey = key, kickoffUtcMs = millis, competitionAr = "الدوري الإسباني", roundAr = null,
        homeNameAr = "أتلتيك بلباو", awayNameAr = "ريال مدريد", homeSlug = "athletic-club", awaySlug = "real-madrid"
    )
}
