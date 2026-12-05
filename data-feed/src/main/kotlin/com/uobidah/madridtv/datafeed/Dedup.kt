package com.uobidah.madridtv.datafeed

/**
 * Cross-source duplicate rule for the strip. Exact rules first, then one conservative fuzzy rule (owner decision 2026-12-04 21:31, replacing "exact only"):
 * - FUZZY: two headline-feed rows (a link that is not t.me) of different sources, published at most [FUZZY_GAP_MS] apart, each with at least
 *   [FUZZY_MIN_TOKENS] content words, whose content-word sets overlap by at least [FUZZY_MIN_JACCARD] (Jaccard). Content words: normalised words of 3+ letters,
 *   a leading "ال" removed, stop words removed. Telegram rows never take part: their posts are templates (line-ups, kick-off notices) that share the
 *   names of a match with a headline without being the same story (measured: a Youm7 headline and a Telegram line-up post scored 0.50).
 *   Calibrated on one snapshot, 2026-12-04 21:30: Kooora, Youm7, Masrawy and Telegram, 3650 cross-source pairs. The two real duplicates scored 0.64 and 0.55;
 *   the best non-duplicate headline pair scored 0.31. One snapshot is not a distribution: see [MergeNote], every fuzzy merge is logged with both headlines.
 * The exact rules:
 * - same canonical link: same story, whatever the text (also inside one source);
 * - otherwise only rows of different sources, both with a publish time at most [MAX_GAP_MS] apart, and
 *   a normalised text that is equal (at least [MIN_EXACT_WORDS] words) or whole in the other as a word run (the shorter at least [MIN_CONTAINED_WORDS] words).
 * A row joins a group only when it matches every member. When in doubt both rows stay.
 */
object Dedup {
    const val MAX_GAP_MS = 6L * 3_600_000L
    const val MIN_EXACT_WORDS = 3
    const val MIN_CONTAINED_WORDS = 6
    // EVIDENCE: the 0.5 line sits between the best non-duplicate headline pair (0.31) and the true pairs (0.55, 0.64), one snapshot.
    const val FUZZY_MIN_JACCARD = 0.5
    // JUDGEMENT, not measured: the 4-token floor and the 3 h window below. They are my reasoned guards, untested on more data.
    const val FUZZY_MIN_TOKENS = 4
    const val FUZZY_GAP_MS = 3L * 3_600_000L
    private val STOP: Set<String> = words("في من على عن إلى الى مع بعد قبل أن إن ان هو هي كل ما لا الذي التي هذا هذه بين حتى ثم أو او قد كان بسبب خلال ضد").toSet()
    /** Source ids in this order win a tie between two rows that both have a link. Unlisted sources rank after. */
    val SOURCE_PRIORITY: List<String> = listOf(KoooraFeed.SOURCE_ID)

    /** Lowercase letters and digits only: no marks, tatweel, direction marks, emoji or punctuation; alef, ya and ta marbuta forms folded. */
    fun words(text: String): List<String> {
        val sb = StringBuilder(text.length)
        for (c in text) {
            when {
                c in '\u064B'..'\u065F' || c == '\u0670' || c == '\u0640' || c in '\u200B'..'\u200F' || c == '\uFE0F' -> {}
                c == '\u0623' || c == '\u0625' || c == '\u0622' || c == '\u0671' -> sb.append('\u0627')
                c == '\u0649' -> sb.append('\u064A')
                c == '\u0629' -> sb.append('\u0647')
                c in '\u0660'..'\u0669' -> sb.append('0' + (c - '\u0660'))
                c in '\u06F0'..'\u06F9' -> sb.append('0' + (c - '\u06F0'))
                Character.isLetterOrDigit(c) -> sb.append(c.lowercaseChar())
                else -> sb.append(' ')
            }
        }
        return sb.toString().split(' ').filter { it.isNotEmpty() }
    }

    /** Lowercase scheme and host, no fragment, no tracking parameters, no trailing slash. */
    fun canonLink(link: String?): String? {
        if (link == null) return null
        val noFrag = link.substringBefore('#').trim()
        val i = noFrag.indexOf("://"); if (i < 0) return null
        val rest = noFrag.substring(i + 3)
        val host = rest.substringBefore('/').lowercase()
        val after = if (rest.contains('/')) rest.substring(rest.indexOf('/')) else ""
        val path = after.substringBefore('?').trimEnd('/')
        val q = after.substringAfter('?', "").split('&').filter { it.isNotEmpty() && !it.startsWith("utm_") && !it.startsWith("fbclid=") && !it.startsWith("gclid=") }
        return noFrag.substring(0, i).lowercase() + "://" + host + path + if (q.isEmpty()) "" else "?" + q.joinToString("&")
    }

    private fun containsRun(big: List<String>, small: List<String>): Boolean {
        if (small.isEmpty() || small.size > big.size) return false
        for (s in 0..big.size - small.size) { var k = 0; while (k < small.size && big[s + k] == small[k]) k++; if (k == small.size) return true }
        return false
    }

    internal class Cand(val row: StoredNewsRow, val words: List<String>, val link: String?) {
        val tokens: Set<String> by lazy { words.map { if (it.startsWith("\u0627\u0644") && it.length > 4) it.substring(2) else it }.filter { it.length >= 3 && it !in STOP }.toSet() }
    }

    enum class Kind { LINK, EXACT, CONTAINED, FUZZY }
    /** One fold of a row into another. [score] is the Jaccard overlap for FUZZY, null for the exact kinds. For auditing every merge. */
    data class MergeNote(val kind: Kind, val keptText: String, val keptSource: String, val foldedText: String, val foldedSource: String, val score: Double?)

    private fun isTelegram(c: Cand) = c.link?.startsWith("https://t.me/") == true || c.link?.startsWith("http://t.me/") == true

    private fun kind(a: Cand, b: Cand): Pair<Kind, Double?>? {
        if (a.link != null && a.link == b.link) return Kind.LINK to null
        if (a.row.sourceId == b.row.sourceId) return null
        val pa = a.row.publishedAtMs; val pb = b.row.publishedAtMs
        if (pa == null || pb == null) return null
        val gap = Math.abs(pa - pb)
        val x = a.words; val y = b.words
        if (gap <= MAX_GAP_MS) {
            if (x == y) return if (x.size >= MIN_EXACT_WORDS) Kind.EXACT to null else null
            val (small, big) = if (x.size <= y.size) x to y else y to x
            if (small.size >= MIN_CONTAINED_WORDS && containsRun(big, small)) return Kind.CONTAINED to null
        }
        if (gap <= FUZZY_GAP_MS && a.link != null && b.link != null && !isTelegram(a) && !isTelegram(b) &&
            a.tokens.size >= FUZZY_MIN_TOKENS && b.tokens.size >= FUZZY_MIN_TOKENS) {
            val inter = a.tokens.count { it in b.tokens }; val union = a.tokens.size + b.tokens.size - inter
            val j = inter.toDouble() / union
            if (j >= FUZZY_MIN_JACCARD) return Kind.FUZZY to j
        }
        return null
    }

    private fun same(a: Cand, b: Cand): Boolean = kind(a, b) != null

    /** The row to show, and the sources of the rows folded into it. [row].publishedAtMs is the earliest of the group. */
    class Merged(val row: StoredNewsRow, val alsoFrom: List<String>, val notes: List<MergeNote> = emptyList())

    private fun rank(c: Cand): Int = if (c.link == null) Int.MAX_VALUE else SOURCE_PRIORITY.indexOf(c.row.sourceId).let { if (it < 0) SOURCE_PRIORITY.size else it }

    /** [rows] in any order; the result keeps the order of each group's first member. */
    fun merge(rows: List<StoredNewsRow>): List<Merged> {
        val groups = ArrayList<MutableList<Cand>>()
        for (r in rows) {
            val c = Cand(r, words(r.text), canonLink(r.link))
            val g = groups.firstOrNull { grp -> grp.all { same(c, it) } }
            if (g != null) g.add(c) else groups.add(mutableListOf(c))
        }
        return groups.map { g ->
            val win = g.sortedWith(compareBy<Cand> { rank(it) }.thenBy { it.row.publishedAtMs ?: it.row.firstSeenMs }).first()
            val earliest = g.mapNotNull { it.row.publishedAtMs }.minOrNull()
            val also = g.filter { it !== win && it.row.sourceId != win.row.sourceId }.map { it.row.source ?: it.row.sourceId }.distinct()
            val notes = g.filter { it !== win }.mapNotNull { o -> kind(win, o)?.let { (k, sc) -> MergeNote(k, win.row.text, win.row.source ?: win.row.sourceId, o.row.text, o.row.source ?: o.row.sourceId, sc) } }
            Merged(win.row.copy(publishedAtMs = earliest ?: win.row.publishedAtMs), also, notes)
        }
    }
}
