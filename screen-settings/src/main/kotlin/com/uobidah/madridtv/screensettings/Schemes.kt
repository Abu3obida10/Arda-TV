package com.uobidah.madridtv.screensettings

import com.uobidah.madridtv.designkit.ArdaTheme
import com.uobidah.madridtv.designkit.Themes

/**
 * The screen's palette, read straight out of the design kit's theme tokens. No colour value lives in this module:
 * a theme fills the same named slots, so this screen never knows which one is on.
 */
class Scheme(val theme: ArdaTheme) {
    /** The kit theme behind this palette, so a test can name which one a stored id really reaches. */
    val themeId: String get() = theme.id
    private val s = theme.slots
    val bg: Int get() = s.bgDeep
    val bgRaise: Int get() = s.bgRaise
    val card: Int get() = s.card
    val cardStrong: Int get() = s.cardStrong
    val accent: Int get() = s.gold400
    val onAccent: Int get() = s.textOnGold
    val text: Int get() = s.textPrimary
    val muted: Int get() = s.textMuted
    val stroke: Int get() = s.stroke
    val line: Int get() = s.accent700
}

object Schemes {
    /** Stored ids stay as the settings keys have always written them; each maps to a kit theme. */
    private fun themeFor(id: String): ArdaTheme = when (id) {
        "emerald_gold" -> Themes.EMERALD_GOLD
        "navy_gold" -> Themes.NAVY_GOLD_PATTERN
        "teal_mint" -> Themes.TEAL_MINT
        "day" -> Themes.DAY
        "silver_grey" -> Themes.SILVER_GREY
        else -> Themes.ROYAL
    }

    fun of(id: String): Scheme = Scheme(themeFor(id))

    /** The kit theme a stored id reaches. The colour row draws one thumbnail per value from this, so a thumbnail
     *  can never show a theme that pressing the value does not actually select. */
    fun themeOf(id: String): ArdaTheme = themeFor(id)
}

/** Font scale for labels and descriptions. Nothing goes below the kit floor. */
object FontScale {
    fun of(id: String): Float = when (id) { "small" -> 0.9f; "large" -> 1.2f; else -> 1f }
}
