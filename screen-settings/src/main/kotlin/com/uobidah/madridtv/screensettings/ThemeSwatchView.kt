package com.uobidah.madridtv.screensettings

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import com.uobidah.madridtv.designkit.ArdaTheme
import com.uobidah.madridtv.designkit.Themes

/**
 * One colour scheme as a picture of the home it draws: the backdrop, the bar band, the three club cards and the dock,
 * filled from that theme's own slots. He picks the theme by eye, so the row that used to show only a name now shows
 * every theme side by side. Nothing here holds a colour value: a theme that changes its slots changes its thumbnail.
 */
class ThemeSwatchView(context: Context) : View(context) {

    var theme: ArdaTheme = Themes.ROYAL
        set(value) { field = value; invalidate() }

    /** The chosen theme. Not named selected: View already has setSelected, and a property of that name collides. */
    var chosen: Boolean = false
        set(value) { field = value; invalidate() }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val backdrop = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val card = RectF()
    private val d get() = resources.displayMetrics.density

    init {
        isFocusable = true
        isClickable = true
    }

    override fun onDraw(canvas: Canvas) {
        val s = theme.slots
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val radius = 6f * d
        box.set(0f, 0f, w, h)
        backdrop.shader = LinearGradient(0f, 0f, 0f, h, s.bgDeep, s.bgRaise, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(box, radius, radius, backdrop)
        backdrop.shader = null

        val inset = 3f * d
        // The bar band the launcher draws across the top.
        fill.color = s.cardStrong
        canvas.drawRoundRect(inset, inset, w - inset, inset + 4f * d, 1.5f * d, 1.5f * d, fill)

        // The three club cards, the middle one raised as the home draws it, each with its score line in the theme's gold.
        val top = inset + 6f * d
        val cardHeight = h - top - 9f * d
        val gap = 2f * d
        val cardWidth = (w - 2f * inset - 2f * gap) / 3f
        stroke.strokeWidth = 0.7f * d
        for (i in 0..2) {
            val left = inset + i * (cardWidth + gap)
            card.set(left, top, left + cardWidth, top + cardHeight)
            fill.color = if (i == 1) s.card else s.cardStrong
            canvas.drawRoundRect(card, 1.5f * d, 1.5f * d, fill)
            stroke.color = s.stroke
            canvas.drawRoundRect(card, 1.5f * d, 1.5f * d, stroke)
            fill.color = s.gold400
            canvas.drawRect(left + 2f * d, top + cardHeight - 3f * d, left + cardWidth - 2f * d, top + cardHeight - 1.5f * d, fill)
        }

        // The dock band along the bottom.
        fill.color = s.accent700
        canvas.drawRoundRect(inset, h - 7f * d, w - inset, h - inset, 1.5f * d, 1.5f * d, fill)

        // Chosen: a gold ring at the frame. Focused but not chosen: the same ring, thinner.
        if (chosen || isFocused) {
            stroke.color = s.focus
            stroke.strokeWidth = (if (chosen) 2.2f else 1.4f) * d
            box.set(1.2f * d, 1.2f * d, w - 1.2f * d, h - 1.2f * d)
            canvas.drawRoundRect(box, radius, radius, stroke)
        }
    }
}
