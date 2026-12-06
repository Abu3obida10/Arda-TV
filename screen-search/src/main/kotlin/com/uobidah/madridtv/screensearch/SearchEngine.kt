package com.uobidah.madridtv.screensearch

import com.uobidah.madridtv.contracts.MatchCard

/**
 * What the search looks in and how the answers are ordered. Pure Kotlin: no Android, no network, no clock of its own
 * ([nowMs] comes in), so every rule below is a unit test.
 *
 * The four kinds are searched together on the first tab and one at a time on the others. A word of the query that is
 * nowhere in a thing means that thing is not a result: the list narrows as he types or picks, it never fills with
 * near-misses.
 */
object SearchEngine {

    /** How many answers a list may hold. The list scrolls; this only stops a one-letter query from building a thousand rows. */
    const val MAX_RESULTS = 120

    private fun kindRank(k: SearchKind): Int = when (k) {
        SearchKind.MATCH -> 0
        SearchKind.CHANNEL -> 1
        SearchKind.APP -> 2
        SearchKind.SETTING -> 3
    }

    private fun kindOf(r: SearchResult): SearchKind = when (r) {
        is SearchResult.Match -> SearchKind.MATCH
        is SearchResult.Channel -> SearchKind.CHANNEL
        is SearchResult.App -> SearchKind.APP
        is SearchResult.Setting -> SearchKind.SETTING
    }

    /** Every name a match can be found by, in the order the launcher's own data names it. */
    internal fun matchFields(card: MatchCard): List<String> = buildList {
        card.homeNameAr?.let { add(it) }
        card.awayNameAr?.let { add(it) }
        card.homeSlug?.let { add(it.replace('-', ' ')) }
        card.awaySlug?.let { add(it.replace('-', ' ')) }
        card.competitionAr?.let { add(it) }
        card.roundAr?.let { add(it) }
        for (p in card.pairs) {
            add(p.channel)
            p.commentator?.let { add(it) }
        }
    }

    private fun scoreOf(r: SearchResult, query: String): Int = when (r) {
        is SearchResult.Match -> SearchText.score(query, matchFields(r.card))
        is SearchResult.Channel -> SearchText.score(query, listOf(r.channel.name))
        is SearchResult.App -> SearchText.score(query, listOf(r.app.label))
        is SearchResult.Setting -> SearchText.score(query, listOf(r.setting.labelAr, r.setting.groupAr))
    }

    /** Upcoming first, then the nearest one that is over: a match he is looking for is nearly always the next one. */
    private fun kickoffRank(card: MatchCard, nowMs: Long): Long {
        val k = card.kickoffUtcMs
        return if (k >= nowMs) k - nowMs else (nowMs - k) + 1_000_000_000_000L
    }

    private fun all(data: SearchData): List<SearchResult> {
        val out = ArrayList<SearchResult>()
        for (card in data.matchCards) out += SearchResult.Match(card)
        for (ch in data.channels) out += SearchResult.Channel(ch)
        for (app in data.apps) out += SearchResult.App(app)
        for (s in data.settings) out += SearchResult.Setting(s)
        return out
    }

    private fun ofTab(tab: SearchTab, data: SearchData): List<SearchResult> = when (tab) {
        SearchTab.ALL -> all(data)
        SearchTab.MATCHES -> data.matchCards.map { SearchResult.Match(it) }
        SearchTab.CHANNELS -> data.channels.map { SearchResult.Channel(it) }
        SearchTab.APPS -> data.apps.map { SearchResult.App(it) }
        SearchTab.SETTINGS -> data.settings.map { SearchResult.Setting(it) }
    }

    /**
     * The answers to [query] on [tab]. An empty query is not a search: [suggested] answers it instead, so a screen that
     * opens with nothing typed shows the next matches rather than every row in the launcher.
     */
    fun results(query: String, tab: SearchTab, data: SearchData, nowMs: Long): List<SearchResult> {
        if (SearchText.fold(query).isEmpty()) return suggested(tab, data, nowMs)
        val scored = ArrayList<Pair<SearchResult, Int>>()
        for (r in ofTab(tab, data)) {
            val s = scoreOf(r, query)
            if (s > 0) scored += r to s
        }
        scored.sortWith(
            compareByDescending<Pair<SearchResult, Int>> { it.second }
                .thenBy { kindRank(kindOf(it.first)) }
                .thenBy { (r) -> when (r) { is SearchResult.Match -> kickoffRank(r.card, nowMs); else -> 0L } }
                .thenBy { it.first.title }
        )
        return scored.take(MAX_RESULTS).map { it.first }
    }

    /** What the tab shows before he types anything: the next matches, the channels that carry the most, his apps, the settings. */
    fun suggested(tab: SearchTab, data: SearchData, nowMs: Long, limit: Int = 8): List<SearchResult> {
        fun upcoming(cards: List<MatchCard>) = cards.filter { it.kickoffUtcMs >= nowMs }.sortedBy { it.kickoffUtcMs }
        return when (tab) {
            SearchTab.ALL -> {
                val fav = upcoming(data.matchCards.filter { c -> favourite(c, data.favourites) })
                val any = upcoming(data.matchCards)
                val cards = (if (fav.isNotEmpty()) fav else any).take(limit)
                if (cards.isNotEmpty()) cards.map { SearchResult.Match(it) }
                else data.channels.sortedByDescending { it.matchCount }.take(limit).map { SearchResult.Channel(it) }
            }
            SearchTab.MATCHES -> upcoming(data.matchCards).take(limit).map { SearchResult.Match(it) }
            SearchTab.CHANNELS -> data.channels.sortedWith(compareByDescending<SearchChannel> { it.matchCount }.thenBy { it.name })
                .take(limit).map { SearchResult.Channel(it) }
            SearchTab.APPS -> data.apps.sortedBy { SearchText.fold(it.label) }.take(limit).map { SearchResult.App(it) }
            SearchTab.SETTINGS -> data.settings.take(limit).map { SearchResult.Setting(it) }
        }
    }

    /** True when either side of [card] is a club the launcher follows. */
    fun favourite(card: MatchCard, slugs: Set<String>): Boolean =
        (card.homeSlug != null && card.homeSlug in slugs) || (card.awaySlug != null && card.awaySlug in slugs)

    /**
     * The words offered as chips above the results: his clubs first, because those are the searches he will make, then
     * the busiest channel. Recent queries are the state's business and come before these.
     */
    fun suggestions(data: SearchData): List<String> {
        val out = LinkedHashSet<String>()
        val names = HashMap<String, String>()
        for (c in data.matchCards.sortedBy { it.kickoffUtcMs }) {
            c.homeSlug?.let { s -> c.homeNameAr?.let { n -> names.putIfAbsent(s, n) } }
            c.awaySlug?.let { s -> c.awayNameAr?.let { n -> names.putIfAbsent(s, n) } }
        }
        for (slug in listOf("al-ahly", "real-madrid", "man-united")) {
            val n = names[slug] ?: continue
            if (data.favourites.isEmpty() || slug in data.favourites) out += n
        }
        if (out.isEmpty()) {
            for (c in data.matchCards.sortedBy { it.kickoffUtcMs }) {
                c.homeNameAr?.let { out += it }
                if (out.size >= 2) break
            }
        }
        data.channels.maxByOrNull { it.matchCount }?.let { out += it.name }
        return out.take(4).toList()
    }
}
