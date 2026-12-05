package com.uobidah.madridtv.designkit

import android.content.Context
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A page that declares no width of its own. The details page's weighted rows answered a measure with no width by
 * collapsing to 240 dp, and the fit drew that column at the window width: on his 2560x1183 window that is a 5.33
 * magnification of every label, which is the "everything is huge and cut" he has been reporting all night.
 *
 * The fit lays such a page out at the kit's design width, the surface TvStage gives every other screen, so the ratio is
 * the window width over 1280 dp and the collapse never reaches the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class PageFitDesignWidthTest {
    private val ctx = RuntimeEnvironment.getApplication()

    /** A page whose rows collapse to [collapsedDp] when it is measured with no width, like the details page's. */
    private fun page(collapsedDp: Float, heightDp: Float) = object : View(ctx) {
        override fun onMeasure(w: Int, h: Int) {
            val width = if (MeasureSpec.getMode(w) == MeasureSpec.UNSPECIFIED) ctx.dp(collapsedDp).toInt() else MeasureSpec.getSize(w)
            setMeasuredDimension(width, ctx.dp(heightDp).toInt())
        }
    }

    private fun fit(content: View, w: Int, h: Int): PageFit = PageFit(ctx).also {
        it.setContent(content, scrolls = true)
        it.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        it.layout(0, 0, w, h)
    }

    @Test
    fun aPageWithNoDeclaredWidthIsDrawnAtTheDesignWidthNotTheCollapsedOne() {
        val density = ctx.resources.displayMetrics.density
        val w = 2560; val h = 1183
        val p = fit(page(240f, 720f), w, h)
        val designW = Math.round(Stage.W_DP * density).toFloat()
        assertEquals("the fit must draw the page at the window width over the design width", w / designW, p.scale, 0.01f)
        assertEquals("the collapsed column must never be what the page is drawn at", false, Math.abs(p.scale - w / ctx.dp(240f)) < 0.01f)
    }

    @Test
    fun aPageThatDeclaresAWiderWidthKeepsIt() {
        val density = ctx.resources.displayMetrics.density
        val declared = Math.round(Stage.W_DP * density) + ctx.dp(200f)
        val p = fit(page(0f, 720f).let { v ->
            object : View(ctx) {
                override fun onMeasure(w: Int, h: Int) {
                    val width = if (MeasureSpec.getMode(w) == MeasureSpec.UNSPECIFIED) declared else MeasureSpec.getSize(w)
                    setMeasuredDimension(width, ctx.dp(720f).toInt())
                }
            }
        }, 2560, 1183)
        assertEquals("a page that answers with its own width keeps it", 2560f / declared, p.scale, 0.01f)
    }
}
