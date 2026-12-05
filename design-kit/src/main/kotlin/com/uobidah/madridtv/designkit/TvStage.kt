package com.uobidah.madridtv.designkit

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout

/**
 * Hosts a screen drawn on the kit's design surface: [Stage.H_DP] units high and as wide as the window's aspect asks,
 * scaled so that surface is the window in both axes.
 *
 * It used to swap those two axes, keeping 1280 units of width and taking the height from the window's aspect. On his
 * 2560x1183 television that is a 1280x591.5 surface, and every unit of the home drew at 75% of the kit's unit while every
 * other screen drew on 720 units: the home had 128.5 units less height than the details page, the settings screen, the
 * quran grid and the hisn screen beside it, and the same 26sp title came out at a different size on the home than on the
 * screen a press away. Tokens.kt:145-151 documents the opposite rule - 720 units of height, the width from the aspect,
 * 1559x720 on his window - and PageFit, HisnScreen and QuranScreen all follow it. This class was the one that did not.
 *
 * A 16:9 window is unchanged in both rules: 1280x720 at scale 1, so every approved render and every test that draws at
 * 1280x720 produces the same pixels as before.
 */
class TvStage(context: Context) : FrameLayout(context) {
    private var content: View? = null

    init { layoutDirection = LAYOUT_DIRECTION_RTL; clipChildren = false }

    fun setContent(v: View) {
        content?.let { removeView(it) }
        content = v
        addView(v, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** The surface a window of [w] x [h] pixels is drawn on: 720 design units high, the window's aspect wide. */
    fun surfaceWidth(w: Int, h: Int, density: Float): Int =
        if (w <= 0 || h <= 0 || density <= 0f) (Stage.W_DP * density).toInt()
        else Math.round(Stage.H_DP * density * w / h.toFloat()).toInt()

    /** Scale that makes the surface's width the window's width. The height follows from the same ratio. */
    fun scaleFor(w: Int, h: Int, density: Float): Float {
        val sw = surfaceWidth(w, h, density)
        return if (sw <= 0) 1f else w / sw.toFloat()
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        val c = content ?: return
        val d = resources.displayMetrics.density
        c.measure(
            MeasureSpec.makeMeasureSpec(surfaceWidth(w, h, d), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec((Stage.H_DP * d).toInt(), MeasureSpec.EXACTLY)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val c = content ?: return
        val w = r - l
        val h = b - t
        val d = resources.displayMetrics.density
        val sw = surfaceWidth(w, h, d)
        val sh = (Stage.H_DP * d).toInt()
        val s = scaleFor(w, h, d)
        c.layout(0, 0, sw, sh)
        c.pivotX = 0f; c.pivotY = 0f
        c.scaleX = s; c.scaleY = s
        c.translationX = 0f; c.translationY = 0f
    }
}
