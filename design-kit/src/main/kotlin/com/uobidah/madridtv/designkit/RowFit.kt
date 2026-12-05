package com.uobidah.madridtv.designkit

/**
 * One row of equal cards that fills the width it was given, exactly.
 *
 * [card] is the width every card gets, [gaps] are the spaces between them and has `columns - 1` entries, and
 * [total] is `card * columns + gaps.sum()`, which equals the width the row was fitted to by construction.
 * The remainder that integer division leaves over is spread one pixel at a time into the gaps, so the row ends
 * flush with the width it was given and no void is left at the edge.
 */
data class RowWidths(val card: Int, val gaps: List<Int>) {
    val columns: Int get() = gaps.size + 1
    val total: Int get() = card * columns + gaps.sum()
}

/**
 * Fits a row of equal cards to the width it is given.
 *
 * The defect this replaces is a card or panel sized at a fixed dp, or at a width derived from a constant stage
 * width, instead of from the width the row actually has. Every row the other lanes measured short was this shape:
 * the surah grid filled 78.8%, the reciters 76.9%, the details stats card was drawn 2235 inside a 2560 window. The
 * home's own three-column row already fills at three cards; what this gives it is one rule in one place and a floor,
 * so the same arithmetic cannot drift back into a second copy.
 *
 * Two rules, and they are rules rather than defaults because a screen that breaks them is the bug:
 *
 * 1. **A row fills.** `total == available`, always, for every column count and gap. If the arithmetic cannot
 *    fill it, the column count changes; the width never does.
 * 2. **A row never falls below its minimum.** When the ideal card width is under [minCard] the row gives up a
 *    column and recomputes, down to one column, which is the full width. It never returns a card narrower than
 *    the minimum and never returns a row that does not fill.
 *
 * Degrade order for a caller that cannot fit its content: fewer columns first, then a shorter label. Never a
 * void, and never a card under the minimum.
 */
object RowFit {

    /** The card width a row of [columns] cards would get at this width, before any minimum is applied. */
    fun cardWidth(available: Int, columns: Int, gap: Int): Int {
        require(available > 0) { "available must be positive, was $available" }
        require(columns >= 1) { "columns must be at least 1, was $columns" }
        require(gap >= 0) { "gap must not be negative, was $gap" }
        return if (columns == 1) available else (available - (columns - 1) * gap) / columns
    }

    /**
     * Fits [columns] cards into [available] with [gap] between them, keeping every card at least [minCard] wide
     * by dropping columns when it cannot. The returned row always fills [available] exactly.
     */
    fun fit(available: Int, columns: Int, gap: Int, minCard: Int = 0): RowWidths {
        require(available > 0) { "available must be positive, was $available" }
        require(columns >= 1) { "columns must be at least 1, was $columns" }
        require(gap >= 0) { "gap must not be negative, was $gap" }
        require(minCard >= 0) { "minCard must not be negative, was $minCard" }

        val floorWidth = maxOf(minCard, 1)
        var n = columns
        // give up a column until the row can hold its cards at the minimum width; one column always can,
        // because one column is the full width
        while (n > 1 && available - (n - 1) * gap < n * floorWidth) n--

        if (n == 1) return RowWidths(available, emptyList())

        val base = available - (n - 1) * gap
        val card = base / n
        var remainder = base - card * n          // always fewer than n, so the gaps can take all of it
        val gaps = ArrayList<Int>(n - 1)
        repeat(n - 1) {
            gaps += if (remainder > 0) {
                remainder--
                gap + 1
            } else {
                gap
            }
        }
        return RowWidths(card, gaps)
    }
}
