package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.TickerItem

/**
 * One headline from a publisher feed: title and a link back to the article, nothing of the article body.
 * [category] and [author] are the feed's own labels and stay null when the feed gives none.
 */
data class Headline(val title: String, val link: String, val publishedAtMs: Long?, val category: List<String>, val author: String?)

/** What the settings sources list shows for a text source. */
data class SourceInfo(val sourceId: String, val displayNameAr: String, val feedUrl: String, val note: String)

object KoooraFeed {
    const val SOURCE_ID = "kooora"
    const val DISPLAY_NAME_AR = "\u0643\u0648\u0648\u0648\u0631\u0629"
    const val URL = "https://feeds.footballco.com/kooora/feed/6p5bsxot7te8yick"
    const val POLL_MS = 10L * 60_000L
    val INFO = SourceInfo(SOURCE_ID, DISPLAY_NAME_AR, URL, "RSS offered by the publisher. Headline and link only; no article text is read or stored.")

    /** Headlines as strip rows: the title as printed, the publisher name as source. */
    fun toTicker(h: List<Headline>): List<TickerItem> = build(h).items

    /** Same, with the items left out (video-tagged, no headline) and why. */
    fun build(h: List<Headline>): TickerBuild = Titles.fromHeadlines(SOURCE_ID, DISPLAY_NAME_AR, h)
}

object KoooraParser {
    private val ITEM = Regex("<item(?:\\s[^>]*)?>(.*?)</item>", RegexOption.DOT_MATCHES_ALL)
    // Body fields are cut away before any field is read, so they can never reach a row.
    private val BODY = Regex("<(content:encoded|description)(?:\\s[^>]*)?>.*?</\\1>", RegexOption.DOT_MATCHES_ALL)
    private val TAG = Regex("<(title|link|pubDate|dc:creator|category)(?:\\s[^>]*)?>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
    private val CDATA = Regex("^\\s*<!\\[CDATA\\[(.*?)]]>\\s*$", RegexOption.DOT_MATCHES_ALL)
    private val NUM_ENT = Regex("&#(x[0-9a-fA-F]+|[0-9]+);")
    private val DATE = Regex("^(?:[A-Za-z]{3},\\s*)?(\\d{1,2})\\s+([A-Za-z]{3})\\s+(\\d{4})\\s+(\\d{2}):(\\d{2})(?::(\\d{2}))?\\s*(Z|GMT|UT|UTC|[+-]\\d{4})?$")
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    private fun text(raw: String): String {
        val c = CDATA.matchEntire(raw)
        if (c != null) return c.groupValues[1].trim()
        val named = mapOf("&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&apos;" to "'")
        var s = raw
        s = NUM_ENT.replace(s) { m ->
            val v = m.groupValues[1]
            val cp = if (v.startsWith("x")) v.substring(1).toIntOrNull(16) else v.toIntOrNull()
            if (cp != null && cp in 1..0x10FFFF) String(Character.toChars(cp)) else m.value
        }
        s = named.entries.fold(s) { a, e -> a.replace(e.key, e.value) }
        return s.trim()
    }

    /** RFC 822 date as RSS prints it, to epoch ms. null when it is not one. */
    fun pubDate(s: String): Long? {
        val m = DATE.matchEntire(s.trim()) ?: return null
        val mon = MONTHS.indexOfFirst { it.equals(m.groupValues[2], true) } + 1
        if (mon == 0) return null
        val iso = "%04d-%02d-%02dT%02d:%02d:%02dZ".format(m.groupValues[3].toInt(), mon, m.groupValues[1].toInt(), m.groupValues[4].toInt(), m.groupValues[5].toInt(), m.groupValues[6].ifEmpty { "0" }.toInt())
        val base = IsoTime.parse(iso) ?: return null
        val z = m.groupValues[7]
        val off = if (z.length == 5) (if (z[0] == '-') -1 else 1) * (z.substring(1, 3).toInt() * 60 + z.substring(3, 5).toInt()) else 0
        return base - off * 60_000L
    }

    class Read(val headlines: List<Headline>, val rejected: Int)

    /** Items with no title, no https link, or a repeated link are dropped and counted. Newest first. A document with no item at all is not a feed. */
    fun parse(xml: String, dateParser: (String) -> Long? = ::pubDate): Parsed<Read> {
        val issues = ArrayList<ParseIssue>()
        if (!xml.contains("<rss") && !xml.contains("<channel")) { issues.add(ParseIssue("$", "not an RSS document")); return Parsed(null, issues) }
        val items = ITEM.findAll(xml).toList()
        if (items.isEmpty()) { issues.add(ParseIssue("$", "no items")); return Parsed(null, issues) }
        val seen = HashSet<String>()
        var rejected = 0
        val rows = ArrayList<Headline>()
        for ((i, it) in items.withIndex()) {
            val body = BODY.replace(it.groupValues[1], "")
            var title: String? = null; var link: String? = null; var date: Long? = null; var author: String? = null
            val cats = ArrayList<String>()
            for (t in TAG.findAll(body)) {
                val v = text(t.groupValues[2])
                when (t.groupValues[1]) {
                    "title" -> if (title == null) title = v
                    "link" -> if (link == null) link = v
                    "pubDate" -> if (date == null) date = dateParser(v)
                    "dc:creator" -> if (author == null && v.isNotEmpty()) author = v
                    "category" -> if (v.isNotEmpty()) cats.add(v)
                }
            }
            val l = link
            if (title.isNullOrEmpty() || l == null || !l.startsWith("https://") || !seen.add(l)) { rejected++; issues.add(ParseIssue("$.item[$i]", "row dropped: no title, no https link, or repeated link")); continue }
            rows.add(Headline(title, l, date, cats, author))
        }
        val sorted = rows.withIndex().sortedWith(compareByDescending<IndexedValue<Headline>> { it.value.publishedAtMs ?: Long.MIN_VALUE }.thenBy { it.index }).map { it.value }
        return Parsed(Read(sorted, rejected), issues)
    }
}
