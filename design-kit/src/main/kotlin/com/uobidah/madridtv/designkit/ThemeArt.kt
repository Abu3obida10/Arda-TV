package com.uobidah.madridtv.designkit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable

/**
 * Theme level art. The navy and gold theme is not a recolour: it carries cut corners and an Islamic
 * geometric background pattern, and both live here so no screen decorates itself.
 */
object ThemeArtwork {
    /** The card background for the active theme: rounded in three themes, chamfered in the navy one. */
    fun surface(c: Context, gradient: Gradient, cornerDp: Float = Radius.CARD, strokeColor: Int = Palette.stroke): Drawable {
        val art = Themes.current.art
        return if (art.corner == CornerStyle.CUT) {
            ChamferDrawable(gradient, c.dp(art.cutDp).toFloat(), c.dp(1f).coerceAtLeast(1), strokeColor)
        } else {
            val k = when (art.corner) { CornerStyle.SOFT -> 1.6f; CornerStyle.SQUARE -> 0.25f; else -> 1f }
            CardArt.fill(c, gradient, cornerDp * k, strokeColor)
        }
    }

    /** The tiled background for the active theme, or null when the theme has no pattern. */
    fun pattern(c: Context, cellDp: Float = 96f, tint: Int = Palette.gold600): Drawable? {
        if (Themes.current.art.pattern == PatternStyle.NONE) return null
        return PatternTile.make(c, c.dp(cellDp), tint, 0x30)
    }
}

/**
 * A chamfered rectangle with a linear gradient fill and a hairline. Drawn as one path, so the corners
 * stay crisp at any size and the card never looks like a rounded rectangle with a fake edge.
 */
class ChamferDrawable(
    private val gradient: Gradient,
    private val cutPx: Float,
    private val strokePx: Int,
    private val strokeColor: Int
) : Drawable() {
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shader: Shader? = null

    override fun onBoundsChange(bounds: Rect) {
        val l = bounds.left.toFloat()
        val t = bounds.top.toFloat()
        val r = bounds.right.toFloat()
        val b = bounds.bottom.toFloat()
        val c = cutPx.coerceAtMost(minOf(r - l, b - t) / 3f)
        path.reset()
        path.moveTo(l + c, t)
        path.lineTo(r - c, t)
        path.lineTo(r, t + c)
        path.lineTo(r, b - c)
        path.lineTo(r - c, b)
        path.lineTo(l + c, b)
        path.lineTo(l, b - c)
        path.lineTo(l, t + c)
        path.close()
        val w = r - l
        val h = b - t
        val d = when (gradient.angleDeg) {
            0 -> floatArrayOf(l, t + h / 2f, r, t + h / 2f)
            45 -> floatArrayOf(l, t, r, b)
            90 -> floatArrayOf(l + w / 2f, t, l + w / 2f, b)
            135 -> floatArrayOf(r, t, l, b)
            180 -> floatArrayOf(r, t + h / 2f, l, t + h / 2f)
            225 -> floatArrayOf(r, b, l, t)
            270 -> floatArrayOf(l + w / 2f, b, l + w / 2f, t)
            else -> floatArrayOf(l, b, r, t)
        }
        shader = LinearGradient(d[0], d[1], d[2], d[3], gradient.colors(), gradient.positions(), Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.shader = shader
        canvas.drawPath(path, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokePx.toFloat()
        paint.color = strokeColor
        canvas.drawPath(path, paint)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(filter: android.graphics.ColorFilter?) { paint.colorFilter = filter; invalidateSelf() }
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}

/**
 * One cell of an Islamic geometric pattern, drawn once into a small bitmap and tiled by the platform.
 * Eight point stars on a diamond lattice, hairline strokes at low alpha: it reads as texture at three
 * metres and never fights the text.
 */
object PatternTile {
    fun make(c: Context, cellPx: Int, tint: Int, alpha: Int): Drawable? {
        val size = cellPx.coerceAtLeast(24)
        if (Themes.current.art.pattern == PatternStyle.DIAGONAL_HAIRLINE) return hairline(c, size, tint, alpha)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size / 72f).coerceAtLeast(1f)
            color = (tint and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)
        }
        val path = Path()
        val s = size.toFloat()
        // star lattice: two rotated squares and their connecting diamond
        for (rot in 0..1) {
            path.reset()
            val r = s * 0.34f
            for (i in 0..3) {
                val a = Math.toRadians(45.0 * i + if (rot == 0) 0.0 else 45.0)
                val x = s / 2f + (r * Math.cos(a)).toFloat()
                val y = s / 2f + (r * Math.sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            canvas.drawPath(path, paint)
        }
        path.reset()
        path.moveTo(s / 2f, 0f)
        path.lineTo(s, s / 2f)
        path.lineTo(s / 2f, s)
        path.lineTo(0f, s / 2f)
        path.close()
        canvas.drawPath(path, paint)
        val d = BitmapDrawable(c.resources, bmp)
        d.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        return d
    }

    /** Silver theme: 45 degree hairlines, one per cell, that tile seamlessly. */
    private fun hairline(c: Context, size: Int, tint: Int, alpha: Int): Drawable {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size / 64f).coerceAtLeast(1f)
            color = (tint and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)
        }
        val path = Path()
        val s = size.toFloat()
        path.moveTo(0f, s)
        path.lineTo(s, 0f)
        canvas.drawPath(path, paint)
        val d = BitmapDrawable(c.resources, bmp)
        d.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        return d
    }
}
