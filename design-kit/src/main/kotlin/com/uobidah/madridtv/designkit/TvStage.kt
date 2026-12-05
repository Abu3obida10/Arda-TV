package com.uobidah.madridtv.designkit

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout

/**
 * Hosts a screen drawn on the kit's 1280-unit-wide surface and scales it so the drawn surface is the window in both axes.
 *
 * The surface keeps its 1280 units of width and takes its height from the window's own aspect. It used to be a fixed
 * 1280x720 box fitted inside the window and centred, which letterboxed every window that is not 16:9: his TV reports
 * 2560x1183, so 228 pixels on each side of every screen were the window behind the app and he read it as the screen
 * being cut short. A 16:9 window still gets exactly 1280x720, so nothing that was drawn before moves.
 */
class TvStage(context: Context) : FrameLayout(context) {
    private var content: View? = null

    init { layoutDirection = LAYOUT_DIRECTION_RTL; clipChildren = false }

    fun setContent(v: View) {
        content?.let { removeView(it) }
        content = v
        addView(v, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** Scale that makes the surface's width the window's width. The height follows from the window's aspect, not from this. */
    fun scaleFor(w: Int, density: Float): Float =
        if (w <= 0 || density <= 0f) 1f else w / (Stage.W_DP * density)

    /** The surface's height in pixels for a window of [w] x [h]: 1280 units wide, as tall as the window's own aspect asks. */
    fun surfaceHeight(w: Int, h: Int, density: Float): Int =
        if (w <= 0 || h <= 0) (Stage.H_DP * density).toInt() else Math.round(Stage.W_DP * density * h / w.toFloat())

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        val c = content ?: return
        val d = resources.displayMetrics.density
        c.measure(
            MeasureSpec.makeMeasureSpec((Stage.W_DP * d).toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(surfaceHeight(w, h, d), MeasureSpec.EXACTLY)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val c = content ?: return
        val w = r - l
        val h = b - t
        val d = resources.displayMetrics.density
        val sw = (Stage.W_DP * d).toInt()
        val sh = surfaceHeight(w, h, d)
        val s = scaleFor(w, d)
        c.layout(0, 0, sw, sh)
        c.pivotX = 0f; c.pivotY = 0f
        c.scaleX = s; c.scaleY = s
        c.translationX = 0f; c.translationY = 0f
    }
}
