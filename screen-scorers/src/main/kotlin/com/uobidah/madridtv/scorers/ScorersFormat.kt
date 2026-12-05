package com.uobidah.madridtv.scorers

import java.util.Locale

/**
 * Every number that reaches the screen goes through here: Latin digits only, a fixed locale so an Arabic device never
 * prints Eastern-Arabic digits, and no figure that the published row does not carry.
 */
object ScorersFormat {

    private val EASTERN = charArrayOf('\u0660', '\u0661', '\u0662', '\u0663', '\u0664', '\u0665', '\u0666', '\u0667', '\u0668', '\u0669')

    /** The same text with every Eastern-Arabic digit turned into its Latin digit. */
    fun latinDigits(text: String): String {
        var out: StringBuilder? = null
        for (i in text.indices) {
            val at = EASTERN.indexOf(text[i])
            if (at < 0) continue
            if (out == null) out = StringBuilder(text)
            out.setCharAt(i, '0' + at)
        }
        return out?.toString() ?: text
    }

    /** Two decimals, Latin digits, US locale. Null when the row has no matches count to divide by. */
    fun perMatchText(player: ScPlayer): String? =
        player.perMatch?.let { latinDigits(String.format(Locale.US, "%.2f", it)) }

    /** "13 مباراة  ،  0.85" from the published matches count, or just the count, or nothing at all. */
    fun statsLine(player: ScPlayer): String? {
        val matches = player.matches ?: return null
        val per = perMatchText(player) ?: return "$matches ${ScorersText.MATCH_WORD}"
        return "$matches ${ScorersText.MATCH_WORD}  ،  $per"
    }

    /** "n ركلة جزاء", scorers tab only, only when the row carries a count above zero. */
    fun penaltyText(player: ScPlayer, tab: ScTab): String? {
        val penalties = player.penalties ?: return null
        if (tab != ScTab.SCORERS || penalties <= 0) return null
        return "$penalties ${ScorersText.PEN_WORD}"
    }

    /** The list depth line: "أفضل 15", the number of rows the file actually carries. */
    fun topLine(rows: Int): String = "${ScorersText.TOP_PREFIX} $rows"
}
