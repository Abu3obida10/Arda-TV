package com.uobidah.madridtv.screenhome

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.dp

/**
 * The verse band: its own band above the news, a gold pill at the right and the words across it. It shows the host's
 * daily verse when there is one, then his eight fixed lines in his order, turning every [TURN_MS] like the news band
 * turns its headlines. The pill names what is actually showing, so a hadith is never labelled an ayah.
 *
 * The words are drawn at [VERSE_SP], and the band is sized for the lines they really take at the band's width, not for
 * a one-or-two branch. A verse that would take more lines than the band draws, or more height than its budget, is drawn
 * a unit smaller at a time until it fits, down to [MIN_SP]: the words are never cut and the band never grows into the
 * card row below it. A verse that fits one line keeps the band at [ONE_LINE], so a short verse moves nothing. It is a
 * readout, not a control: no focus.
 */
internal class VerseBandView(context: Context) : FrameLayout(context) {
    private val pill = HV.text(context, "", 11f, 0, bold = true)
    private var words: TextView? = null
    private var lines: List<Shown> = emptyList()
    private var idx = 0
    private var skin: HomeSkin? = null
    private var w = 0f

    /** One thing the band can show: the pill's word and the words themselves. */
    internal data class Shown(val label: String, val text: String)

    /**
     * One measurement of a line's words: the size they are drawn at, the lines they take, the height they need in
     * pixels and in design units, and the measured view itself, so the draw places the very text the reserve sized.
     */
    internal class Fit(val sp: Float, val lines: Int, val px: Int, val hDp: Float, val view: TextView)

    private val turn = object : Runnable {
        override fun run() {
            if (lines.size < 2) return
            idx = (idx + 1) % lines.size
            draw()
            postDelayed(this, TURN_MS)
        }
    }

    init { layoutDirection = LAYOUT_DIRECTION_LTR }

    /** What the band shows for a model: the host's verse first, then his eight, never a label without its words. */
    internal fun linesFor(verse: VerseModel?): List<Shown> {
        val own = Religious.LINES.map { Shown(it.kind.label, it.text + (it.source?.let { s -> " ($s)" } ?: "")) }
        val daily = verse?.takeIf { it.text.isNotBlank() }?.let { listOf(Shown(HomeText.VERSE_TITLE, it.text + " (" + it.reference + ")")) } ?: emptyList()
        return daily + own
    }

    /**
     * The width the words are given at a band [wDp] wide: the band's own inset, the pill, and the gap that keeps the
     * last word off the pill, plus [SLACK]. A wrapped line carries its trailing space in the width it measures, and a
     * space is never drawn, so the words are given one space more than the gap: without it a line that ends exactly at
     * the gap measures a space wider than its box and reads as clipped text at every density where a space is not a
     * whole pixel. The slack comes out of the 20 units of air between the words and the pill, so nothing moves.
     */
    private fun textWidth(wDp: Float): Float = wDp - 8f - PILL_W - 12f - 16f + SLACK

    /**
     * The words at [textW]: the largest size from [VERSE_SP] down to [MIN_SP] that both fits [MAX_BAND] and stays inside
     * [MAX_LINES], with the lines and the height they take there. The view it returns is the one it measured, so what is
     * drawn is what was reserved. Both conditions matter: the budget keeps the band off the card row, and the line count
     * keeps the words off the draw's own cap, which cuts a fifth line without an ellipsis. A verse long enough to need
     * more lines than the cap at the smallest readable size keeps shrinking rather than losing its end.
     */
    internal fun fitFor(text: String, textW: Float): Fit {
        val c = context
        val d = c.resources.displayMetrics.density
        var sp = VERSE_SP
        while (true) {
            val tv = HV.text(c, text, sp, 0, false, Gravity.CENTER, lines = MAX_LINES, floorSp = sp)
            val px = HV.heightAt(tv, c.dp(textW))
            val h = px / d
            if ((tv.lineCount <= MAX_LINES && h + PAD * 2f <= MAX_BAND) || sp <= MIN_SP) return Fit(sp, tv.lineCount, px, h, tv)
            sp -= 1f
        }
    }

    /**
     * The height this band needs for [verse] at [wDp], computed from the lines the words actually take at this width -
     * not from a one-or-two branch. The layout reserves this before it places anything: a band sized for one line and
     * handed two draws the second over the news.
     */
    fun requiredHeight(verse: VerseModel?, wDp: Float): Float {
        val textW = textWidth(wDp)
        val tallest = linesFor(verse).maxOfOrNull { fitFor(it.text, textW).hDp } ?: 0f
        return (tallest + PAD * 2f).coerceAtLeast(ONE_LINE)
    }

    fun bind(verse: VerseModel?, skin: HomeSkin, wDp: Float) {
        this.skin = skin
        this.w = wDp
        background = HV.round(HV.withAlpha(skin.card, 0.85f), 14f, context, HV.withAlpha(skin.cardStroke, 0.5f))
        lines = linesFor(verse)
        idx = 0
        removeCallbacks(turn)
        draw()
        if (lines.size > 1) postDelayed(turn, TURN_MS)
    }

    private fun draw() {
        val s = skin ?: return
        val line = lines.getOrNull(idx) ?: return
        removeAllViews()
        val c = context
        val d = c.resources.displayMetrics.density
        val pillW = PILL_W
        pill.text = line.label
        pill.setTextColor(s.onAccent)
        pill.background = HV.round(s.accent, 10f, c)
        HV.put(this, pill, w - 8f - pillW, 10f, pillW, ONE_LINE - 20f)
        val textW = textWidth(w)
        // One view, wrapped at the band's width: whatever the words need, the reserve above already made room for it.
        val fit = fitFor(line.text, textW)
        val tv = fit.view.apply { setTextColor(s.ink) }
        // Placed in whole pixels, at the height it measured: a box rounded down from the units it was measured in would
        // be a pixel shorter than the text it holds, which is the one-pixel clip the 1280 render kept reporting.
        // The box is never narrower than the widest line the layout actually produced. A wrapped line carries its
        // trailing space in that width, and SLACK covers one space at VERSE_SP as a fixed number of design units: at a
        // density where that space is wider, the last word sat six pixels past the box and the render read it as clipped
        // text. Asking the layout for its own line widths removes the guess instead of adding a second one.
        val laidOut = tv.layout?.let { l -> (0 until l.lineCount).maxOfOrNull { l.getLineWidth(it) } ?: 0f } ?: 0f
        val boxPx = maxOf(c.dp(textW).toFloat(), kotlin.math.ceil(laidOut.toDouble()).toFloat()).toInt()
        addView(tv, LayoutParams(boxPx, fit.px).apply {
            leftMargin = c.dp(16f)
            topMargin = c.dp(((height / d - fit.hDp) / 2f).coerceAtLeast(1f))
            gravity = Gravity.LEFT or Gravity.TOP
        })
        words = tv
        shownLines = tv.lineCount
        shownIndex = idx
    }

    /** What is drawn now, for a check: the pill's word, the words, and how many lines they took. */
    internal fun pillWord(): String = pill.text.toString()
    internal fun shownText(): String = words?.text?.toString().orEmpty()
    internal var shownLines = 0
        private set
    internal var shownIndex = 0
        private set
    internal fun turnForTest() { idx = (idx + 1) % lines.size.coerceAtLeast(1); draw() }
    internal fun countForTest(): Int = lines.size

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(turn)
    }

    companion object {
        const val VERSE_SP = 14f
        /**
         * The smallest the words may shrink to. At 9 units a four-line verse still fits [MAX_BAND] with the lines spaced
         * as [com.uobidah.madridtv.designkit.Type.LINE] spaces them, so [MAX_LINES] and the budget are reachable together
         * without cutting the words; a verse that needs a fifth line at this size is longer than the band can read.
         */
        const val MIN_SP = 9f
        const val ONE_LINE = 46f
        /** The most lines the band will ever draw: past this the words would cover the news, so the count is capped here. */
        const val MAX_LINES = 4
        /** Air above and below the words. */
        const val PAD = 8f
        const val PILL_W = 84f
        const val TURN_MS = 20_000L
        /**
         * One space at [VERSE_SP]: the width a wrapped line can measure past its last drawn word, given back to the box
         * so a trailing space never reads as text wider than its box.
         */
        const val SLACK = 6f
        /**
         * The tallest the band may reserve and still leave the card row the 256 its content needs, with the design's
         * gaps intact. The surface is 720 units tall; from its bottom sit 26 + the 38-unit ticker, then 8 above the
         * band, then under the band 8 + 66 (dock) + 14 + 106 (prayer/weather panel) + 12 + 74 (the cards' top). That
         * leaves 720 - 26 - 38 - 8 - 8 - 66 - 14 - 106 - 12 - 74 - 256 = 112 units for the band. Past it the card row
         * is crushed under its floor and the panel is pushed into the cards, which is what a four-line verse did.
         */
        const val MAX_BAND = 112f
    }
}
