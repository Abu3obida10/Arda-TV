package com.uobidah.madridtv.datafeed

/**
 * Youm7 sports RSS. Headline and link only: the description field is cut away by the parser before any field is read,
 * because it carries junk markup and a "source: Youm7" tail.
 * Tested 2026-12-04 21:18 Cairo: HTTP 200, 20 items, newest 2 minutes old, titles clean Arabic.
 */
object Youm7Feed {
    const val SOURCE_ID = "youm7"
    const val DISPLAY_NAME_AR = "\u0627\u0644\u064A\u0648\u0645 \u0627\u0644\u0633\u0627\u0628\u0639"
    const val URL = "https://www.youm7.com/rss/SectionRss?SectionID=298"
    const val POLL_MS = 10L * 60_000L
    /** Kooora answered in 4 s on 2026-12-04. The host's fetch timeout for both RSS readers must be above 5 s; 10 s is recommended. */
    const val MIN_FETCH_TIMEOUT_MS = 5_000L
    const val RECOMMENDED_FETCH_TIMEOUT_MS = 10_000L
    val INFO = SourceInfo(SOURCE_ID, DISPLAY_NAME_AR, URL, "RSS offered by the publisher. Headline and link only; no article text is read or stored.")

    fun toTicker(h: List<Headline>): List<com.uobidah.madridtv.contracts.TickerItem> = build(h).items

    /** Same, with the items left out (video-tagged, no headline) and why. */
    fun build(h: List<Headline>): TickerBuild = Titles.fromHeadlines(SOURCE_ID, DISPLAY_NAME_AR, h)
}

object Youm7Parser {
    /** Headlines newest first, same rules as Kooora (no title, no https link or repeated link are dropped and counted). */
    fun parse(xml: String): Parsed<KoooraParser.Read> = KoooraParser.parse(xml, ::pubDate)

    private val MONTHS = mapOf(
        "\u064A\u0646\u0627\u064A\u0631" to 1, "\u0641\u0628\u0631\u0627\u064A\u0631" to 2, "\u0645\u0627\u0631\u0633" to 3,
        "\u0623\u0628\u0631\u064A\u0644" to 4, "\u0627\u0628\u0631\u064A\u0644" to 4, "\u0625\u0628\u0631\u064A\u0644" to 4,
        "\u0645\u0627\u064A\u0648" to 5, "\u064A\u0648\u0646\u064A\u0648" to 6, "\u064A\u0648\u0644\u064A\u0648" to 7,
        "\u0623\u063A\u0633\u0637\u0633" to 8, "\u0627\u063A\u0633\u0637\u0633" to 8, "\u0633\u0628\u062A\u0645\u0628\u0631" to 9,
        "\u0623\u0643\u062A\u0648\u0628\u0631" to 10, "\u0627\u0643\u062A\u0648\u0628\u0631" to 10,
        "\u0646\u0648\u0641\u0645\u0628\u0631" to 11, "\u062F\u064A\u0633\u0645\u0628\u0631" to 12,
    )
    private val RX = Regex("^(?:\\S+\\s*[\u060C,]\\s*)?(\\d{1,2})\\s+(\\S+)\\s+(\\d{4})\\s+(\\d{1,2}):(\\d{2})\\s*(\u0635|\u0645)$")

    private fun westernDigits(s: String) = buildString { for (c in s) append(when (c) { in '\u0660'..'\u0669' -> '0' + (c - '\u0660'); in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0'); else -> c }) }

    /**
     * Youm7 prints "الجمعة، 04 ديسمبر 2026 09:16 م": Arabic day name, Arabic month name, 12-hour clock, NO time zone.
     * ASSUMPTION: the time is Cairo local time. It is not stated by the feed. Evidence: on 2026-12-04 the newest item,
     * printed 09:16 م, described a match 15 minutes in that had kicked off at 19:00Z (21:00 Cairo). If this is ever wrong,
     * every Youm7 time is off by whole hours.
     * Cairo offset: +2, and +3 under Egypt's daylight saving: from the last Friday of April to the last Thursday of October, switching at midnight
     * (Law No. 24 of 2023). Checked 2026-12-04 against https://www.timeanddate.com/time/change/egypt (2026: forward Fri 24 Apr 00:00, back Fri 30 Oct 00:00)
     * and https://www.zawya.com/en/economy/north-africa/egypt-to-apply-daylight-saving-time-from-last-friday-of-april-to-october-346870 .
     * The rule is law-based, not read from the feed. The hour of the switch itself is not handled.
     * Returns null for any text that is not this shape; the row then has no time and is never dated by guess.
     */
    fun pubDate(raw: String): Long? {
        val m = RX.matchEntire(westernDigits(raw.trim())) ?: return null
        val mon = MONTHS[m.groupValues[2]] ?: return null
        val day = m.groupValues[1].toInt(); val year = m.groupValues[3].toInt()
        var h = m.groupValues[4].toInt(); val min = m.groupValues[5].toInt()
        if (h !in 1..12 || min > 59 || day !in 1..31) return null
        val pm = m.groupValues[6] == "\u0645"
        h = (h % 12) + if (pm) 12 else 0
        val localAsUtc = IsoTime.parse("%04d-%02d-%02dT%02d:%02d:00Z".format(year, mon, day, h, min)) ?: return null
        return localAsUtc - cairoOffsetHours(year, localAsUtc) * 3_600_000L
    }

    private fun weekday(ms: Long): Int = ((Math.floorDiv(ms, 86_400_000L) + 4) % 7).toInt().let { if (it < 0) it + 7 else it } // 0 = Sunday

    /** [localAsUtc] is the printed local time read as if it were UTC. */
    internal fun cairoOffsetHours(year: Int, localAsUtc: Long): Int {
        fun lastWeekday(month: Int, lastDay: Int, wd: Int): Long {
            var ms = IsoTime.parse("%04d-%02d-%02dT00:00:00Z".format(year, month, lastDay))!!
            while (weekday(ms) != wd) ms -= 86_400_000L
            return ms
        }
        val start = lastWeekday(4, 30, 5)                         // last Friday of April, 00:00
        val end = lastWeekday(10, 31, 4) + 86_400_000L            // the Friday after the last Thursday of October, 00:00
        return if (localAsUtc in start until end) 3 else 2
    }
}
