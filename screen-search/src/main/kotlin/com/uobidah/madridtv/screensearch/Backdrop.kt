package com.uobidah.madridtv.screensearch

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import com.uobidah.madridtv.designkit.Palette

/**
 * The ground the screen stands on. The agreed designs are not a flat fill: they are a deep gradient with one soft light
 * source near the top and a vignette that darkens the edges, which is what gives the cards something to sit on.
 *
 * Every colour here is read from the theme, so a theme change moves this backdrop with the rest of the app.
 */
internal class Backdrop(private val ctx: Context) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shader: Shader? = null
    private var light: Shader? = null
    private var vignette: Shader? = null

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 0f || h <= 0f) return
        shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(Palette.bgRaise, Palette.bgDeep, darken(Palette.bgDeep, 0.55f)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        // One light source, high and off to the right: the references all read as lit from above, never from the middle.
        light = RadialGradient(
            w * 0.62f, -h * 0.15f, w * 0.85f,
            intArrayOf(withAlpha(Palette.accent700, 0x3A), withAlpha(Palette.accent700, 0x00)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        vignette = RadialGradient(
            w * 0.5f, h * 0.45f, w * 0.78f,
            intArrayOf(withAlpha(Palette.bgDeep, 0x00), withAlpha(Palette.bgDeep, 0x8C)),
            floatArrayOf(0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        paint.shader = shader
        canvas.drawRect(b, paint)
        paint.shader = light
        canvas.drawRect(b, paint)
        paint.shader = vignette
        canvas.drawRect(b, paint)
        paint.shader = null
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    override fun getOpacity(): Int = PixelFormat.OPAQUE

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

    /** The same hue, darker: used for the bottom of the gradient so the deep end is the theme's own colour, not black. */
    private fun darken(color: Int, factor: Float): Int {
        val r = (android.graphics.Color.red(color) * factor).toInt()
        val g = (android.graphics.Color.green(color) * factor).toInt()
        val b = (android.graphics.Color.blue(color) * factor).toInt()
        return android.graphics.Color.rgb(r, g, b)
    }

    companion object {
        fun of(ctx: Context): Backdrop = Backdrop(ctx)
    }
}
