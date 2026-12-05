package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.TickerItem

/** Why an item has no title and is not published. */
enum class TitleDropReason { VIDEO, CREDIT_LINE, NO_HEADLINE }

/** One item kept out for want of a headline. [text] is the raw line, whole. Logged like the merge and strip drops. */
data class TitleDrop(val sourceId: String, val text: String, val reason: TitleDropReason)

/** Items left out of the last build or view, per producer and reason. The number to quote when someone asks why the strip is shorter. */
data class TitleDropCounts(val video: Int, val credit: Int, val noHeadline: Int) { val total: Int get() = video + credit + noHeadline }

sealed interface TitleResult {
    data class Title(val headline: StripText.Headline) : TitleResult
    data class Dropped(val reason: TitleDropReason) : TitleResult
}

/**
 * What a producer hands back. [items] are the ones to publish: [TickerItem.title] is set, or null when no headline could be named (the band skips those).
 * [drops] are items left out whole: a video-tagged line is never published. [untitled] lists the items kept with a null title, with the reason, so they can be audited.
 */
data class TickerBuild(val items: List<TickerItem>, val drops: List<TitleDrop>, val untitled: List<TitleDrop> = emptyList()) {
    fun counts(): TitleDropCounts = Titles.counts(drops + untitled)
}

/**
 * The one rule for what the band draws (owner and main, 2026-12-05): an item with no headline is not published, and a source name,
 * a credit or a role label is never a headline. An item whose line carries "\u0628\u0627\u0644\u0641\u064A\u062F\u064A\u0648" (with the video) is not published.
 * Every producer and the strip use this function, so there is one rule.
 */
object Titles {
    private val VIDEO = "\u0628\u0627\u0644\u0641\u064A\u062F\u064A\u0648"
    /** A line that ends with one of these words is a role label, not news (for example "Fabrizio Romano (journalist)"). Exact words only. */
    private val ROLE_WORDS = setOf("\u0635\u062D\u0641\u064A", "\u0635\u062D\u0641\u0649", "\u0635\u062D\u0641\u064A\u0629", "\u0645\u0631\u0627\u0633\u0644")

    private fun plain(s: String) = buildString { for (c in s) if (c != '\u0640' && c !in '\u064B'..'\u065F' && c != '\u0670' && !(c in '\u200B'..'\u200F')) append(c) }
    private fun letters(s: String) = plain(s).filter { it.isLetterOrDigit() }.lowercase()

    fun carriesVideoTag(raw: String): Boolean = plain(raw).contains(VIDEO)

    /**
     * The headline of [raw] for a row of [sourceId], or why there is none. [source] is the display name the feed gave
     * (channel title for Telegram, the publisher for the others); a line equal to it is a credit, not a headline.
     * Telegram posts use the first line of at least [StripFilter.MIN_WORDS] words ([StripText.newsLine]); the feeds' own titles use [StripText.headline].
     */
    fun of(sourceId: String, raw: String, source: String?): TitleResult {
        if (carriesVideoTag(raw)) return TitleResult.Dropped(TitleDropReason.VIDEO)
        val h = (if (sourceId == TELEGRAM_ID) StripText.newsLine(raw, StripFilter.MIN_WORDS) else StripText.headline(raw))
            ?: return TitleResult.Dropped(TitleDropReason.NO_HEADLINE)
        val t = plain(h.text).trim()
        if (source != null && letters(t) == letters(source)) return TitleResult.Dropped(TitleDropReason.CREDIT_LINE)
        val last = t.trimEnd(')', '(', ':', ' ', '\u2022', '-').split(' ').lastOrNull()?.trim('(', ')', '[', ']', ':', '\u2022')
        if (last != null && last in ROLE_WORDS) return TitleResult.Dropped(TitleDropReason.CREDIT_LINE)
        return TitleResult.Title(h)
    }

    fun counts(drops: List<TitleDrop>) = TitleDropCounts(drops.count { it.reason == TitleDropReason.VIDEO }, drops.count { it.reason == TitleDropReason.CREDIT_LINE }, drops.count { it.reason == TitleDropReason.NO_HEADLINE })

    /**
     * Builds ticker items from feed headlines: [TickerItem.title] is the feed's title, text is the same raw line.
     * A video-tagged line is left out and logged. A line with no headline in it keeps a null title and is logged in [TickerBuild.untitled].
     */
    fun fromHeadlines(sourceId: String, displayName: String, h: List<Headline>): TickerBuild {
        val items = ArrayList<TickerItem>(); val drops = ArrayList<TitleDrop>(); val untitled = ArrayList<TitleDrop>()
        for (x in h) when (val r = of(sourceId, x.title, displayName)) {
            is TitleResult.Title -> items.add(TickerItem(x.title, displayName, x.publishedAtMs, title = r.headline.text))
            is TitleResult.Dropped ->
                if (r.reason == TitleDropReason.VIDEO) drops.add(TitleDrop(sourceId, x.title, r.reason))
                else { untitled.add(TitleDrop(sourceId, x.title, r.reason)); items.add(TickerItem(x.title, displayName, x.publishedAtMs, title = null)) }
        }
        return TickerBuild(items, drops, untitled)
    }
}
