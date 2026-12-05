package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The header on a phone-shaped window: 411 units across, well under the 960 the page needs to lay itself out in two
 * columns, so the narrow branch draws the header and the club names get a fraction of the card. The name must stay on
 * one line there. It was drawn two lines deep, which pushes the crests and the score out of a header built for one.
 *
 * The club names here are the longest pair the published file holds, so the test is not passing on a short name.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NarrowHeaderTest {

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

    private fun walk(v: View, out: MutableList<TextView>) {
        if (v is TextView) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), out)
    }

    @Test
    fun theClubNameStaysOnOneLine() {
        RuntimeEnvironment.setQualifiers("w411dp-h891dp-port-xxhdpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        val v = DetailsView(ctx)
        v.bind(DetailsModel.build(card(), DataResult.Ok(Fixtures.bareDetails().copy(matchKey = key, kickoffUtcMs = millis))))
        val w = ctx.resources.displayMetrics.widthPixels
        repeat(2) {
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            v.layout(0, 0, w, v.measuredHeight)
        }
        val all = ArrayList<TextView>(); walk(v, all)
        for (name in listOf("أتلتيك بلباو", "ريال مدريد")) {
            val t = all.firstOrNull { it.text?.toString() == name } ?: error("no club name $name in the header")
            val lines = t.layout?.lineCount ?: error("$name was never laid out")
            assertEquals("$name is drawn $lines lines deep on a 411-unit window", 1, lines)
            assertTrue("$name is wider than the box it was given", t.layout.getLineWidth(0) <= t.width.toFloat())
        }
        val bmp = Bitmap.createBitmap(w, v.measuredHeight, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(out, "narrow-header-411.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("NARROW page=" + v.measuredWidth + "x" + v.measuredHeight)
    }
}
