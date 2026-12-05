package com.uobidah.madridtv.quran

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.MetricAffectingSpan
import com.uobidah.madridtv.designkit.Kufi

/** The two faces this screen draws with: Noto Kufi (text) and Cairo (numerals), both OFL, both bundled. */
internal object QuranFonts {
    const val CAIRO_FACE = "fonts/cairo_v.ttf"
    private var cairoBase: Typeface? = null
    private val cairoCache = HashMap<Int, Typeface>()

    fun kufi(c: Context, bold: Boolean): Typeface = if (bold) Kufi.bold(c) else Kufi.medium(c)

    fun cairo(c: Context, weight: Int): Typeface = cairoCache.getOrPut(weight) {
        val base = cairoBase ?: Typeface.createFromAsset(c.applicationContext.assets, CAIRO_FACE).also { cairoBase = it }
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, weight, false)
        else try {
            Typeface.Builder(c.applicationContext.assets, CAIRO_FACE).setFontVariationSettings("'wght' $weight").build() ?: base
        } catch (e: Exception) { base }
    }
}

/** A string laid out in a box. [sp] is the size that was finally used, in design units. */
class Fit(val layout: StaticLayout, val sp: Float) {
    val height: Int get() = layout.height
    val lines: Int get() = layout.lineCount
    fun widestLine(): Float = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: 0f
}

internal object QuranText {
    /** The floor for anything this screen draws: the kit's Type.MIN, so nothing is shrunk below 16. */
    const val FLOOR_SP = com.uobidah.madridtv.designkit.Type.MIN
    /** The small label size: the same floor. The owner's rule: nothing under 16. The no-clip test pins it. */
    const val SMALLEST_SP = com.uobidah.madridtv.designkit.Type.MIN

    fun paint(tf: Typeface, sp: Float, color: Int) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        typeface = tf; textSize = sp; this.color = color
    }

    fun build(text: CharSequence, widthPx: Int, p: TextPaint, align: Layout.Alignment): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, p, widthPx.coerceAtLeast(1))
            .setAlignment(align)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setIncludePad(true)          // top/bottom metrics, not ascent/descent: harakat above and below stay inside
            .setLineSpacing(0f, 1f)
            .build()

    /**
     * Largest size from [startSp] down to [floorSp] (half steps) at which the text takes at most [maxLines] lines.
     * At the floor it keeps whatever line count it has: the caller grows the box. Nothing is ever cut or ellipsized.
     */
    fun fit(
        text: CharSequence, widthPx: Int, startSp: Float, floorSp: Float, maxLines: Int, tf: Typeface, color: Int,
        align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL, maxHeight: Int = Int.MAX_VALUE
    ): Fit {
        var sp = startSp
        while (true) {
            val l = build(text, widthPx, paint(tf, sp, color), align)
            if ((l.lineCount <= maxLines && l.height <= maxHeight) || sp <= floorSp) return Fit(l, sp)
            sp -= 0.5f
        }
    }

    /**
     * A count reads in Arabic-Indic. There is deliberately no Latin twin here: a digit decision belongs where the
     * string is BUILT, never where it is DRAWN, and a helper that converts on the way to the glyph overrides every
     * caller while each call site still looks correct. The clock is Latin because fmt() builds Latin digits.
     */
    fun arabic(s: String) = buildString {
        for (ch in s) append(if (ch in '0'..'9') ('\u0660' + (ch - '0')) else ch)
    }
}
