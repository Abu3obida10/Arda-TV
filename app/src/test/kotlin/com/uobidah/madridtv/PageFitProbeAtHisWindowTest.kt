package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.designkit.PageFit
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The probe, not the harness's own idea of the page: the real MATCH_DETAILS destination, opened the way the app opens
 * it, laid out in a window of his size - 2560x1183 at density 1.625 - and read back from the fit that draws it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w1575dp-h728dp-260dpi")
class PageFitProbeAtHisWindowTest {
    private val ctx = RuntimeEnvironment.getApplication()

    @Test
    fun theDetailsDestinationIsDrawnAtTheAspectSurface() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val router = MainActivity::class.java.getDeclaredField("router").apply { isAccessible = true }.get(a)
        MainActivity::class.java.getDeclaredMethod("openDetails", MatchCard::class.java)
            .apply { isAccessible = true }.invoke(a, card())
        val container = router.javaClass.getDeclaredField("container").apply { isAccessible = true }.get(router) as ViewGroup
        val fit = container.getChildAt(0) as PageFit

        val root = a.findViewById<ViewGroup>(android.R.id.content)
        val w = ctx.resources.displayMetrics.widthPixels
        val h = ctx.resources.displayMetrics.heightPixels
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)

        val page = fit.getChildAt(0)
        val surface = fit.surface(w, h, ctx.resources.displayMetrics.density)
        println("PROBE window=${w}x${h} density=${ctx.resources.displayMetrics.density} surface=${surface.first}x${surface.second} pageW=${page.measuredWidth} pageH=${page.measuredHeight} scale=${fit.scale} scrolls=${fit.scrolls} branch=${if (fit.scrolls) "scrolls" else "shrunk-for-height"}")

        // Robolectric resolves 1575dp at 1.625 to 2559, one pixel short of the TV; the aspect is his.
        assertEquals("the window is not his", 2559, w)
        assertEquals("the window is not his", 1183, h)
        assertEquals("the page is not laid out on the aspect surface", surface.first.toFloat(), page.measuredWidth.toFloat(), 2f)
        assertEquals("the page is not drawn at the width ratio", w.toFloat() / surface.first.toFloat(), fit.scale, 0.005f)
    }

    private fun card() = MatchCard(
        "k1", 1_800_000_000_000L, "الدوري", "الجولة 1",
        "ريال مدريد", "ريال سوسيداد",
        "real-madrid", "real-sociedad", "1", "2", null, emptyList(), emptyList(), CommentatorState.ANNOUNCED, null, "confirmed"
    )
}
