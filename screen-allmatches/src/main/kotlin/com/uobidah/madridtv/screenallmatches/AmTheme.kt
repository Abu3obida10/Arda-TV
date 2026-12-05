package com.uobidah.madridtv.screenallmatches

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import com.uobidah.madridtv.designkit.CardArt
import com.uobidah.madridtv.designkit.Gradients
import com.uobidah.madridtv.designkit.IconArt
import com.uobidah.madridtv.designkit.IconSize
import com.uobidah.madridtv.designkit.Icons
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type

/**
 * This module's only door to the design kit. Every colour is a [Palette] slot read at the moment it is used,
 * so a theme change moves this screen with the rest of the app. No hex lives in this module's Kotlin.
 */
internal object AmTheme {
    val bg: Int get() = Palette.bgDeep
    val header: Int get() = Palette.bgRaise
    val text: Int get() = Palette.textPrimary
    val secondary: Int get() = Palette.textSecondary
    val muted: Int get() = Palette.textMuted
    val gold: Int get() = Palette.gold400
    /** The kit live token, read by name. It is not defined here. */
    val live: Int get() = Palette.live
    val onGold: Int get() = Palette.textOnGold
    val failBar: Int get() = Palette.liveSoft

    fun dp(ctx: Context, v: Float): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()
    fun dp(ctx: Context, v: Int): Int = dp(ctx, v.toFloat())

    /** Type steps for the stage: TV sizes, one step down on a phone. Nothing is below the kit floor. */
    fun big(narrow: Boolean): Float = if (narrow) Type.BODY else Type.BODY_L
    fun mid(narrow: Boolean): Float = if (narrow) Type.LABEL else Type.BODY
    fun small(): Float = Type.CAPTION

    /**
     * The ground the whole screen sits on: the kit's page gradient, not one flat colour, so the cards sit on a page with
     * some depth of its own and the hairline is not the only thing separating them from it.
     */
    fun pageGround(ctx: Context): GradientDrawable = CardArt.fill(ctx, Gradients.veil, cornerDp = 0f, strokeColor = 0)

    /** Card body for a row or a card. */
    fun cardBackground(ctx: Context): GradientDrawable = CardArt.fill(ctx, Gradients.card, Radius.CARD_S)

    /** A kit Kufi text view. [maxLines] is generous: the kit shrinks to its floor and then wraps, nothing is cut. */
    fun label(ctx: Context, text: CharSequence, sp: Float, color: Int = this.text, bold: Boolean = false): TextView =
        Txt.make(ctx, text.toString(), sp, color, bold, maxLines = MAX_LINES, gravity = Gravity.START or Gravity.TOP).apply {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }

    /**
     * A plain kit-Kufi text view for short fixed strings (day tabs). It does not use the kit's shrink-to-fit measure,
     * which can undersize a two-line tab; these strings never need shrinking.
     */
    fun plain(ctx: Context, text: CharSequence, sp: Float, color: Int = this.text, bold: Boolean = false): TextView =
        TextView(ctx).apply {
            this.text = com.uobidah.madridtv.designkit.Digits.toLatin(text.toString())
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            typeface = if (bold) com.uobidah.madridtv.designkit.Kufi.bold(ctx) else com.uobidah.madridtv.designkit.Kufi.medium(ctx)
            ellipsize = null
            maxLines = MAX_LINES
            includeFontPadding = false
            textDirection = View.TEXT_DIRECTION_RTL
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            gravity = Gravity.CENTER
        }

    /**
     * A kit-Kufi line whose digits stay exactly as written. Every kit factory, this module's included, folds a string
     * to Latin on the way in, and the date block is one of the strings that has to be Arabic-Indic, so this one is
     * built without that fold. Short fixed strings only: it does not shrink or wrap.
     */
    fun plainIndic(ctx: Context, text: CharSequence, sp: Float, color: Int = this.text): TextView =
        TextView(ctx).apply {
            this.text = text.toString()
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            typeface = com.uobidah.madridtv.designkit.Kufi.medium(ctx)
            ellipsize = null
            maxLines = 1
            includeFontPadding = false
            textDirection = View.TEXT_DIRECTION_RTL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }

    /**
     * One fixed-height line. The text steps down 1sp at a time to the kit floor to fit the width; if it still does not
     * fit it is cut at a whole word and closed with an ellipsis, so the row never grows.
     */
    class OneLine(ctx: Context, private val full: String, private val baseSp: Float, private val alt: String? = null) : TextView(ctx) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val avail = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            var sp = baseSp
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
            if (avail > 0 && full.isNotEmpty()) {
                while (sp > Type.MIN && paint.measureText(full) > avail) { sp -= 1f; setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp) }
                var shown = full
                // A scorer that does not fit with the minute loses the minute and keeps the whole name.
                if (paint.measureText(shown) > avail && alt != null && paint.measureText(alt) <= avail) shown = alt
                if (paint.measureText(shown) > avail) {
                    val words = (alt ?: full).split(' ')
                    var n = words.size - 1
                    while (n > 1 && paint.measureText(words.take(n).joinToString(" ") + "\u2026") > avail) n--
                    shown = words.take(n.coerceAtLeast(1)).joinToString(" ") + "\u2026"
                    if (paint.measureText(shown) > avail) {
                        var k = words[0].length
                        while (k > 1 && paint.measureText(words[0].take(k) + "\u2026") > avail) k--
                        shown = words[0].take(k) + "\u2026"
                    }
                }
                if (text.toString() != shown) text = shown
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    fun oneLine(ctx: Context, text: CharSequence, sp: Float, color: Int = this.text, bold: Boolean = false, alt: CharSequence? = null): TextView =
        OneLine(ctx, com.uobidah.madridtv.designkit.Digits.toLatin(text.toString()), sp, alt?.let { com.uobidah.madridtv.designkit.Digits.toLatin(it.toString()) }).apply {
            setTextColor(color)
            typeface = if (bold) com.uobidah.madridtv.designkit.Kufi.bold(ctx) else com.uobidah.madridtv.designkit.Kufi.medium(ctx)
            maxLines = 1
            includeFontPadding = false
            textDirection = View.TEXT_DIRECTION_RTL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }

    /**
     * One line that holds the longest of [candidates] that fits the width it is given, measured at measure time because
     * the width comes from the layout and not from here. Every candidate is a whole reading of the same data: all the
     * scorers, then one fewer with the count of those left out, down to the count alone. So the line shows the most the
     * row can hold, never cuts a name and never grows past one line.
     */
    class Fitting(ctx: Context, private val candidates: List<String>, private val baseSp: Float) : TextView(ctx) {
        init {
            // Never empty before the first measure: a view measured at no width would otherwise draw nothing at all.
            text = candidates.lastOrNull().orEmpty()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val avail = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            if (avail <= 0 || candidates.isEmpty()) return super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            val shown = fit(avail) ?: candidates.last()
            if (text.toString() != shown) text = shown
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        /** The longest candidate that fits [avail] at the base size or a step below it, or null when none fits even at MIN. */
        private fun fit(avail: Int): String? {
            var sp = baseSp
            while (true) {
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
                val pick = candidates.firstOrNull { paint.measureText(it) <= avail }
                if (pick != null || sp <= Type.MIN) return pick
                sp -= 1f
            }
        }
    }

    fun fitting(ctx: Context, candidates: List<String>, sp: Float, color: Int, gravity: Int, bold: Boolean = false): TextView =
        Fitting(ctx, candidates.map { com.uobidah.madridtv.designkit.Digits.toLatin(it) }, sp).apply {
            setTextColor(color)
            typeface = if (bold) com.uobidah.madridtv.designkit.Kufi.bold(ctx) else com.uobidah.madridtv.designkit.Kufi.medium(ctx)
            maxLines = 1
            includeFontPadding = false
            textDirection = View.TEXT_DIRECTION_RTL
            // In an RTL line START is the right edge: the home side's names hug it, the away side's hug the left.
            textAlignment = if (gravity and Gravity.RIGHT == Gravity.RIGHT) View.TEXT_ALIGNMENT_VIEW_START else View.TEXT_ALIGNMENT_VIEW_END
            this.gravity = gravity
        }

    /** Display-face text for scores and times. */
    fun display(ctx: Context, text: CharSequence, sp: Float, color: Int = this.text): TextView =
        Txt.display(ctx, text.toString(), sp, color, heavy = false, maxLines = MAX_LINES, gravity = Gravity.START or Gravity.TOP).apply {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }

    /** A kit icon in an ImageView. Falls back to nothing drawn (never a glyph) if the icon cannot load. */
    fun icon(ctx: Context, icon: Icons.Icon, tint: Int = text, sizeDp: Float = IconSize.MD, mirror: Boolean = false): ImageView =
        ImageView(ctx).apply {
            setImageDrawable(IconArt.drawable(ctx, icon, tint, sizeDp))
            if (mirror) scaleX = -1f
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }

    /** A fixed-height box whose text steps down to the kit floor, then wraps to [lines], then is cut at a whole word. */
    class FitText(ctx: Context, private val full: String, private val baseSp: Float, private val lines: Int) : TextView(ctx) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val avail = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            var sp = baseSp
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
            if (avail > 0 && full.isNotEmpty()) {
                fun count(s: String) = android.text.StaticLayout.Builder.obtain(s, 0, s.length, paint, avail).setIncludePad(false).build().lineCount
                while (sp > Type.MIN && count(full) > lines) { sp -= 1f; setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp) }
                var shown = full
                if (count(shown) > lines) {
                    val words = full.split(' ')
                    var n = words.size - 1
                    while (n > 1 && count(words.take(n).joinToString(" ") + "\u2026") > lines) n--
                    shown = words.take(n.coerceAtLeast(1)).joinToString(" ") + "\u2026"
                    if (count(shown) > lines) {
                        var k = words[0].length
                        while (k > 1 && count(words[0].take(k) + "\u2026") > lines) k--
                        shown = words[0].take(k) + "\u2026"
                    }
                }
                if (text.toString() != shown) text = shown
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    /**
     * A club name that never ends in an ellipsis. It takes the full name at the base size and steps down to the floor
     * while it does not fit. At the floor it moves down a ladder of whole readings: the name without its qualifier (the
     * phrase that starts at a word beginning with the preposition "li", as in "للألعاب الرياضية"), then the name without
     * a leading "نادي", then fewer whole words. No step adds dots or cuts a word. Short names said aloud are not
     * invented here; they need a data file, and the ladder takes them in [shortNames] when one is supplied.
     */
    class NameFit(ctx: Context, private val full: String, private val baseSp: Float, private val lines: Int, private val shortNames: List<String>) : TextView(ctx) {
        private fun ladder(): List<String> {
            val out = ArrayList<String>()
            fun add(c: String) { val t = c.trim(); if (t.isNotEmpty() && t !in out) out += t }
            add(full)
            val words = full.split(' ').filter { it.isNotEmpty() }
            val q = words.indexOfFirst { it.length > 2 && it.startsWith("\u0644\u0644") }
            if (q > 0) add(words.take(q).joinToString(" "))
            shortNames.forEach { add(it) }
            val noClub = if (words.size > 2 && words[0] == "\u0646\u0627\u062F\u064A") words.drop(1) else words
            add(noClub.joinToString(" "))
            for (n in noClub.size - 1 downTo 1) add(noClub.take(n).joinToString(" "))
            return out
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val avail = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, baseSp)
            if (avail > 0 && full.isNotEmpty()) {
                fun count(s: String) = android.text.StaticLayout.Builder.obtain(s, 0, s.length, paint, avail).setIncludePad(false).build().lineCount
                var sp = baseSp
                while (sp > Type.MIN && count(full) > lines) { sp -= 1f; setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp) }
                val shown = ladder().firstOrNull { count(it) <= lines } ?: ladder().last()
                if (text.toString() != shown) text = shown
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    fun fitName(ctx: Context, text: String, sp: Float, color: Int, lines: Int, shortNames: List<String> = emptyList()): TextView =
        NameFit(ctx, com.uobidah.madridtv.designkit.Digits.toLatin(text), sp, lines, shortNames).apply {
            setTextColor(color)
            typeface = com.uobidah.madridtv.designkit.Kufi.bold(ctx)
            maxLines = lines
            includeFontPadding = false
            textDirection = View.TEXT_DIRECTION_RTL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }

    fun fit(ctx: Context, text: CharSequence, sp: Float, color: Int = this.text, bold: Boolean = false, lines: Int = 1): TextView =
        FitText(ctx, com.uobidah.madridtv.designkit.Digits.toLatin(text.toString()), sp, lines).apply {
            setTextColor(color)
            typeface = if (bold) com.uobidah.madridtv.designkit.Kufi.bold(ctx) else com.uobidah.madridtv.designkit.Kufi.medium(ctx)
            maxLines = lines
            includeFontPadding = false
            textDirection = View.TEXT_DIRECTION_RTL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }

    /**
     * A fill with a focus look inside its own bounds: a thin ring in the kit focus colour over a wider, fainter one.
     * It never draws outside the view, so no neighbour or edge can clip it.
     */
    fun focusable(
        ctx: Context,
        fill: () -> GradientDrawable,
        focused: (() -> GradientDrawable)? = null
    ): android.graphics.drawable.StateListDrawable = android.graphics.drawable.StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused),
            focused?.invoke() ?: CardArt.fill(ctx, Gradients.cardFocused, Radius.CARD_S, Palette.gold600))
        addState(intArrayOf(), fill())
    }

    fun solid(ctx: Context, color: Int, cornerDp: Float = Radius.CHIP): Drawable = CardArt.solid(ctx, color, cornerDp)

    /** The same fill as a shape this module can restroke for the focus state. */
    fun solidFill(ctx: Context, color: Int, cornerDp: Float = Radius.CHIP): GradientDrawable =
        GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; cornerRadius = dp(ctx, cornerDp).toFloat(); setColor(color) }

    const val MAX_LINES = 8
}
