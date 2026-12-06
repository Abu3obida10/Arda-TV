package com.uobidah.madridlauncher.data

/**
 * Where the home ticker stands, kept outside the composable so a feed refresh
 * never rewinds it. The owner's rule: the data refreshes in the background and
 * the position carries on. If the headline on screen disappears from the fresh
 * list, the ticker moves on to the next one instead of jumping back to the
 * first.
 */
object TickerPosition {

    private var headline: String? = null
    private var index: Int = 0

    /** Index to show right after a refresh. */
    fun afterRefresh(fresh: List<String>): Int {
        if (fresh.isEmpty()) {
            index = 0
            headline = null
            return 0
        }
        val kept = headline?.let { fresh.indexOf(it) } ?: -1
        index = if (kept >= 0) kept else index.coerceAtLeast(0) % fresh.size
        headline = fresh[index]
        return index
    }

    /** Index to show after the rotation steps forward once. */
    fun next(fresh: List<String>): Int {
        if (fresh.isEmpty()) {
            index = 0
            headline = null
            return 0
        }
        index = (index.coerceAtLeast(0) + 1) % fresh.size
        headline = fresh[index]
        return index
    }

    /** Current index, clamped to a list that may have shrunk. */
    fun current(fresh: List<String>): Int = if (fresh.isEmpty()) 0 else index.coerceAtLeast(0) % fresh.size

    fun reset() {
        index = 0
        headline = null
    }
}
