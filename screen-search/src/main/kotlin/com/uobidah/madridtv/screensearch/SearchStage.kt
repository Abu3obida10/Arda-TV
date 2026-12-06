package com.uobidah.madridtv.screensearch

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.uobidah.madridtv.designkit.Stage

/**
 * Puts the screen on the kit's design surface and scales it to the window.
 *
 * The surface is [Stage.H_DP] units tall and as wide as the window's own aspect asks, which is the rule in
 * design-kit/DESIGN.md section 2c: on a 16:9 window it is 1280x720, and on his TV's 2560x1183 window it is 1559x720, so
 * the screen gains width instead of losing height. Keeping 1280 across and letting the height follow would take 129
 * units off the bottom of this screen on his set, which is where the footer and the last result row live.
 */
internal class SearchStage(context: Context) : FrameLayout(context) {
    private var content: View? = null

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        clipChildren = false
    }

    fun setContent(v: View) {
        content?.let { removeView(it) }
        content = v
        addView(v, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** The surface in pixels for a window of [w] x [h]: 720 units tall, the window's aspect wide. */
    fun surface(w: Int, h: Int, density: Float): Pair<Int, Int> {
        val sh = (Stage.H_DP * density).toInt()
        val sw = if (w > 0 && h > 0) Math.round(sh.toDouble() * w / h).toInt() else (Stage.W_DP * density).toInt()
        return Pair(sw, sh)
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        val c = content ?: return
        val (sw, sh) = surface(w, h, resources.displayMetrics.density)
        c.measure(MeasureSpec.makeMeasureSpec(sw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(sh, MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val c = content ?: return
        val w = r - l
        val h = b - t
        val (sw, sh) = surface(w, h, resources.displayMetrics.density)
        c.layout(0, 0, sw, sh)
        val s = if (sw > 0) w.toFloat() / sw else 1f
        c.pivotX = 0f
        c.pivotY = 0f
        c.scaleX = s
        c.scaleY = s
        c.translationX = 0f
        c.translationY = 0f
        // The window is exactly the surface's aspect, so the scale covers it in both axes. Guard against rounding only.
        if (sh > 0 && sh * s < h) c.scaleY = h.toFloat() / sh
    }
}
