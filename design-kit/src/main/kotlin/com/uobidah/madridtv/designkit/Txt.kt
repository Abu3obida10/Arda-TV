package com.uobidah.madridtv.designkit

import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView

/**
 * The one way screens make text: Kufi, RTL, Latin digits, a size floor of Type.MIN, and never an
 * ellipsis. A string that is too wide shrinks by 1sp at a time down to the floor, then wraps onto a
 * second line. If it still does not fit, the layout is wrong, not the string: nothing is cut off and
 * nothing ends in dots.
 */
object Txt {
    fun make(
        c: Context, text: String, sp: Float = Type.BODY, color: Int = Palette.textPrimary,
        bold: Boolean = false, maxLines: Int = 1, gravity: Int = Gravity.START or Gravity.CENTER_VERTICAL
    ): TextView = ArdaText(c).apply {
        size(sp)
        face(if (bold) Kufi.bold(c) else Kufi.medium(c))
        this.text = Digits.toLatin(text)
        setTextColor(color)
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        textDirection = View.TEXT_DIRECTION_RTL
        this.gravity = gravity
        wantedLines = maxLines
        this.maxLines = maxLines
        ellipsize = null
        includeFontPadding = false
        setLineSpacing(0f, Type.LINE)
    }

    /** Display face (Reem Kufi) for screen titles, scores and the clock. */
    fun display(
        c: Context, text: String, sp: Float = Type.DISPLAY, color: Int = Palette.textPrimary,
        heavy: Boolean = true, maxLines: Int = 1, gravity: Int = Gravity.START or Gravity.CENTER_VERTICAL
    ): TextView = ArdaText(c).apply {
        size(sp)
        face(if (heavy) Kufi.displayHeavy(c) else Kufi.display(c))
        letterSpacing = Type.TRACK_DISPLAY
        this.text = Digits.toLatin(text)
        setTextColor(color)
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        textDirection = View.TEXT_DIRECTION_RTL
        this.gravity = gravity
        wantedLines = maxLines
        this.maxLines = maxLines
        ellipsize = null
        includeFontPadding = false
        setLineSpacing(0f, Type.LINE)
    }

    /** Lowers the shrink floor on an existing view, then re-measures it. Never truncates. */
    fun fit(v: TextView, floorSp: Float = Type.MIN) {
        (v as? ArdaText)?.let {
            it.floor = floorSp
            it.requestLayout()
        }
    }
}

/** A TextView that measures itself honestly: shrink to the floor, then wrap, then never clip. */
class ArdaText(c: Context) : TextView(c) {
    private var baseSp: Float = Type.BODY
    /** The unit [size] or [sizePx] last set: the measure pass shrinks in the same unit it was given. */
    private var unit: Int = TypedValue.COMPLEX_UNIT_SP
    var wantedLines: Int = 1

    var floor: Float = Type.MIN
        set(v) {
            field = v.coerceAtLeast(1f)
            requestLayout()
        }

    fun size(sp: Float) {
        baseSp = sp.coerceAtLeast(floor)
        unit = TypedValue.COMPLEX_UNIT_SP
        setTextSize(unit, baseSp)
    }

    /**
     * The size in pixels, for a screen that draws on a design surface of its own. The surface's unit is a pixel there, so
     * nothing multiplies the text by the user's font scale and no sp ever reaches a device whose density is hostile.
     */
    fun sizePx(px: Float) {
        baseSp = px.coerceAtLeast(1f)
        unit = TypedValue.COMPLEX_UNIT_PX
        setTextSize(unit, baseSp)
    }

    fun face(t: Typeface?) {
        typeface = t
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val avail = View.MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        val s = text?.toString().orEmpty()
        if (avail > 0 && s.isNotEmpty()) {
            var sp = baseSp
            setTextSize(unit, sp)
            while (sp > floor && paint.measureText(s) > avail) {
                sp -= 1f
                setTextSize(unit, sp)
            }
            val overflows = paint.measureText(s) > avail
            val want = if (overflows && wantedLines == 1) 2 else wantedLines
            if (maxLines != want) maxLines = want
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
