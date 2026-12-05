package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The two-teams block as a frame, not as assertions: the published fixture that carries a penalties count on its player
 * rows, drawn at the page's design width. The faces cannot load in this harness, so every player row draws his initial
 * on a disc here, which is the fallback the page is supposed to show when a picture is not there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TeamStatsFrameRenderTest {

    private val out = File("build/renders").apply { mkdirs() }
    private val key = "2026-12-06|15:15|athletic-club|real-madrid"
    private val millis = java.time.Instant.parse("2026-12-06T15:15:00Z").toEpochMilli()

    private fun card() = Fixtures.card(
        Fixtures.live(LiveStatus.NOT_STARTED, null, null).copy(
            matchKey = key, date = "2026-12-06", kickoffUtcMs = millis,
            homeAr = "أتلتيك بلباو", awayAr = "ريال مدريد", competitionAr = "الدوري الإسباني"
        )
    ).copy(
        matchKey = key, kickoffUtcMs = millis, competitionAr = "الدوري الإسباني", roundAr = null,
        homeNameAr = "أتلتيك بلباو", awayNameAr = "ريال مدريد", homeSlug = "athletic-club", awaySlug = "real-madrid"
    )

    @Test
    fun theBlockWithThePenaltiesRowAndThePlayerLines() {
        RuntimeEnvironment.setQualifiers("w1575dp-h728dp-land-260dpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        val ui = DetailsModel.build(
            card(),
            DataResult.Ok(Fixtures.bareDetails().copy(matchKey = key, kickoffUtcMs = millis)),
            teamStats = TeamStatsFixtures.fullWithPenalties
        )
        val v = DetailsView(ctx)
        v.bind(ui)
        val w = 2532
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, w, v.measuredHeight)
        val bmp = Bitmap.createBitmap(w, v.measuredHeight, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(out, "teamstats-penalties.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("TEAMSTATS height=" + v.measuredHeight)
        assertTrue("the block has a height on the page", v.measuredHeight > 0)
    }
}
