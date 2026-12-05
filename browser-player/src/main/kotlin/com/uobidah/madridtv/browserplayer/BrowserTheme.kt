package com.uobidah.madridtv.browserplayer

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.widget.Button
import android.widget.TextView
import com.uobidah.madridtv.designkit.Kufi
import com.uobidah.madridtv.designkit.Motion
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp

/**
 * The only file in this module that names design-kit colours, type and motion. Colours are read by slot name each
 * time they are used (getters, not copies), so a theme change in the kit reaches the player with no edit here.
 * Gold fill marks D-pad focus.
 */
internal object BrowserTheme {
    val barBg: Int get() = Palette.bgRaise
    val panelBg: Int get() = Palette.bgRaise
    val fill: Int get() = Palette.card
    val accent: Int get() = Palette.focus
    val line: Int get() = Palette.stroke
    val text: Int get() = Palette.textPrimary
    val textOnAccent: Int get() = Palette.textOnAccent
    val scrim: Int get() = scrimOf(Palette.bgDeep, 204)

    /** The subtitle band and the chrome sit over a picture, so their scrim is nearly opaque. */
    val scrimStrong: Int get() = scrimOf(Palette.bgDeep, 232)
    val FOCUS_SCALE: Float get() = Motion.FOCUS_SCALE
    val LABEL_SP: Float get() = Type.LABEL

    private fun scrimOf(slot: Int, alpha: Int): Int = android.graphics.Color.argb(
        alpha,
        android.graphics.Color.red(slot),
        android.graphics.Color.green(slot),
        android.graphics.Color.blue(slot)
    )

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

    /** The chrome's pill: a rounded bar that floats over the picture rather than sitting in a gutter. */
    fun pill(c: Context): GradientDrawable = GradientDrawable().apply {
        setColor(scrimOf(Palette.bgRaise, 236))
        cornerRadius = c.dp(28f).toFloat()
        setStroke(c.dp(1f), Palette.stroke)
    }

    fun rowBackground(c: Context): StateListDrawable {
        val r = c.dp(12f).toFloat()
        val stroke = c.dp(2f).toInt().coerceAtLeast(1)
        val focused = box(Palette.focus, Palette.strokeHi, r, stroke)
        val normal = box(scrimOf(Palette.card, 0), Palette.stroke, r, stroke)
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focused)
            addState(intArrayOf(android.R.attr.state_pressed), focused)
            addState(intArrayOf(), normal)
        }
    }

    /** An icon chip: square, one icon, the focus ring around it. Its meaning is its content description. */
    fun styleChip(b: Button, iconRes: Int) {
        val d = b.resources.displayMetrics.density
        val r = d * 14f
        val stroke = (d * 2).toInt().coerceAtLeast(1)
        val focused = box(accent, Palette.strokeHi, r, stroke)
        val normal = box(fill, accent, r, stroke)
        b.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focused)
            addState(intArrayOf(android.R.attr.state_pressed), focused)
            addState(intArrayOf(), normal)
        }
        b.setTextColor(textOnAccent)
        b.typeface = Kufi.medium(b.context)
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.MIN)
        b.isAllCaps = false
        b.minHeight = 0; b.minimumHeight = 0; b.minWidth = 0; b.minimumWidth = 0
        val p = (d * 14).toInt()
        b.setPadding(p, p, p, p)
        b.maxLines = 1
        b.ellipsize = null
        b.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0)
        b.setOnFocusChangeListener { v, f ->
            val s = if (f) FOCUS_SCALE else 1f
            v.animate().scaleX(s).scaleY(s).setDuration(Motion.FOCUS_MS).start()
        }
    }

    /**
     * The four silhouettes the bar uses. Eleven rounded squares in a row read as one texture at sofa distance, so each
     * group gets a different outline: a circle to close, squares for the skips, a gold disc for play, a wide pill for
     * subtitles, a circle for options, and the screen controls carry no box at all until they are focused.
     */
    enum class ChipShape { SQUARE, CIRCLE, PILL, PLAIN }

    fun styleChipShape(b: Button, iconRes: Int, shape: ChipShape) {
        styleChip(b, iconRes)
        val d = b.resources.displayMetrics.density
        val stroke = (d * 2).toInt().coerceAtLeast(1)
        val radius = when (shape) {
            ChipShape.SQUARE -> d * 14f
            ChipShape.CIRCLE -> d * 999f
            ChipShape.PILL -> d * 999f
            ChipShape.PLAIN -> d * 999f
        }
        val padH = when (shape) {
            ChipShape.PILL -> (d * 22).toInt()
            ChipShape.PLAIN -> (d * 10).toInt()
            else -> (d * 14).toInt()
        }
        val padV = when (shape) {
            ChipShape.PILL -> (d * 12).toInt()
            ChipShape.PLAIN -> (d * 10).toInt()
            else -> (d * 14).toInt()
        }
        b.setPadding(padH, padV, padH, padV)
        val focused = box(accent, Palette.strokeHi, radius, stroke)
        val normal = if (shape == ChipShape.PLAIN) box(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT, radius, 0)
        else box(fill, accent, radius, stroke)
        b.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focused)
            addState(intArrayOf(android.R.attr.state_pressed), focused)
            addState(intArrayOf(), normal)
        }
    }

    /** Play and pause: the one control that is gold all the time, because it is the one he presses most. */
    fun stylePrimary(b: Button, iconRes: Int) {
        styleChip(b, iconRes)
        val d = b.resources.displayMetrics.density
        val focused = box(Palette.gold200, Palette.strokeHi, d * 999f, (d * 2).toInt().coerceAtLeast(1))
        val normal = box(Palette.gold500, Palette.gold200, d * 999f, (d * 2).toInt().coerceAtLeast(1))
        b.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focused)
            addState(intArrayOf(android.R.attr.state_pressed), focused)
            addState(intArrayOf(), normal)
        }
        b.setTextColor(Palette.textOnGold)
        val p = (d * 20).toInt()
        b.setPadding(p, p, p, p)
    }
}
