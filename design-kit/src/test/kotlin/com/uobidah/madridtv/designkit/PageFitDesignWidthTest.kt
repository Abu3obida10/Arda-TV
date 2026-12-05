package com.uobidah.madridtv.designkit

import android.content.Context
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A page that answers its first measure with no width at all. The details page builds its rows during layout, so the
 * first measure answers 0x0, and that zero was taken at face value: on his 2560x1183 window the page was drawn at a
 * 2560x scale, one pixel wide, and the screen came up empty.
 *
 * A page that does answer keeps its own width. A page that answers nothing is laid out on the aspect surface, the same
 * one TvStage gives every other screen: 720 design units high and as wide as the window's aspect asks, which on his
 * window is 2532 wide, so the page is drawn at 1.011 instead of at 2560 or at 2.0.
 *
 * The expected surface width is worked out here from the window's own aspect, not by asking PageFit for it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class PageFitDesignWidthTest {
    private val ctx = RuntimeEnvironment.getApplication()

    /** A page that answers [answerDp] when measured with no width, like the details page's first measure. */
    private fun page(answerDp: Float, heightDp: Float) = object : View(ctx) {
        override fun onMeasure(w: Int, h: Int) {
            val width = if (MeasureSpec.getMode(w) == MeasureSpec.UNSPECIFIED) ctx.dp(answerDp).toInt() else MeasureSpec.getSize(w)
            setMeasuredDimension(width, ctx.dp(heightDp).toInt())
        }
    }

    private fun fit(content: View, w: Int, h: Int): PageFit = PageFit(ctx).also {
        it.setContent(content, scrolls = true)
        it.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        it.layout(0, 0, w, h)
    }

    /** 720 design units high, as wide as the window's aspect asks. */
    private fun surfaceWidth(w: Int, h: Int, density: Float): Int =
        Math.round((Stage.H_DP * density).toInt().toDouble() * w / h).toInt()

    @Test
    fun aPageThatAnswersNothingIsLaidOutOnTheAspectSurface() {
        val density = ctx.resources.displayMetrics.density
        val w = 2560; val h = 1183
        val p = fit(page(0f, 720f), w, h)
        val expected = surfaceWidth(w, h, density)
        assertEquals("the page must be laid out as wide as the aspect surface",
            expected.toFloat(), p.getChildAt(0).measuredWidth.toFloat(), 0.5f)
        assertEquals("and drawn at the window width over that surface", w / expected.toFloat(), p.scale, 0.001f)
        assertNotEquals("the design width is no longer what a silent page is laid out at",
            w / Math.round(Stage.W_DP * density).toFloat(), p.scale, 0.01f)
        assertNotEquals("and neither is the zero it answered", w.toFloat(), p.scale, 1f)
    }

    @Test
    fun aCollapsedAnswerIsNotTheSurfaceEither() {
        val density = ctx.resources.displayMetrics.density
        val w = 2560; val h = 1183
        val p = fit(page(240f, 720f), w, h)
        val expected = surfaceWidth(w, h, density)
        assertEquals("a page that answers a collapsed 240 dp is still laid out on the surface",
            expected.toFloat(), p.getChildAt(0).measuredWidth.toFloat(), 0.5f)
        assertNotEquals("the collapsed column is never what the page is drawn at",
            w.toFloat() / ctx.dp(240f).toFloat(), p.scale, 0.01f)
    }

    @Test
    fun aPageThatDeclaresAWiderWidthKeepsIt() {
        val density = ctx.resources.displayMetrics.density
        // Wider than the aspect surface, which is the only case where the page's own width survives.
        val declared = surfaceWidth(2560, 1183, density) + ctx.dp(200f)
        val v = object : View(ctx) {
            override fun onMeasure(w: Int, h: Int) {
                val width = if (MeasureSpec.getMode(w) == MeasureSpec.UNSPECIFIED) declared else MeasureSpec.getSize(w)
                setMeasuredDimension(width, ctx.dp(720f).toInt())
            }
        }
        val p = fit(v, 2560, 1183)
        assertEquals("a page that answers with its own width keeps it", 2560f / declared, p.scale, 0.01f)
    }
    @Test
    fun aPageThatAnswersTheDesignWidthIsDrawnAtTheSurface() {
        val density = ctx.resources.displayMetrics.density
        val w = 2560; val h = 1183
        val p = fit(page(Stage.W_DP.toFloat(), 720f), w, h)
        val expected = surfaceWidth(w, h, density)
        assertEquals("a page that substitutes its own design width is laid out on the surface",
            expected.toFloat(), p.getChildAt(0).measuredWidth.toFloat(), 0.5f)
        assertEquals("and drawn at the window width over that surface", w / expected.toFloat(), p.scale, 0.001f)
        assertNotEquals("not at the width it answered, which is the quarter-too-big it used to draw",
            w / Math.round(Stage.W_DP * density).toFloat(), p.scale, 0.01f)
    }
}
