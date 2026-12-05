package com.uobidah.madridtv.designkit

/**
 * The two-letter monogram a disc carries when there is no picture: the first letter of the first two words, with the
 * definite article skipped. "مشاري العفاسي" is م ع and never م ا; "عبد الباسط عبد الصمد" is ع ب. A one-word name takes
 * its first two letters.
 *
 * It lives here once on purpose. The details screen, the reciters tab and الابتهالات all need the same monogram, and
 * three copies of one idea become three conventions: one letter made five of the eight reciters on the first page the
 * same "م", and a disc that cannot tell two men apart is a disc with no information on it.
 */
object Initials {
    /** Harakat, tanween, shadda, sukun, the dagger alef, the Quranic annotation marks, and tatweel. */
    private val MARKS = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val SPACE = Regex("\\s+")

    fun of(name: String): String {
        val words = MARKS.replace(name, "").trim().split(SPACE).filter { it.isNotEmpty() }
        if (words.isEmpty()) return "؟"
        // A one-word name drops the article too: السنغال is س ن, never ا ل. Found on the club cards, where a disc reading
        // "ال" tells nobody anything.
        if (words.size == 1) return bare(words[0]).take(2)
        val second = bare(words[1])
        return "" + words[0][0] + (second.firstOrNull() ?: words[1][0])
    }

    /** The word without a leading "ال", so a family name is joined on its own first letter and not on the article. */
    private fun bare(w: String) = if (w.length > 2 && w.startsWith("ال")) w.substring(2) else w
}
