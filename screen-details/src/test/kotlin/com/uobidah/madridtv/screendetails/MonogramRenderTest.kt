package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.TimeZone

/**
 * The crest box with no crest at all: the state most of his matches will be in, and the one a harness that supplies a
 * disc can never show. Both clubs get a monogram and nothing else, and the render is written out so the box can be
 * looked at rather than assumed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MonogramRenderTest {

    /** No crest and no face: every image the page asks for comes back null. */
    private val nothing = object : DetailsImages {
        override fun crest(side: com.uobidah.madridtv.contracts.Side, header: HeaderUi) = null
        override fun playerPhoto(playerId: String?, playerName: String, imageUrl: String) = null
    }

    private fun forceAll(v: View) {
        v.forceLayout()
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) forceAll(v.getChildAt(i))
    }

    @Test fun theHeaderDrawsAMonogramWhenNoCrestArrives() {
        for ((w, h, name) in listOf(Triple(2560, 1183, "monogram-2560x1183"), Triple(1920, 1080, "monogram-1920x1080"))) {
            RuntimeEnvironment.setQualifiers("w${w / 2}dp-h${h / 2}dp-land-640dpi")
            val ctx = ApplicationProvider.getApplicationContext<Application>()
            ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
            val v = DetailsView(ctx)
            v.bind(DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)), DataResult.Ok(Fixtures.fullDetails().copy(stats = Fixtures.stats(Fixtures.sample("finished")))), nowMs = 1_795_953_600_000L + 100 * 60_000L), nothing)
            repeat(3) {
                v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                v.layout(0, 0, w, h)
                forceAll(v)
            }
            // Only the header is written: a full-page bitmap of this page is 160 MB and gets the test executor killed.
            val bmp = Bitmap.createBitmap(w, minOf(900, v.content.height.coerceAtLeast(h)), Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(com.uobidah.madridtv.designkit.Palette.bgDeep)
            v.drawFullPage(c)
            val out = File("build/renders").apply { mkdirs() }
            File(out, "$name-header.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
