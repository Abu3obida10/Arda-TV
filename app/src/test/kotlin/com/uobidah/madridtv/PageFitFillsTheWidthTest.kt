package com.uobidah.madridtv

import android.content.Context
import android.view.View
import com.uobidah.madridtv.designkit.PageFit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The details page is laid out in dp and comes out taller than the window, so PageFit scales it. Two things went wrong
 * with that, and both are geometry.
 *
 * First: the page sat in a column on one side with the rest of the screen empty, because it was measured at the window's
 * width, scaled by height over natural height, and drawn at that fraction of the window.
 *
 * Second, and worse: the fix for the first one measured the page again at width over that scale, so on his 2560x1183
 * window the details page was laid out on a surface more than thirty thousand pixels wide and drawn at one twentieth.
 * Every label was a sliver and only the numbers could be read. A 16:9 window hid it because the scale there was bad
 * rather than absurd.
 *
 * These assert the contract that replaces it: the page gets a surface as wide as the window's aspect asks at the design
 * height, it is drawn at the width ratio so its type is the size it was designed at, and a page that still does not fit
 * is shrunk and centred rather than laid out on a surface it never had.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w853dp-h394dp-land-xxhdpi")
class PageFitFillsTheWidthTest {
    private val ctx = RuntimeEnvironment.getApplication()

    /**
     * A page that answers nothing is not a page that is one pixel wide, and it is not a page that is zero high either.
     * The details page builds its rows in onSizeChanged, so on the first measure it answers 0x0; taking that answer
     * drew it one pixel wide at a 2560x scale on his window, an empty screen, and measuring it again with an unspecified
     * height kept the zero and laid it out nothing high. The guard draws it on the aspect surface, in both dimensions,
     * and says so in the log.
     */
    @Test
    fun aPageThatAnswersNothingIsDrawnOnTheAspectSurface() {
        val blank = android.widget.FrameLayout(ctx)   // no children: measures 0x0 under UNSPECIFIED
        val fit = PageFit(ctx).apply { setContent(blank, scrolls = false) }
        fit.measure(
            View.MeasureSpec.makeMeasureSpec(2560, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1183, View.MeasureSpec.EXACTLY)
        )
        fit.layout(0, 0, 2560, 1183)
        val (surfaceW, surfaceH) = fit.surface(2560, 1183, ctx.resources.displayMetrics.density)
        assertEquals("the page was not drawn on the aspect surface", surfaceW, blank.measuredWidth)
        assertEquals("the page was not given the surface height", surfaceH, blank.measuredHeight)
        assertTrue("the scale is not the width ratio: " + fit.scale, Math.abs(fit.scale - 2560f / surfaceW) < 0.01f)
    }

    /** A page that fills the width it is given and comes out [times] times that tall. */
    private class Page(c: Context, private val times: Float) : View(c) {
        override fun onMeasure(w: Int, h: Int) {
            val width = MeasureSpec.getSize(w)
            setMeasuredDimension(width, (width * times).toInt())
        }
    }

    private fun fitted(page: View, w: Int, h: Int): PageFit {
        val fit = PageFit(ctx)
        fit.setContent(page)
        fit.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        fit.layout(0, 0, w, h)
        return fit
    }

    @Test
    fun hisWindowGetsASurfaceOfItsOwnAspectNotAThirtyThousandPixelOne() {
        val page = Page(ctx, 0.5f)
        fitted(page, 2560, 1183)
        val d = ctx.resources.displayMetrics.density
        val (dw, dh) = PageFit(ctx).surface(2560, 1183, d)
        assertEquals("the surface is the design height", (720 * d).toInt(), dh)
        assertEquals("and as wide as his window's aspect asks", Math.round((720 * d) * 2560f / 1183f), dw)
        assertTrue("the page was laid out on a surface wider than its own aspect allows: " + page.measuredWidth, page.measuredWidth <= dw + 1)
    }

    @Test
    fun aPageThatFitsTheSurfaceCoversHisWindowWidth() {
        val page = Page(ctx, 0.25f)
        fitted(page, 2560, 1183)
        assertEquals("the page must cover his window's width: drawn " + page.width * page.scaleX, 2560f, page.width * page.scaleX, 1f)
        assertTrue("and must not run past its height: " + page.height * page.scaleY, page.height * page.scaleY <= 1183f + 1f)
    }

    @Test
    fun aPageTallerThanTheSurfaceIsShrunkAndCentred() {
        val page = Page(ctx, 2f)
        fitted(page, 2560, 1183)
        assertTrue("a page taller than the surface must not run past the window's bottom: " + page.height * page.scaleY, page.height * page.scaleY <= 1183f + 1f)
        assertTrue("and must not be drawn wider than the window: " + page.width * page.scaleX, page.width * page.scaleX <= 2560f + 1f)
        assertTrue("it is centred, not left against an edge: " + page.translationX, page.translationX > 0f)
    }

    @Test
    fun aSixteenByNineWindowStillWorks() {
        val page = Page(ctx, 0.25f)
        fitted(page, 1920, 1080)
        assertEquals("the page must cover a 1920x1080 window's width: drawn " + page.width * page.scaleX, 1920f, page.width * page.scaleX, 1f)
    }

    /**
     * The details page scrolls, so its height must not decide its scale. A page three times as tall as it is wide fills
     * the window's width exactly and runs past the bottom, which is what the scroll is for. Without the flag the same
     * page is shrunk to a column - that is the second test, and it is there so the flag cannot stop mattering.
     */
    @Test
    fun aTallScrollingPageFillsTheWidthAndRunsPastTheBottom() {
        val page = Page(ctx, 3f)
        val fit = PageFit(ctx)
        fit.setContent(page, scrolls = true)
        fit.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
        fit.layout(0, 0, 1920, 1080)
        assertEquals("the page fills the window's width", 1920f, page.width * fit.scale, 1f)
        assertTrue("and is allowed to be taller than the window", page.height * fit.scale > 1080f)
    }

    @Test
    fun aTallPageThatDoesNotScrollIsStillShrunkToFitTheHeight() {
        val page = Page(ctx, 3f)
        val fit = PageFit(ctx)
        fit.setContent(page)
        fit.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
        fit.layout(0, 0, 1920, 1080)
        assertTrue("a page that cannot scroll must not run past the bottom", page.height * fit.scale <= 1081f)
    }
}
