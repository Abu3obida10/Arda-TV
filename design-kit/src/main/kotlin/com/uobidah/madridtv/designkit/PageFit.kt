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
 * A page that scrolls is the one exception to the shrink: it is drawn at the width ratio and given a viewport exactly as
 * tall as the window, so its own ScrollView clips and scrolls and content taller than the window scrolls inside it.
 * Shrinking a scrolling page for its height is what left the details page in a column with the screen empty either side -
 * 1090 of 1920 at 1080p, 338 of 1080 on the phone - because a page four thousand pixels tall fits any window only by
 * becoming unreadable.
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
        // The width the page is drawn at: its own answer when it gives one, but never less than the surface that fills
        // the window at the design height. Two answers were wrong before this. The details page's first measure answers
        // 0x0, and that zero was taken at face value: one pixel wide at a 2560x scale, an empty screen. A page that
        // substitutes its own design width answers 2080 on his window, which is more than nothing but still a quarter
        // small, so it was drawn at 1.231. Against the aspect surface both come out 2532 wide and drawn at 1.011, and a
        // page genuinely wider than the surface keeps its width and is shrunk to fit, as before.
        val surfaceW = surface(w, h, resources.displayMetrics.density).first
        val pageW = c.measuredWidth.coerceAtLeast(surfaceW).coerceAtLeast(1)
        if (pageW != c.measuredWidth) {
            android.util.Log.w(
                "ArdaPageFit",
                "page answered " + c.measuredWidth + " wide; laid out at the aspect surface " + pageW + " for a " + w + "x" + h + " window"
            )
        }
        // A page that answered nothing has not decided its height either, and an unspecified height keeps the zero it
        // answered: it was laid out zero high and drew nothing at all. Given the surface's height it builds at a size it
        // can draw in. A page that did answer keeps the unspecified height, because its natural height is what decides
        // whether it has to be shrunk.
        val surfaceH = surface(w, h, resources.displayMetrics.density).second
        val blind = c.measuredWidth < MIN_ANSWERED_W
        c.measure(
            MeasureSpec.makeMeasureSpec(pageW, MeasureSpec.EXACTLY),
            if (blind) MeasureSpec.makeMeasureSpec(surfaceH.coerceAtLeast(1), MeasureSpec.EXACTLY) else MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        // The scale that fills the window is the width ratio, so the type is drawn at the size it was designed at. A page
        // that scrolls keeps that scale whatever its height; one that does not is shrunk until it fits.
        var s = w.toFloat() / pageW
        if (scrolls) {
            // A scrolling page is measured to a viewport of the window, in its own units, and no taller. Measured with an
            // unspecified height it grew to its content: on the details page 5918 units tall inside a 1170-pixel window,
            // so its own ScrollView was as tall as the thing it scrolls, the scroll range was zero, and a D-pad press
            // that moved focus below the fold asked a ScrollView with nothing to scroll. The card took focus and was
            // never shown, which is the screen sitting still. The window in page units is the height divided by the
            // scale the page is drawn at, so the viewport scaled back up is the window exactly.
            if (h > 0 && s > 0f) {
                val viewport = Math.round(h / s).coerceAtLeast(1)
                c.measure(
                    MeasureSpec.makeMeasureSpec(pageW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(viewport, MeasureSpec.EXACTLY)
                )
            }
        } else {
            val natural = c.measuredHeight
            if (natural > 0 && natural * s > h) s = h.toFloat() / natural
        }
        scale = s
    }

    private companion object {
        /** The narrowest answer believed from a page. Below this the page has said nothing, not "I am small". */
        const val MIN_ANSWERED_W = 2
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
