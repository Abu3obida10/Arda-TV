package com.uobidah.madridtv.screendetails

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.designkit.PageFit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The details page as it is drawn on his TV: the real page, the real fit, 2560x1183 at 1.625, written to a PNG so a
 * person can look at it. Harness render, Robolectric, not device proof.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1575dp-h728dp-land-260dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DetailsRenderAtHisWindowTest {
    @Test
    fun shootHisWindow() {
        val ctx = RuntimeEnvironment.getApplication()
        val s = DetailsScreen(ctx)
        val kickoff = 1_795_953_600_000L
        s.open(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)))
        s.show(DataResult.Ok(Fixtures.fullDetails()), statsAsOfMs = kickoff, nowMs = kickoff + 100 * 60_000L)
        val fit = PageFit(ctx).apply { setContent(s, scrolls = true) }
        val w = 2560
        val h = 1183
        fit.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        fit.layout(0, 0, w, h)
        fit.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        fit.layout(0, 0, w, h)

        // Attach to a real window first: an unattached view never resolves its layout direction, and the page asks for
        // RTL - so without this the whole render comes out mirrored against what the TV shows.
        val controller = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java)
        controller.get().setTheme(android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
        controller.setup()
        val act = controller.get()
        act.setContentView(fit, android.view.ViewGroup.LayoutParams(w, h))
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        fit.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        fit.layout(0, 0, w, h)
        println("RENDER dir view=" + s.layoutDirection + " rtl=" + View.LAYOUT_DIRECTION_RTL)

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        fit.draw(Canvas(bmp))
        val out = File("build/renders").apply { mkdirs() }
        File(out, "details-his-window.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("RENDER wrote " + File(out, "details-his-window.png").absolutePath + " scale=" + fit.scale + " pageW=" + s.measuredWidth + " pageH=" + s.measuredHeight)
    }
}
