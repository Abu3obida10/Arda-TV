package com.uobidah.madridtv.island

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.Drawable
import android.view.View

/**
 * The island's leading circle: the app that is playing, clipped to a disc, under a ring in the theme's gold. A host that
 * cannot name the app leaves [icon] null and the fallback glyph is drawn in the same disc, so the circle is never the
 * empty ring he reported. The ring colour comes from the caller: nothing here holds a theme value.
 */
class CircleIconView(context: Context) : View(context) {

    var icon: Drawable? = null
        set(value) { field = value; invalidate() }

    var fallback: Drawable? = null
        set(value) { field = value; invalidate() }

    var ringColor: Int = 0
        set(value) { field = value; invalidate() }

    private val disc = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clip = Path()
    private val d get() = resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) / 2f

        disc.color = (ringColor and 0x00FFFFFF) or 0x2E000000
        canvas.drawCircle(cx, cy, r, disc)

        val art = icon ?: fallback
        if (art != null) {
            clip.reset()
            clip.addCircle(cx, cy, r * 0.88f, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            val inset = (r * 0.2f).toInt()
            art.setBounds(inset, inset, width - inset, height - inset)
            art.draw(canvas)
            canvas.restore()
        }

        ring.strokeWidth = 1f * d
        // 0x99000000 is past Int.MAX_VALUE, so the literal is a Long until it is narrowed here.
        ring.color = (ringColor and 0x00FFFFFF) or 0x99000000.toInt()
        canvas.drawCircle(cx, cy, r - ring.strokeWidth / 2f, ring)
    }
}
