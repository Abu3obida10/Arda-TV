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
 * The words are drawn at [VERSE_SP] or larger and are never shrunk to fit: a line that does not fit one line takes two
 * at the same size, and the band is tall enough for two. It is a readout, not a control: no focus.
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
     * The height this band needs for [verse] at [wDp], computed from the line count the words actually take at this
     * width - not from a one-or-two branch. The type never shrinks to fit, so the band grows instead, and the layout
     * reserves this before it places anything: a band sized for one line and handed two draws the second over the news.
     */
    fun requiredHeight(verse: VerseModel?, wDp: Float): Float {
        val c = context
        val d = c.resources.displayMetrics.density
        val textW = wDp - 8f - PILL_W - 12f - 16f
        val tallest = linesFor(verse).maxOfOrNull {
            HV.heightAt(HV.text(c, it.text, VERSE_SP, 0, false, Gravity.CENTER, lines = MAX_LINES, floorSp = VERSE_SP), c.dp(textW)) / d
        } ?: 0f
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
        val pillW = PILL_W
        pill.text = line.label
        pill.setTextColor(s.onAccent)
        pill.background = HV.round(s.accent, 10f, c)
        HV.put(this, pill, w - 8f - pillW, 10f, pillW, ONE_LINE - 20f)
        val textW = w - 8f - pillW - 12f - 16f
        val d = c.resources.displayMetrics.density
        // One view, wrapped at the band's width: whatever the words need, the reserve above already made room for it.
        val tv = HV.text(c, line.text, VERSE_SP, s.ink, false, Gravity.CENTER, lines = MAX_LINES, floorSp = VERSE_SP)
        val th = HV.heightAt(tv, c.dp(textW)) / d
        HV.put(this, tv, 16f, ((height / d - th) / 2f).coerceAtLeast(1f), textW, th)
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
        const val ONE_LINE = 46f
        /** The most lines the band will ever draw: past this the words would cover the news, so the count is capped here. */
        const val MAX_LINES = 4
        /** Air above and below the words. */
        const val PAD = 8f
        const val PILL_W = 84f
        const val TURN_MS = 20_000L
    }
}
