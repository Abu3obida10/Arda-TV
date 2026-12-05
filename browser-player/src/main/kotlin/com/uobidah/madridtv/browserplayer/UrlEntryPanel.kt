package com.uobidah.madridtv.browserplayer

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp

/**
 * A link he can type with the remote alone. No external browser is ever opened, here or anywhere else: what he types is
 * handed to the player, and a link that cannot be played fails inside the player in Arabic.
 *
 * The keys are one grid of focusable buttons, so the D-pad walks it without any custom key handling, and the field is
 * left to right because a URL is.
 */
internal class UrlEntryPanel(context: Context) : FrameLayout(context) {

    private val field = TextView(context).apply {
        BrowserTheme.styleText(this, Type.BODY_L)
        textDirection = TEXT_DIRECTION_LTR
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        setTextColor(Palette.textPrimary)
        background = GradientDrawable().apply {
            setColor(BrowserTheme.panelBg)
            cornerRadius = context.dp(12f).toFloat()
            setStroke(context.dp(2f), Palette.stroke)
        }
        setPadding(context.dp(16f), context.dp(12f), context.dp(16f), context.dp(12f))
        minHeight = context.dp(56f)
    }
    private val keys = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val keyViews = LinkedHashMap<String, Button>()
    private val iconOf = LinkedHashMap<String, Int>()
    private var typed = ""

    /** Handed the finished link; the host decides where it is saved. */
    var onPlay: ((String) -> Unit)? = null
    var onClose: (() -> Unit)? = null

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        visibility = GONE
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(BrowserTheme.panelBg)
                cornerRadius = context.dp(24f).toFloat()
                setStroke(context.dp(2f), Palette.strokeHi)
            }
            setPadding(context.dp(28f), context.dp(24f), context.dp(28f), context.dp(24f))
            addView(TextView(context).apply {
                BrowserTheme.styleText(this, Type.TITLE)
                text = context.getString(R.string.bp_url_title)
                setTextColor(Palette.textPrimary)
                layoutDirection = LAYOUT_DIRECTION_RTL
            })
            addView(field, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(16f) })
            addView(keys, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(16f) })
        }
        addView(column, LayoutParams(context.dp(980f), LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        buildKeys()
    }

    val isOpen: Boolean get() = visibility == VISIBLE

    fun open(initial: String = "") {
        typed = initial
        render()
        visibility = VISIBLE
        keyViews["q"]?.requestFocus()
    }

    fun close() {
        visibility = GONE
        onClose?.invoke()
    }

    fun text(): String = typed

    private fun render() { field.text = if (typed.isEmpty()) context.getString(R.string.bp_url_hint) else typed }

    private fun buildKeys() {
        val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm", "1234567890", "./:-_?=&%")
        val d = resources.displayMetrics.density
        for (row in rows) {
            val line = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutDirection = LAYOUT_DIRECTION_LTR // the keys stay in the order a URL is read
            }
            for (ch in row) {
                val b = Button(context).apply {
                    text = ch.toString()
                    contentDescription = ch.toString()
                    isFocusable = true
                    setTextColor(Palette.textPrimary)
                    typeface = com.uobidah.madridtv.designkit.Kufi.medium(context)
                    background = BrowserTheme.rowBackground(context)
                    setOnClickListener { type(ch.toString()) }
                }
                keyViews[ch.toString()] = b
                line.addView(b, LinearLayout.LayoutParams((56 * d).toInt(), (52 * d).toInt()).apply {
                    marginStart = (4 * d).toInt(); marginEnd = (4 * d).toInt(); topMargin = (4 * d).toInt()
                })
            }
            keys.addView(line)
        }
        val special = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            // LTR container, children added reversed: the visual order then holds whether or not the tree has resolved
            // Arabic layout, which is the same trick the chrome uses. تشغيل ends up rightmost, where his eye lands.
            layoutDirection = LAYOUT_DIRECTION_LTR
        }
        fun build(labelRes: Int, icon: Int, click: () -> Unit): Button {
            val b = Button(context).apply {
                text = context.getString(labelRes)
                contentDescription = context.getString(labelRes)
                isFocusable = true
                BrowserTheme.styleChipShape(this, icon, BrowserTheme.ChipShape.PILL)
                setTextColor(BrowserTheme.textOnAccent)
                setCompoundDrawablePadding((6 * d).toInt())
                setOnClickListener { click() }
            }
            keyViews[context.getString(labelRes)] = b
            iconOf[context.getString(labelRes)] = icon
            return b
        }
        val play = build(R.string.bp_url_play, R.drawable.bp_ic_play) { submit() }
        val delete = build(R.string.bp_url_delete, R.drawable.bp_ic_backspace) { if (typed.isNotEmpty()) typed = typed.dropLast(1); render() }
        val clear = build(R.string.bp_url_clear, R.drawable.bp_ic_clear) { typed = ""; render() }
        val cancel = build(R.string.bp_url_cancel, R.drawable.bp_ic_close) { close() }
        for (b in listOf(cancel, clear, delete, play)) {
            special.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (56 * d).toInt()).apply {
                marginStart = (6 * d).toInt(); marginEnd = (6 * d).toInt(); topMargin = (12 * d).toInt()
            })
        }
        keys.addView(special)
    }

    private fun type(ch: String) {
        if (typed.length >= 512) return
        typed += ch
        render()
    }

    fun submit() {
        val url = typed.trim()
        if (url.isEmpty()) return
        visibility = GONE
        onPlay?.invoke(url)
    }

    /** Harness hooks: press a key by its face, read what has been typed, and press play. */
    fun iconOfForTest(label: String): Int? = iconOf[label]
    fun actionRowForTest(): View = keys.getChildAt(keys.childCount - 1)
    fun actionViewForTest(label: String): View = keyViews[label]!!
    fun pressKeyForTest(label: String) { keyViews[label]?.performClick() }
    fun typedForTest(): String = typed
    fun submitForTest() = submit()
}
