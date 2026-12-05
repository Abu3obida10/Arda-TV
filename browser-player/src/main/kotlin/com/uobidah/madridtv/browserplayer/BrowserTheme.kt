package com.uobidah.madridtv.browserplayer

import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.widget.Button
import android.widget.TextView
import com.uobidah.madridtv.designkit.Kufi
import com.uobidah.madridtv.designkit.Motion
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Type

/**
 * The only file in this module that names design-kit colours, type and motion. Colours are read by slot name each
 * time they are used (getters, not copies), so a theme change in the kit reaches the player with no edit here.
 * Gold fill marks D-pad focus.
 */
internal object BrowserTheme {
    val barBg: Int get() = Palette.bgRaise
    val fill: Int get() = Palette.card
    val accent: Int get() = Palette.focus
    val line: Int get() = Palette.stroke
    val text: Int get() = Palette.textPrimary
    val textOnAccent: Int get() = Palette.textOnAccent
    val scrim: Int get() = android.graphics.Color.argb(204, android.graphics.Color.red(Palette.bgDeep), android.graphics.Color.green(Palette.bgDeep), android.graphics.Color.blue(Palette.bgDeep))
    val FOCUS_SCALE: Float get() = Motion.FOCUS_SCALE
    val LABEL_SP: Float get() = Type.LABEL

    /** Kufi, at or above the kit's 16sp floor, never ellipsized. */
    fun styleText(t: TextView, sp: Float = Type.LABEL, color: Int = Palette.focus) {
        t.typeface = Kufi.medium(t.context)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp.coerceAtLeast(Type.MIN))
        t.setTextColor(color)
        t.ellipsize = null
        t.includeFontPadding = false
    }

    private fun box(fill: Int, stroke: Int, radiusPx: Float, strokePx: Int) = GradientDrawable().apply {
        setColor(fill); cornerRadius = radiusPx; setStroke(strokePx, stroke)
    }

    fun styleButton(b: Button, iconRes: Int) {
        val d = b.resources.displayMetrics.density
        val r = d * 8f
        val stroke = (d * 2).toInt().coerceAtLeast(1)
        val focused = box(accent, Palette.strokeHi, r, stroke)
        val normal = box(fill, accent, r, stroke)
        b.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focused)
            addState(intArrayOf(android.R.attr.state_pressed), focused)
            addState(intArrayOf(), normal)
        }
        b.setTextColor(
            android.content.res.ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf(android.R.attr.state_pressed), intArrayOf()),
                intArrayOf(textOnAccent, textOnAccent, text)
            )
        )
        b.typeface = Kufi.medium(b.context)
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.MIN)
        b.isAllCaps = false
        b.minHeight = 0; b.minimumHeight = 0; b.minWidth = 0; b.minimumWidth = 0
        val ph = (d * 14).toInt(); val pv = (d * 8).toInt()
        b.setPadding(ph, pv, ph, pv)
        b.maxLines = 1
        b.ellipsize = null
        b.compoundDrawablePadding = (d * 8).toInt()
        b.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0)
        b.setOnFocusChangeListener { v, f ->
            val s = if (f) FOCUS_SCALE else 1f
            v.animate().scaleX(s).scaleY(s).setDuration(Motion.FOCUS_MS).start()
        }
    }
}
