package com.uobidah.madridtv.radio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.view.KeyEvent
import android.view.View
import com.uobidah.madridtv.designkit.Kufi
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Type

/**
 * The bar's radio chip as a component the home mounts, instead of the home drawing its own: it reads the session,
 * shows the station that is playing (not just an icon), sizes itself to what the bar can hold, and presses through
 * to [RadioChip]. The home gives it a width budget with [availableDp]; the chip picks name, word or glyph.
 *
 * Height is the bar's (30dp); the width is [preferredWidthDp] once the budget is known.
 */
class RadioChipView(context: Context, val controller: RadioController) : View(context) {

    private val kufi: Typeface = Kufi.medium(context)
    private val bold: Typeface = Kufi.bold(context)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    private var budget = Float.MAX_VALUE
    private var fit = RadioChipFit.choose(Float.MAX_VALUE, false, 1f, 1f)

    /** What the bar can spend, in design units. Setting it re-picks name, word or glyph. */
    var availableDp: Float
        get() = budget
        set(v) {
            if (v == budget) return
            budget = v
            repick()
        }

    /** The chip's width in design units, after the budget is known. */
    val preferredWidthDp: Float get() = fit.widthDp

    /** What the chip is showing right now: the station name, "الراديو", or nothing when it is only an icon. */
    val shownLabel: String get() = when {
        fit.station -> controller.nowPlaying?.name ?: RadioChipFit.WORD
        fit.glyphOnly -> ""
        else -> RadioChipFit.WORD
    }

    private val onChange: () -> Unit = { repick(); invalidate() }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        layoutDirection = LAYOUT_DIRECTION_RTL
        contentDescription = "الراديو"
        controller.addListener(onChange)
        setOnClickListener { RadioChip.press(controller); invalidate() }
    }

    private fun measureText(s: String, sp: Float, tf: Typeface): Float {
        val p = TextPaint(TextPaint.ANTI_ALIAS_FLAG)
        p.typeface = tf
        p.textSize = sp * resources.displayMetrics.density
        return p.measureText(s) / resources.displayMetrics.density
    }

    private fun repick() {
        val word = measureText(RadioChipFit.WORD, 11f, kufi)
        val name = controller.nowPlaying?.name?.let { measureText(it, 11f, bold) } ?: Float.MAX_VALUE
        fit = RadioChipFit.choose(budget, RadioChip.isPlaying(controller), word, name)
        requestLayout()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        controller.addListener(onChange)
        repick()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        controller.removeListener(onChange)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (budget == Float.MAX_VALUE) repick()
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(widthMeasureSpec) else dp(fit.widthDp)
        setMeasuredDimension(w, h)
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
            if (event.repeatCount == 0) { RadioChip.press(controller); invalidate() }
            true
        }
        else -> super.onKeyDown(keyCode, event)
    }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        fun px(v: Float) = v * d
        val playing = RadioChip.isPlaying(controller)
        val w = width.toFloat()
        val h = height.toFloat()
        val rad = h / 2f
        rect.set(0f, 0f, w, h)
        fill.shader = null
        fill.color = if (playing) Palette.accent600 else Palette.card
        canvas.drawRoundRect(rect, rad, rad, fill)
        stroke.color = if (playing) Palette.gold400 else Palette.stroke
        stroke.strokeWidth = if (playing) px(2f) else px(1f)
        canvas.drawRoundRect(rect, rad, rad, stroke)
        if (isFocused) {
            stroke.color = Palette.focus
            stroke.strokeWidth = px(3f)
            canvas.drawRoundRect(
                RectF(rect.left + px(2f), rect.top + px(2f), rect.right - px(2f), rect.bottom - px(2f)),
                rad, rad, stroke
            )
        }

        // Icon on the right of the label, the way the bar reads.
        val iconCx = w - px(8f + 7f)
        val iconCy = h / 2f
        val ink = if (playing) Palette.gold300 else Palette.textSecondary
        fill.color = ink
        stroke.color = ink
        stroke.strokeWidth = px(2f)
        stroke.strokeCap = Paint.Cap.ROUND
        val p = Path()
        if (playing) {
            canvas.drawRect(iconCx - px(6f), iconCy - px(2.5f), iconCx - px(2f), iconCy + px(2.5f), fill)
            p.moveTo(iconCx - px(2f), iconCy - px(2.5f))
            p.lineTo(iconCx + px(2f), iconCy - px(6f))
            p.lineTo(iconCx + px(2f), iconCy + px(6f))
            p.lineTo(iconCx - px(2f), iconCy + px(2.5f))
            p.close()
            canvas.drawPath(p, fill)
            canvas.drawArc(RectF(iconCx + px(1f), iconCy - px(6f), iconCx + px(9f), iconCy + px(6f)), -50f, 100f, false, stroke)
        } else {
            p.moveTo(iconCx - px(4f), iconCy - px(6f))
            p.lineTo(iconCx + px(6f), iconCy)
            p.lineTo(iconCx - px(4f), iconCy + px(6f))
            p.close()
            canvas.drawPath(p, fill)
        }
        stroke.strokeCap = Paint.Cap.BUTT

        val label = shownLabel
        if (label.isEmpty()) return
        val boxPx = (w - px(RadioChipFit.CHROME)).toInt().coerceAtLeast(1)
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            typeface = if (fit.station) bold else kufi
            textSize = px(LABEL_SP)
            color = if (playing) Palette.textPrimary else Palette.textSecondary
        }
        // One line, cut at the box with an ellipsis: the chip's height is the layout's own row and a second line used to
        // be drawn below it, half outside the chip.
        val oneLine = android.text.TextUtils.ellipsize(label, paint, boxPx.toFloat(), android.text.TextUtils.TruncateAt.END).toString()
        val layout = StaticLayout.Builder.obtain(oneLine, 0, oneLine.length, paint, boxPx)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setIncludePad(true)
            .setMaxLines(1)
            .build()
        canvas.save()
        canvas.translate(px(8f), (h - layout.height) / 2f)
        layout.draw(canvas)
        canvas.restore()
    }

    private companion object {
        /** The bar's label size. Below the kit floor on purpose: every label in the bar is drawn at 11sp. */
        const val LABEL_SP = 11f
    }
}
