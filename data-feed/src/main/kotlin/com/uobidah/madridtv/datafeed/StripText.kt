package com.uobidah.madridtv.datafeed

/** The host's own text measurement (Paint.measureText with the real font and size). Width in pixels. */
fun interface TextMeasure { fun widthPx(text: String): Float }

/** [text] is the headline as it is drawn. [truncated]: words were left out and a single ellipsis ends it. [overflow]: even the first word does not fit; the host must scale or scroll it, never clip it. */
data class Fit(val text: String, val truncated: Boolean, val overflow: Boolean)

/**
 * What the strip draws, from a row's text. Display text is a cleaned copy; the stored row and the dedup key stay as the feed printed them.
 * Nothing here prints the source: the strip row carries no source label (owner rule).
 */
object StripText {
    const val ELLIPSIS = "\u2026"
    /** An urgent badge lasts this long after the post. */
    const val URGENT_MS = 30L * 60_000L
    const val SENTENCE_MIN_WORDS = 4
    private const val URGENT_WORD = "\u0639\u0627\u062C\u0644"

    private val URL = Regex("(?:https?://|www\\.|t\\.me/)\\S+", RegexOption.IGNORE_CASE)
    private val HASHTAG = Regex("#([\\p{L}\\p{N}_]+)")
    private val LONE_MARK = Regex("(?<=\\s|^)[\\u064B-\\u065F\\u0670]+")
    private val SPACES = Regex("[ \\t\\u00A0]+")
    private val TRAIL = "\"'()[]{}.,;:!?-\u2013\u2014|/\u060C\u061B\u061F\u2026 "

    private fun arabicBlock(cp: Int) = cp in 0x0600..0x06FF || cp in 0x0750..0x077F || cp in 0xFB50..0xFDFF || cp in 0xFE70..0xFEFF

    private fun isPictograph(cp: Int): Boolean {
        if (cp == 0xFE0F || cp == 0x200D || cp == 0x20E3) return true
        if (cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp in 0x2300..0x23FF) return true
        if (arabicBlock(cp)) return false
        val t = Character.getType(cp)
        return t == Character.OTHER_SYMBOL.toInt() || t == Character.MODIFIER_SYMBOL.toInt() && cp > 0x7F
    }

    private fun isFormat(cp: Int) = cp == 0x0640 || cp in 0x200B..0x200F || cp in 0x202A..0x202E || cp in 0x2066..0x2069 || cp == 0xFEFF

    /** One line: URLs, emoji, direction marks removed, hashtag signs dropped (their words stay), spaces collapsed. Line breaks are the caller's business. */
    private fun cleanLine(line: String): String {
        val noUrl = URL.replace(line, " ")
        val sb = StringBuilder(noUrl.length)
        var i = 0
        while (i < noUrl.length) {
            val cp = noUrl.codePointAt(i); i += Character.charCount(cp)
            if (isFormat(cp)) continue
            if (isPictograph(cp)) { sb.append(' '); continue }
            sb.appendCodePoint(cp)
        }
        val tagged = HASHTAG.replace(sb.toString()) { it.groupValues[1].replace('_', ' ') }.replace("#", " ")
        return SPACES.replace(LONE_MARK.replace(tagged, " "), " ").trim().trimStart('\u2022', '\u00B7', '|', '-', '\u2013', '\u2014', ':', '&', '.', '\u060C', ' ')
    }

    private fun hasWord(s: String) = s.any { Character.isLetterOrDigit(it) }
    private fun onlyHashtags(rawLine: String): Boolean = !hasWord(HASHTAG.replace(URL.replace(rawLine, " "), " ").filter { !isPictographChar(it) })
    private fun isPictographChar(c: Char) = !Character.isSurrogate(c) && isPictograph(c.code)

    /** Removes a leading عاجل word (with its separators). Returns the rest, or null when the line does not start with it. */
    private fun stripUrgent(line: String): String? {
        if (!line.startsWith(URGENT_WORD)) return null
        val rest = line.substring(URGENT_WORD.length)
        if (rest.isNotEmpty() && Character.isLetterOrDigit(rest[0])) return null // a longer word, not the badge word
        return rest.trimStart(' ', ':', '&', '\u060C', '-', '\u2013', '\u2014', '|', '.', '!')
    }

    /** A row's display text. [urgentWord] says the publisher's own wording had the badge word; it is removed from [text]. */
    class Headline(val text: String, val urgentWord: Boolean, val lineWasCut: Boolean)

    private fun cutSentence(line: String): String {
        val words = line.split(' ')
        var seen = 0
        for ((idx, w) in words.withIndex()) {
            seen++
            if (seen >= SENTENCE_MIN_WORDS && idx < words.size - 1) {
                val last = w.lastOrNull()
                val single = (last == '.' || last == '!' || last == '\u061F' || last == '?') && !(w.length >= 2 && w[w.length - 2] == last)
                if (single) return words.take(idx + 1).joinToString(" ")
            }
        }
        return line
    }

    /**
     * The first meaningful line of a post: leading lines that hold only hashtags, emoji, links or the badge word are skipped,
     * then the line is cleaned. null when no letter or digit is left anywhere (emoji only, link only, empty).
     * The first sentence is taken by [headlineSentence] when the line is too long to fit.
     */
    fun headline(raw: String): Headline? {
        var urgent = false
        for (rawLine in raw.split('\n', '\r')) {
            var line = cleanLine(rawLine)
            if (line.isEmpty()) continue
            if (onlyHashtags(rawLine) && stripUrgent(line) == null) continue
            val rest = stripUrgent(line)
            if (rest != null) { urgent = true; line = rest }
            if (!hasWord(line)) continue
            return Headline(line, urgent, false)
        }
        // A text made only of hashtag words still has words: keep the first such line rather than draw nothing.
        for (rawLine in raw.split('\n', '\r')) {
            var line = cleanLine(rawLine)
            stripUrgent(line)?.let { line = it }
            if (hasWord(line)) return Headline(line, urgent || cleanLine(rawLine).let { stripUrgent(it) != null }, false)
        }
        return null
    }

    /**
     * For Telegram posts: the first line that holds at least [minWords] words once cleaned, so a post that opens with a tag line ("رسميا", a source name,
     * a hashtag row) is shown by its news sentence and not by the tag. The urgent flag is kept when any line before it carried the publisher's word.
     * null when no line is a sentence of that length.
     */
    fun newsLine(raw: String, minWords: Int): Headline? {
        var urgent = false
        for (rawLine in raw.split('\n', '\r')) {
            var line = cleanLine(rawLine)
            if (line.isEmpty()) continue
            val rest = stripUrgent(line)
            if (rest != null) { urgent = true; line = rest }
            if (!hasWord(line)) continue
            if (line.trim().split(Regex("\\s+")).count { w -> w.any { it.isLetter() } } >= minWords) return Headline(line, urgent, false)
        }
        return null
    }

    /** The first sentence of [line] (a single ".", "!" or question mark after at least four words; ".." is not an end). */
    fun headlineSentence(line: String): String = cutSentence(line).trimEnd('.')

    /**
     * Longest run of whole words that fits [maxWidthPx] with one ellipsis. Never cuts inside a word. If the first word alone
     * does not fit, it is returned with [Fit.overflow] true and nothing is clipped.
     */
    fun fit(text: String, maxWidthPx: Float, measure: TextMeasure): Fit {
        if (text.isEmpty() || measure.widthPx(text) <= maxWidthPx) return Fit(text, false, false)
        val words = text.split(' ').filter { it.isNotEmpty() }
        fun cand(k: Int) = words.take(k).joinToString(" ").trimEnd { it in TRAIL } + ELLIPSIS
        var lo = 1; var hi = words.size - 1; var best = 0
        while (lo <= hi) { val mid = (lo + hi) / 2; if (measure.widthPx(cand(mid)) <= maxWidthPx) { best = mid; lo = mid + 1 } else hi = mid - 1 }
        if (best > 0) return Fit(cand(best), true, false)
        return Fit(if (words.size > 1) cand(1) else text, words.size > 1, true)
    }
}

/** A line the marquee draws. [source] and [alsoFrom] are for the sources page only: the strip row does not print them. */
data class MarqueeLine(val text: String, val urgent: Boolean, val link: String?, val publishedAtMs: Long?, val source: String?, val alsoFrom: List<String>, val overflow: Boolean)

sealed interface MarqueeView {
    object Hidden : MarqueeView
    /**
     * @param lines newest first, at most the row cap.
     * @param totalWidthPx measured width of one full pass: every line plus the gap between lines.
     * @param droppedForText rows left out because no letter or digit remained after cleaning (emoji only, link only, empty). Counted, not drawn.
     * @param capped rows that were left out only because of the row cap.
     */
    data class Lines(val lines: List<MarqueeLine>, val totalWidthPx: Float, val droppedForText: Int, val capped: Int, val stale: Boolean, val lastRefreshAgeMs: Long?, val newestRowAgeMs: Long) : MarqueeView
}

/** Agreement for the text the strip (and other screens) write themselves. Western digits. */
object ArabicText {
    /** Forms of a counted noun: [one] singular, [two] the dual (oblique), [dualNominative], [few] plural for 3 to 10, [many] singular accusative for 11 to 99. */
    class Noun(val one: String, val two: String, val dualNominative: String, val few: String, val many: String)
    val MINUTE = Noun("\u062F\u0642\u064A\u0642\u0629", "\u062F\u0642\u064A\u0642\u062A\u064A\u0646", "\u062F\u0642\u064A\u0642\u062A\u0627\u0646", "\u062F\u0642\u0627\u0626\u0642", "\u062F\u0642\u064A\u0642\u0629")
    val HOUR = Noun("\u0633\u0627\u0639\u0629", "\u0633\u0627\u0639\u062A\u064A\u0646", "\u0633\u0627\u0639\u062A\u0627\u0646", "\u0633\u0627\u0639\u0627\u062A", "\u0633\u0627\u0639\u0629")
    val DAY = Noun("\u064A\u0648\u0645", "\u064A\u0648\u0645\u064A\u0646", "\u064A\u0648\u0645\u0627\u0646", "\u0623\u064A\u0627\u0645", "\u064A\u0648\u0645\u0627")
    val ROW = Noun("\u0635\u0641", "\u0635\u0641\u064A\u0646", "\u0635\u0641\u0627\u0646", "\u0635\u0641\u0648\u0641", "\u0635\u0641\u0627")
    val ITEM = Noun("\u062E\u0628\u0631", "\u062E\u0628\u0631\u064A\u0646", "\u062E\u0628\u0631\u0627\u0646", "\u0623\u062E\u0628\u0627\u0631", "\u062E\u0628\u0631\u0627")

    /**
     * The counted noun for [n], never definite ("128 صفا", not "128 الصفوف"). 1 and 2: the noun alone (singular, dual), no digit.
     * 0 and 3 to 10 (by the last two digits): digits and plural. 11 to 99: digits and singular accusative.
     * Round hundreds and 101, 102 take the singular. [dualNominative] picks "صفان" over "صفين".
     */
    fun count(n: Int, noun: Noun, dualNominative: Boolean = false): String {
        require(n >= 0)
        val r = n % 100
        return when {
            n == 1 -> noun.one
            n == 2 -> if (dualNominative) noun.dualNominative else noun.two
            n == 0 || r in 3..10 -> "$n ${noun.few}"
            r in 11..99 -> "$n ${noun.many}"
            r == 0 || r == 1 || r == 2 -> "$n ${noun.one}" // hundreds, 101, 102: singular
            else -> "$n ${noun.few}"
        }
    }

    /** "الآن" under one minute (seconds are never written), then minutes, hours, days. */
    fun ago(ageMs: Long): String {
        if (ageMs < 60_000L) return "\u0627\u0644\u0622\u0646"
        val min = ageMs / 60_000L
        return "\u0642\u0628\u0644 " + when {
            min < 60 -> count(min.toInt(), MINUTE)
            min < 24 * 60 -> count((min / 60).toInt(), HOUR)
            else -> count((min / (24 * 60)).toInt(), DAY)
        }
    }

    /** The note the strip shows when it has not been refreshed in time. */
    fun staleNote(ageMs: Long): String = "\u0622\u062E\u0631 \u062A\u062D\u062F\u064A\u062B " + ago(ageMs)
}
