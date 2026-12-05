package com.uobidah.madridtv.datafeed

/**
 * Masrawy sports RSS (the "رياضة" feed that Masrawy's own RSS page advertises). Headline and link only.
 * Tested 2026-12-04 21:30 Cairo: HTTP 200, 10 items, newest minutes old, titles clean Arabic.
 */
object MasrawyFeed {
    const val SOURCE_ID = "masrawy"
    const val DISPLAY_NAME_AR = "\u0645\u0635\u0631\u0627\u0648\u064A"
    const val URL = "https://www.masrawy.com/rss/feed/27/%D8%B1%D9%8A%D8%A7%D8%B6%D8%A9"
    /** The feed holds 10 items, about 70 minutes of evening news, so a 10 minute poll cannot lose an item. */
    const val POLL_MS = 10L * 60_000L
    fun toTicker(h: List<Headline>): List<com.uobidah.madridtv.contracts.TickerItem> = build(h).items

    /** Ticker items with the items left out (video-tagged, no headline) and why. */
    fun build(h: List<Headline>): TickerBuild = Titles.fromHeadlines(SOURCE_ID, DISPLAY_NAME_AR, h)

    val INFO = SourceInfo(SOURCE_ID, DISPLAY_NAME_AR, URL, "RSS offered by the publisher. Headline and link only; no article text is read or stored.")
}

object MasrawyParser {
    fun parse(xml: String): Parsed<KoooraParser.Read> = KoooraParser.parse(xml.removePrefix("\uFEFF"), ::pubDate)

    private val RX = Regex("^(\\d{1,2})/(\\d{1,2})/(\\d{4}) (\\d{1,2}):(\\d{2})(?::(\\d{2}))? (AM|PM)$")

    /**
     * Masrawy prints "12/4/2026 9:03:58 PM": month/day/year, 12-hour clock, NO time zone.
     * ASSUMPTION: Cairo local time (shared Cairo rules with Youm7). Evidence on 2026-12-04: the newest items were printed 9:03 PM while the
     * Cairo clock read about 9:30 PM; read as UTC they would lie in the future (23:03 Cairo). Not stated by the feed.
     * Month/day order is read as US style because every date sampled had a day above 12 only in the second field (12/4 on 4 December).
     * Returns null for any other shape; the row then has no time and is never dated by guess.
     */
    fun pubDate(raw: String): Long? {
        val m = RX.matchEntire(raw.trim()) ?: return null
        val mon = m.groupValues[1].toInt(); val day = m.groupValues[2].toInt(); val year = m.groupValues[3].toInt()
        var h = m.groupValues[4].toInt(); val min = m.groupValues[5].toInt(); val sec = m.groupValues[6].ifEmpty { "0" }.toInt()
        if (mon !in 1..12 || day !in 1..31 || h !in 1..12 || min > 59 || sec > 59) return null
        h = (h % 12) + if (m.groupValues[7] == "PM") 12 else 0
        val local = IsoTime.parse("%04d-%02d-%02dT%02d:%02d:%02dZ".format(year, mon, day, h, min, sec)) ?: return null
        return local - Youm7Parser.cairoOffsetHours(year, local) * 3_600_000L
    }
}
