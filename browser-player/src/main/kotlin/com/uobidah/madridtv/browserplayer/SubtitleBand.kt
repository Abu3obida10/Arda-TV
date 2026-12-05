package com.uobidah.madridtv.browserplayer

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp

/**
 * The subtitle band: the stream's own text track, drawn over the picture.
 *
 * It shows only what the stream sends. A stream with no text track, or with one selected and silent, sends nothing and
 * the band stays empty and invisible; it never fills the gap with anything of its own, and there is no translation
 * here. Its own box is a scrim so white text holds up over a bright pitch, and it sits above the chrome when the chrome
 * is up rather than behind it.
 */
class SubtitleBand(context: Context) : TextView(context) {

    init {
        BrowserTheme.styleText(this, Type.TITLE, Palette.textPrimary)
        gravity = Gravity.CENTER
        layoutDirection = LAYOUT_DIRECTION_RTL
        maxLines = 3
        ellipsize = null
        setLineSpacing(0f, 1.15f)
        background = GradientDrawable().apply {
            setColor(BrowserTheme.scrimStrong)
            cornerRadius = context.dp(10f).toFloat()
        }
        setPadding(context.dp(18f), context.dp(10f), context.dp(18f), context.dp(10f))
        visibility = GONE
        isFocusable = false
        includeFontPadding = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.TITLE)
    }

    /** Draw [lines] as one cue block; an empty list means nothing is being said and the band goes away. */
    fun show(lines: List<String>) {
        val text = lines.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        if (text.isEmpty()) { clear(); return }
        this.text = text
        visibility = VISIBLE
    }

    fun clear() {
        text = ""
        visibility = GONE
    }

    fun lineCountNow(): Int = if (visibility == VISIBLE) lineCount else 0
}
