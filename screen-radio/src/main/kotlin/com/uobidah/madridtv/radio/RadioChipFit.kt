package com.uobidah.madridtv.radio

/**
 * How wide the bar's radio chip can be, and what it says at that width. Pure arithmetic on measured text widths, so
 * the answer for a given bar can be checked without a screen: the home measures its own strings and asks this.
 *
 * Order of what gives way, decided by what the owner reads first: the station name beats the word, the word beats the
 * glyph. A name is never cut: it is shown whole or not at all.
 */
object RadioChipFit {

    const val WORD = "الراديو"
    /** Icon (14) + its gap (4) + the label's trailing pad (12) + the leading pad (8). */
    const val CHROME = 38f
    /** The icon-only chip. */
    const val GLYPH = 30f

    data class Fit(val widthDp: Float, val label: String, val station: Boolean) {
        /** True when the chip is just an icon, which the owner reads as "no radio" - the case to avoid. */
        val glyphOnly: Boolean get() = widthDp <= GLYPH + 0.01f
    }

    /**
     * @param availableDp what the bar can spend on the chip
     * @param wordWidthDp the width of "الراديو" at the bar's size
     * @param nameWidthDp the width of the station's name at the bar's size
     */
    fun choose(availableDp: Float, playing: Boolean, wordWidthDp: Float, nameWidthDp: Float): Fit {
        val nameW = CHROME + nameWidthDp
        val wordW = CHROME + wordWidthDp
        return when {
            playing && nameW <= availableDp -> Fit(nameW, "", station = true)
            wordW <= availableDp -> Fit(wordW, WORD, station = false)
            else -> Fit(GLYPH, WORD, station = false)
        }
    }
}
