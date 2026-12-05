package com.uobidah.madridtv.designkit

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout

/**
 * Gives its one child the D-pad focus look: a 4dp gold ring, a soft glow built from stacked
 * translucent strokes (no blur, cheap on a weak GPU), a dark hairline inside the ring so the gold
 * stays legible on a light card, and a small scale. It reserves OUTSET_DP on every side, so the ring
 * is never clipped by the parent.
 */
class FocusFrame(context: Context) : FrameLayout(context) {
    var cornerDp = Radius.CARD
    var ringDp = RING_DP
    var glowDp = GLOW_DP
    var ringColor = Palette.gold400
    var glowColor = Palette.gold500
    var separationColor = Palette.bgDeep

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        clipChildren = false
        clipToPadding = false
        setWillNotDraw(false)
        val o = context.dp(OUTSET_DP)
        setPadding(o, o, o, o)
    }

    override fun addView(child: View?, index: Int, params: ViewGroup.LayoutParams?) {
        super.addView(child, index, params)
        child?.setOnFocusChangeListener { _, has ->
            val s = if (has) Motion.FOCUS_SCALE else 1f
            animate().scaleX(s).scaleY(s).setDuration(Motion.FOCUS_MS).start()
            invalidate()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val c = if (childCount > 0) getChildAt(0) else return
        if (!c.hasFocus() && !c.isFocused) return
        val ring = context.dp(ringDp).toFloat()
        val glow = context.dp(glowDp).toFloat()
        val half = ring / 2f
        val r = context.dp(cornerDp) + half

        // Glow: three concentric strokes, widest and faintest first. No shadow layer, so it costs nothing.
        rect.set(c.left - half, c.top - half, c.right + half, c.bottom + half)
        val steps = floatArrayOf(1f, 0.66f, 0.33f)
        val alphas = intArrayOf(0x14, 0x1E, 0x2E)
        for (i in steps.indices) {
            paint.strokeWidth = ring + glow * steps[i] * 2f
            paint.color = (glowColor and 0x00FFFFFF) or (alphas[i] shl 24)
            canvas.drawRoundRect(rect, r + glow * steps[i] * 0.5f, r + glow * steps[i] * 0.5f, paint)
        }

        // Ring.
        paint.strokeWidth = ring
        paint.color = ringColor
        canvas.drawRoundRect(rect, r, r, paint)

        // Dark hairline inside the ring, so a gold ring on a light card still reads as one ring.
        val inset = ring / 2f + context.dp(SEPARATION_DP) / 2f
        rect.set(c.left - inset, c.top - inset, c.right + inset, c.bottom + inset)
        paint.strokeWidth = context.dp(SEPARATION_DP).toFloat()
        paint.color = separationColor
        canvas.drawRoundRect(rect, context.dp(cornerDp) + inset, context.dp(cornerDp) + inset, paint)
    }

    companion object {
        const val RING_DP = 4f
        const val GLOW_DP = 8f
        const val SEPARATION_DP = 1.5f
        const val SCALE = Motion.FOCUS_SCALE
        const val ANIM_MS = Motion.FOCUS_MS
        const val OUTSET_DP = RING_DP + GLOW_DP
    }
}
