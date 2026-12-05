package com.uobidah.madridtv.designkit

import android.content.Context
import android.view.View
import android.widget.FrameLayout

/**
 * Hosts a page that is laid out in dp: it gives the page a surface as tall as the kit's design height and as wide as
 * the window's own aspect asks, and scales the page by the width ratio, so the page covers the window's width with its
 * type drawn at the size it was designed at.
 *
 * It used to give the page the window's width and then scale it down until its natural height fitted, and then measure it
 * again at width over that scale so the shrink would not take the width with it. On his window, 2560x1183, the details
 * page's natural height made that second pass measure the page at more than thirty thousand pixels wide and draw it at
 * one twentieth: every label was a sliver and only the numbers could be read. A 16:9 window never showed it because the
 * page's height there made the scale bad but not absurd.
 *
 * A page taller than the surface it was given is still shrunk, because a page drawn past the bottom of the window is
 * worse than a smaller one; but that is now the exception and it is centred rather than stretched back to the width.
 *
 * A page that scrolls is the one exception to the shrink: its height is the scroll's business, so it is drawn at the
 * width ratio and allowed to run past the bottom of the window. Shrinking a scrolling page for its height is what left
 * the details page in a column with the screen empty either side - 1090 of 1920 at 1080p, 338 of 1080 on the phone -
 * because a page four thousand pixels tall fits any window only by becoming unreadable.
 */
class PageFit(context: Context) : FrameLayout(context) {
    private var content: View? = null

    /** The scale the last layout used: 1 when the page already fitted. */
    var scale: Float = 1f
        private set

    /** Whether the page scrolls its own height. A scrolling page is never shrunk to fit the window's height. */
    var scrolls: Boolean = false
        private set

    fun setContent(v: View, scrolls: Boolean = false) {
        content?.let { removeView(it) }
        content = v
        this.scrolls = scrolls
        addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /** The surface a page is laid out on for a window of [w] x [h] pixels: 720 design units high, the window's aspect wide. */
    fun surface(w: Int, h: Int, density: Float): Pair<Int, Int> {
        val dh = (Stage.H_DP * density).toInt()
        val dw = if (w > 0 && h > 0) Math.round(dh.toDouble() * w / h).toInt() else (Stage.W_DP * density).toInt()
        return Pair(dw, dh)
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        val c = content ?: return
        // The page decides its own width: it lays out at its design width, which is not the surface's aspect width, and
        // measuring it at the surface width made the fit scale one width and draw another. Ask, then give it exactly
        // that, so the ratio below is the ratio of the two things it is actually between.
        c.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        // A page that answers with its own width keeps it. A page that answers with nothing - the details page's rows
        // collapsed to 480 px at density 2 and the fit then drew that 240 dp column five and a third times larger -
        // is laid out at the kit's design width instead, the same surface TvStage gives every other screen.
        val designW = Math.round(Stage.W_DP * resources.displayMetrics.density)
        val pageW = c.measuredWidth.coerceAtLeast(designW).coerceAtLeast(1)
        c.measure(MeasureSpec.makeMeasureSpec(pageW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        // The scale that fills the window is the width ratio, so the type is drawn at the size it was designed at. A page
        // that scrolls keeps that scale whatever its height; one that does not is shrunk until it fits.
        var s = w.toFloat() / pageW
        val natural = c.measuredHeight
        if (!scrolls && natural > 0 && natural * s > h) s = h.toFloat() / natural
        scale = s
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val c = content ?: return
        val w = r - l
        val natural = c.measuredHeight
        val cw = c.measuredWidth.coerceAtLeast(1)
        c.layout(0, 0, cw, natural)
        c.pivotX = 0f
        c.pivotY = 0f
        c.scaleX = scale
        c.scaleY = scale
        // Filling the width leaves nothing to centre; a page that had to shrink for its height is centred instead of
        // sitting against one edge.
        c.translationX = ((w - cw * scale) / 2f).coerceAtLeast(0f)
        c.translationY = 0f
    }
}
