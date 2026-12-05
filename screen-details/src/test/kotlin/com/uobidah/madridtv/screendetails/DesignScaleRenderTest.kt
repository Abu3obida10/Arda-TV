package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.designkit.PageFit
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The page as his television draws it now: hosted in PageFit at his window, so the picture carries the scale the host
 * applies. Every earlier picture of this page was drawn at the window width with no host, which is not how it appears.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1575dp-h728dp-260dpi")
class DesignScaleRenderTest {
    private val out = File(System.getProperty("am.renderDir") ?: "build/renders").apply { mkdirs() }

    @Test
    fun thePageAsTheHostDrawsItAtHisWindow() {
        RuntimeEnvironment.setQualifiers("w1575dp-h728dp-land-260dpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        val v = DetailsView(ctx)
        v.bind(DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.fullDetails()), teamStats = TeamStatsFixtures.full))
        val fit = PageFit(ctx)
        fit.setContent(v, scrolls = true)
        val w = 2560; val h = 1183
        repeat(3) {
            fit.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            fit.layout(0, 0, w, h)
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        fit.draw(Canvas(bmp))
        File(out, "design-scale-his-tv-${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SCALE page=" + v.measuredWidth + "x" + v.measuredHeight + " hostScale=" + fit.scale)
        assertTrue("the page has a width on the host's pass", v.measuredWidth > 0)
    }
}
