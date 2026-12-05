package com.uobidah.madridtv.hisn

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
import com.uobidah.madridtv.designkit.Digits
import com.uobidah.madridtv.designkit.Kufi

/** The two faces this screen draws with: Noto Kufi (text) and Cairo (numerals), both OFL, both bundled. */
internal object HisnFonts {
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

internal object HisnText {
    /** The floor for anything that is body text: nothing is shrunk below 11sp. Spec sizes of 10 and 9.5 are fixed, never shrunk. */
    const val FLOOR_SP = 11f
    /** The smallest size of the small labels (counter label, chapter names in lists). The owner's rule: nothing under 12sp. The no-clip test pins it. */
    const val SMALLEST_SP = 12f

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

    fun latin(s: String) = Digits.toLatin(s)

    /** Marks a hit: gold, heavier face. The underline is drawn by the view. */
    class HeavyFace(private val tf: Typeface) : MetricAffectingSpan() {
        override fun updateDrawState(p: TextPaint) { p.typeface = tf }
        override fun updateMeasureState(p: TextPaint) { p.typeface = tf }
    }

    fun highlighted(text: String, start: Int, end: Int, gold: Int, heavy: Typeface): SpannableStringBuilder =
        SpannableStringBuilder(text).apply {
            val s = start.coerceIn(0, text.length); val e = end.coerceIn(s, text.length)
            setSpan(ForegroundColorSpan(gold), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(HeavyFace(heavy), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

    /** Plural-ish count labels, Arabic. */
    fun dhikrCount(n: Int) = when {
        n == 0 -> "لا أذكار"
        n == 1 -> "ذكر واحد"
        n == 2 -> "ذكران"
        n in 3..10 -> "$n أذكار"
        else -> "$n ذكراً"
    }

    fun resultsLine(n: Int, q: String) = when {
        n == 1 -> "نتيجة واحدة للبحث عن «$q»"
        n == 2 -> "نتيجتان للبحث عن «$q»"
        n in 3..10 -> "$n نتائج للبحث عن «$q»"
        else -> "$n نتيجة للبحث عن «$q»"
    }
}
