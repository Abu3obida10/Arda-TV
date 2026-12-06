package com.uobidah.madridtv.screensearch

import com.uobidah.madridtv.contracts.MatchCard

/** The four kinds, as tabs. The first tab searches all of them at once. */
enum class SearchTab { ALL, MATCHES, CHANNELS, APPS, SETTINGS }

/** Where the remote is. Only one of these holds focus, and every one of them is drawn. */
enum class SearchZone { BAR, CHIPS, RESULTS, KEYS }

/** A state the screen must say out loud, in one sentence, instead of drawing something it does not have. */
enum class SearchNotice { MATCHES_UNAVAILABLE }

/** What pressing the centre key did, when it did something the host must carry out. */
sealed interface SearchAction {
    data class OpenMatch(val card: MatchCard) : SearchAction
    data class OpenApp(val app: SearchApp) : SearchAction
    data class OpenSetting(val key: String) : SearchAction
    object Exit : SearchAction
}

/** One reducer step: the new state and, when the press left this screen, what the host has to do. */
data class SearchStep(val state: SearchState, val action: SearchAction? = null)

/**
 * Everything the screen remembers. Pure data: the view draws it and the controller changes it, and neither of them
 * keeps a second copy of anything. Indices are positions in the lists the state already holds, so a list that shrinks
 * can never leave the focus on a row that is not there.
 */
data class SearchState(
    val tab: SearchTab = SearchTab.ALL,
    val query: String = "",
    /** Set when he opened a channel: the results are then that channel's matches. Cleared by Back. */
    val channel: String? = null,
    val zone: SearchZone = SearchZone.RESULTS,
    val barIndex: Int = 0,
    val chipIndex: Int = 0,
    val resultIndex: Int = 0,
    val keyRow: Int = 1,
    val keyCol: Int = 0,
    val keyboard: Boolean = false,
    val results: List<SearchResult> = emptyList(),
    val chips: List<String> = emptyList(),
    val recents: List<String> = emptyList(),
    val loading: Boolean = true,
    val notice: SearchNotice? = null
) {
    /** The bar holds the five tabs and, last, the way out. */
    val barCount: Int get() = SearchTab.values().size + 1
    val backIndex: Int get() = SearchTab.values().size

    /** The chip row holds the query chips and, last, the key that opens the keyboard. */
    val chipCount: Int get() = chips.size + 1
    val typeChipIndex: Int get() = chips.size

    val focused: SearchResult? get() = results.getOrNull(resultIndex)

    val barTab: SearchTab? get() = SearchTab.values().getOrNull(barIndex)
}

/**
 * The one place the screen's state changes. Every rule about where the remote can go and what a press does is here,
 * with no Android in it, so it is tested directly instead of through a rendered screen.
 */
object SearchController {

    fun initial(data: SearchData, nowMs: Long, recents: List<String> = emptyList(), initialQuery: String = ""): SearchState {
        val s = SearchState(query = initialQuery, recents = recents, loading = true)
        return refresh(s, data, nowMs).copy(loading = false)
    }

    /** New data from the host: the list is rebuilt around what he was already looking at, and the focus stays on a row. */
    fun bind(s: SearchState, data: SearchData, nowMs: Long): SearchState =
        refresh(s.copy(loading = false, notice = if (data.matchesMissing) SearchNotice.MATCHES_UNAVAILABLE else null), data, nowMs)

    fun setTab(s: SearchState, tab: SearchTab, data: SearchData, nowMs: Long): SearchState =
        refresh(s.copy(tab = tab, channel = null, zone = SearchZone.BAR, resultIndex = 0), data, nowMs)

    /** A query typed or chosen from a chip: the list narrows at once and the focus goes to the first answer. */
    fun setQuery(s: SearchState, query: String, data: SearchData, nowMs: Long): SearchState =
        refresh(s.copy(query = query, channel = null, resultIndex = 0, zone = if (s.keyboard) SearchZone.KEYS else SearchZone.RESULTS), data, nowMs)

    fun move(s: SearchState, dx: Int, dy: Int): SearchState {
        if (dx == 0 && dy == 0) return s
        // Rows are drawn right to left, so a step to the physical right is one index back and a step to the left is one
        // index on. This is the only place that direction is decided; the view never guesses it.
        val right = dx > 0
        val left = dx < 0
        return when (s.zone) {
            SearchZone.BAR -> when {
                right -> s.copy(barIndex = (s.barIndex - 1).coerceAtLeast(0))
                left -> s.copy(barIndex = (s.barIndex + 1).coerceAtMost(s.barCount - 1))
                dy > 0 -> s.copy(zone = SearchZone.CHIPS)
                else -> s
            }
            SearchZone.CHIPS -> when {
                right -> s.copy(chipIndex = (s.chipIndex - 1).coerceAtLeast(0))
                left -> s.copy(chipIndex = (s.chipIndex + 1).coerceAtMost(s.chipCount - 1))
                dy < 0 -> s.copy(zone = SearchZone.BAR)
                dy > 0 -> s.copy(zone = SearchZone.RESULTS)
                else -> s
            }
            SearchZone.RESULTS -> when {
                dy > 0 -> s.copy(resultIndex = (s.resultIndex + 1).coerceAtMost((s.results.size - 1).coerceAtLeast(0)))
                dy < 0 -> if (s.resultIndex == 0) s.copy(zone = SearchZone.CHIPS) else s.copy(resultIndex = s.resultIndex - 1)
                left && s.keyboard -> s.copy(zone = SearchZone.KEYS)
                else -> s
            }
            SearchZone.KEYS -> {
                val down = dy > 0
                val up = dy < 0
                when {
                    // The keyboard is drawn on the left, so a step to the right off its first column goes back to the answers.
                    right -> if (s.keyCol == 0) s.copy(zone = SearchZone.RESULTS) else s.copy(keyCol = s.keyCol - 1)
                    left -> s.copy(keyCol = (s.keyCol + 1).coerceAtMost(SearchKeyboard.rowLength(s.keyRow) - 1))
                    down -> row(s, (s.keyRow + 1).coerceAtMost(SearchKeyboard.rowCount - 1))
                    up -> if (s.keyRow == 0) s.copy(zone = SearchZone.CHIPS) else row(s, s.keyRow - 1)
                    else -> s
                }
            }
        }
    }

    /** Moves to [row] and keeps the column inside that row, which is shorter or longer than the one he came from. */
    private fun row(s: SearchState, row: Int): SearchState =
        s.copy(keyRow = row, keyCol = s.keyCol.coerceAtMost(SearchKeyboard.rowLength(row) - 1))

    fun select(s: SearchState, data: SearchData, nowMs: Long): SearchStep {
        return when (s.zone) {
        SearchZone.BAR -> when (val t = s.barTab) {
            null -> SearchStep(s, SearchAction.Exit)
            else -> SearchStep(setTab(s, t, data, nowMs))
        }
        SearchZone.CHIPS -> if (s.chipIndex >= s.typeChipIndex) {
            SearchStep(s.copy(keyboard = true, zone = SearchZone.KEYS, keyRow = 0, keyCol = 0))
        } else {
            val q = s.chips.getOrNull(s.chipIndex) ?: s.query
            SearchStep(remembered(setQuery(s.copy(zone = SearchZone.RESULTS), q, data, nowMs), q))
        }
        SearchZone.KEYS -> {
            val key = SearchKeyboard.keyAt(s.keyRow, s.keyCol) ?: return SearchStep(s)
            val typedQuery = SearchKeyboard.apply(s.query, key)
            if (SearchKeyboard.staysOpen(key)) {
                SearchStep(typed(s, typedQuery, data, nowMs))
            } else {
                SearchStep(doneTyping(s, typedQuery, data, nowMs))
            }
        }
        SearchZone.RESULTS -> when (val r = s.focused) {
            null -> SearchStep(s)
            is SearchResult.Match -> SearchStep(remembered(s, s.query), SearchAction.OpenMatch(r.card))
            is SearchResult.App -> SearchStep(s, SearchAction.OpenApp(r.app))
            is SearchResult.Setting -> SearchStep(s, SearchAction.OpenSetting(r.setting.key))
            // A channel has no screen of its own: opening it asks the question it answers, which is its matches. The tab
            // moves to matches because that is what is on screen now, and Back brings the channel list back.
            is SearchResult.Channel -> SearchStep(
                remembered(
                    refresh(s.copy(tab = SearchTab.MATCHES, channel = r.channel.name, query = r.channel.name, resultIndex = 0), data, nowMs),
                    r.channel.name
                )
            )
        }
        }
    }

    /**
     * One step back. Null means the screen is done and the host should leave it: the keyboard closes first, then a
     * channel filter, then the typed query, and only then the screen.
     */
    fun back(s: SearchState, data: SearchData, nowMs: Long): SearchStep? = when {
        s.keyboard -> SearchStep(s.copy(keyboard = false, zone = SearchZone.RESULTS))
        s.channel != null -> SearchStep(refresh(s.copy(channel = null, query = "", resultIndex = 0), data, nowMs))
        s.query.isNotEmpty() -> SearchStep(refresh(s.copy(query = "", resultIndex = 0), data, nowMs))
        else -> null
    }

    /** A letter pressed on the keyboard: the list narrows on every press, and the keyboard stays where it is. */
    fun typed(s: SearchState, query: String, data: SearchData, nowMs: Long): SearchState =
        refresh(s.copy(query = query, channel = null, resultIndex = 0), data, nowMs)

    /** The key that puts the keyboard away: the query stays, the focus goes back to the answers, and the search is remembered. */
    fun doneTyping(s: SearchState, query: String, data: SearchData, nowMs: Long): SearchState =
        remembered(refresh(s.copy(keyboard = false, zone = SearchZone.RESULTS, query = query, channel = null, resultIndex = 0), data, nowMs), query)

    /** Keeps the last few searches, most recent first, so the next visit starts from where he left off. */
    fun remembered(s: SearchState, query: String): SearchState {
        val q = query.trim()
        if (q.isEmpty()) return s
        val list = (listOf(q) + s.recents.filter { it != q }).take(RECENTS_MAX)
        return s.copy(recents = list)
    }

    const val RECENTS_MAX = 5

    /** Rebuilds the list and the chips from the data, then puts every index back inside its own list. */
    internal fun refresh(s: SearchState, data: SearchData, nowMs: Long): SearchState {
        val results = SearchEngine.results(s.query, s.tab, data, nowMs)
        val chips = (s.recents.take(3) + SearchEngine.suggestions(data)).distinct().take(6)
        return s.copy(
            results = results,
            chips = chips,
            resultIndex = s.resultIndex.coerceIn(0, (results.size - 1).coerceAtLeast(0)),
            chipIndex = s.chipIndex.coerceIn(0, chips.size.coerceAtLeast(0)),
            barIndex = s.barIndex.coerceIn(0, s.barCount - 1)
        )
    }
}
