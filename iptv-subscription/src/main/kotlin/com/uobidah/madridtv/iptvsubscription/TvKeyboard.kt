package com.uobidah.madridtv.iptvsubscription

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** One key. Focus is the only state that matters: the remote moves it, OK presses it. */
internal class Key(context: Context, val action: Action, label: String, val wide: Float = 1f) : FrameLayout(context) {
    sealed interface Action {
        data class Char(val text: String) : Action
        data object Shift : Action
        data object Backspace : Action
        data object Clear : Action
        data object Space : Action
        data object Done : Action
        data object ToggleScript : Action
    }

    val label = label
    private val text = TextView(context).apply {
        this.text = label
        textSize = if (label.length > 1) 13f else 17f
        setTextColor(Chrome.text)
        gravity = Gravity.CENTER
        layoutDirection = LAYOUT_DIRECTION_RTL
    }

    init {
        isFocusable = true
        isClickable = true
        background = GradientDrawable().apply {
            setColor(Chrome.key)
            cornerRadius = 10f * resources.displayMetrics.density
            setStroke((1f * resources.displayMetrics.density).toInt(), Chrome.stroke)
        }
        addView(text, LayoutParams(-1, -1))
        setOnFocusChangeListener { _, has ->
            (background as GradientDrawable).setColor(if (has) Chrome.amber else Chrome.key)
            text.setTextColor(if (has) Chrome.amberText else Chrome.text)
        }
    }

    fun setLabel(v: String) { text.text = v }
}

/**
 * The on-screen keyboard. A TV has no text field: the remote has four arrows and OK, so the only keyboard that works
 * is one made of focusable keys.
 *
 * Rows are laid out in reading order and the D-pad's own focus search walks them, so arrows move and OK types.
 * Two scripts share the same keys: Latin for addresses, Arabic for names, digits and the symbols a URL needs always
 * on the top row. The keyboard sits under the form, so the field being typed into stays visible above it.
 */
internal class TvKeyboard(context: Context) : LinearLayout(context) {

    var onKey: ((Key.Action) -> Unit)? = null

    private var script = Script.LATIN
    private var shift = false
    private val rows = LinearLayout(context)

    enum class Script { LATIN, ARABIC }

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_RTL
        background = GradientDrawable().apply {
            setColor(Chrome.panel)
            cornerRadius = 16f * resources.displayMetrics.density
            setStroke((1f * resources.displayMetrics.density).toInt(), Chrome.stroke)
        }
        setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
        rows.orientation = VERTICAL
        rows.layoutDirection = LAYOUT_DIRECTION_RTL
        addView(rows, LayoutParams(-1, 0, 1f))
        build()
    }

    fun script(): Script = script
    fun isShifted(): Boolean = shift

    /** Rebuilt on a script or shift change; focus goes back to the first letter key so the D-pad never gets lost. */
    private fun build() {
        rows.removeAllViews()
        val latin = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        val arabic = listOf("ابتثجحخدذر", "زسشصضطظعغ", "فقكلمنهوي")
        val letters = if (script == Script.LATIN) latin else arabic
        rows.addView(row(SYMBOLS.map { Key(context, Key.Action.Char(it), it) }), lineParams())
        for (line in letters) {
            val keys = line.map { c ->
                val shown = if (script == Script.LATIN && shift) c.uppercaseChar().toString() else c.toString()
                Key(context, Key.Action.Char(shown), shown)
            }
            rows.addView(row(keys), lineParams())
        }
        val last = listOf(
            Key(context, Key.Action.ToggleScript, "ع/EN", wide = 1.2f),
            Key(context, Key.Action.Shift, "⇧"),
            Key(context, Key.Action.Space, "مسافة", wide = 1.8f),
            Key(context, Key.Action.Backspace, "⌫"),
            Key(context, Key.Action.Clear, "مسح"),
            Key(context, Key.Action.Done, "تم", wide = 1.2f)
        )
        rows.addView(row(last), lineParams())
    }

    private fun lineParams() = LayoutParams(-1, 0, 1f).apply { topMargin = dp(6f) }

    private fun row(keys: List<Key>): LinearLayout {
        val line = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }
        for (k in keys) {
            k.setOnClickListener { press(k.action) }
            line.addView(k, LayoutParams(0, -1, k.wide).apply { marginStart = dp(4f) })
        }
        return line
    }

    /**
     * One path for every key: OK on a key and the host's own press both land here, so a script or shift change looks
     * the same however it was asked for.
     */
    internal fun press(action: Key.Action) {
        when (action) {
            Key.Action.Shift -> { shift = !shift; build(); focusFirstLetter() }
            Key.Action.ToggleScript -> {
                script = if (script == Script.LATIN) Script.ARABIC else Script.LATIN
                shift = false
                build()
                focusFirstLetter()
            }
            else -> onKey?.invoke(action)
        }
    }

    /** Puts focus on the first letter of the top letter row: the D-pad lands where typing starts. */
    fun focusFirstLetter() {
        val lettersRow = rows.getChildAt(1) as? LinearLayout ?: return
        (lettersRow.getChildAt(0))?.requestFocus()
    }

    fun focusFirst() { (rows.getChildAt(0) as? LinearLayout)?.getChildAt(0)?.requestFocus() }

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    companion object {
        /** Everything a playlist or panel address needs, always on the top row. */
        val SYMBOLS = listOf(":", "/", ".", "-", "@", "_", "?", "=", "&", "1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    }
}
