package com.uobidah.madridtv.designkit

/**
 * A window over a list of tiles in a band of a fixed width: how many tiles are drawn, how wide they are, and which run
 * of the list they are.
 *
 * Two rules, in this order.
 *
 * 1. **Nothing is drawn past the band's edge.** A tile whose bounds cross it is a clip, and a clip is the one defect
 *    that never ships. So the count drawn is the count that fits at the tile's floor, and no more.
 * 2. **Every tile stays reachable and legible.** A list longer than the window is not shrunk into slivers and not
 *    spilled over the edge: the window holds what fits at the floor and the rest of the list is reached by moving the
 *    window one tile at a time, so every app is a focus stop and every tile keeps its size.
 *
 * A list that fits is laid out to fill the band (the [RowFit] rule), capped at [ceiling] a tile; a list that does not
 * fit is laid out at the width the window holds, and scrolls.
 */
data class DockWindow(
    /** The width one tile gets, in the same units as the band. Never below the floor, never above the ceiling. */
    val tileW: Float,
    /** How many tiles are drawn at once. Equal to [count] unless the row scrolls. */
    val visible: Int,
    /** The lowest index drawn. The list runs right to left, so this index sits at the window's right end. */
    val first: Int,
    /** How many tiles the list has. */
    val count: Int
) {
    /** True when the list is longer than the window, so the row has to move to reach the rest of it. */
    val scrolls: Boolean get() = count > visible

    /** The highest index drawn: this index sits at the window's left end, beside the all-apps tile. */
    val last: Int get() = first + visible - 1

    fun holds(i: Int): Boolean = i >= first && i <= last

    /** The same window, moved by whole tiles so that [i] is inside it. Never moves past either end of the list. */
    fun reveal(i: Int): DockWindow {
        val f = when {
            i < first -> i
            i > last -> i - visible + 1
            else -> first
        }.coerceIn(0, (count - visible).coerceAtLeast(0))
        return if (f == first) this else copy(first = f)
    }

    companion object {
        /**
         * The window for [count] tiles in a [band] that also has to hold one tile of [allW], with [gap] after every
         * tile. [floor] is the narrowest a tile may be drawn and [ceiling] the widest.
         *
         * The band's width is spent as `allW + visible * (tileW + gap)`, which is what the row draws, so the count
         * that fits at the floor is `(band - allW) / (floor + gap)` - the trailing gap is part of every tile, which is
         * why the gap is in the divisor and not added to the numerator. The width the window gets is what is left
         * divided by that count. Both are floors, so the row can come out a fraction narrow and never a fraction wide.
         */
        fun fit(band: Float, allW: Float, gap: Float, floor: Float, ceiling: Float, count: Int): DockWindow {
            require(floor > 0f) { "floor must be positive, was $floor" }
            require(ceiling >= floor) { "ceiling $ceiling is under the floor $floor" }
            val room = band - allW
            val capacity = if (room <= 0f) 1 else (room / (floor + gap)).toInt().coerceAtLeast(1)
            val visible = count.coerceIn(0, capacity)
            val n = visible.coerceAtLeast(1)
            val fill = (room - n * gap) / n
            // The floor yields to the band, never the other way round. A band narrower than `allW + floor + gap` cannot
            // hold one tile at the floor, and the choice there is a tile past the band's edge or a tile under the floor -
            // and a tile past the edge is the one defect that never ships. Every band that can pay for the floor gets it;
            // only a band that cannot gets this. A portrait window is the shape that reaches it: a 260-unit band drew a
            // 160 tile and ran 70 units outside itself before this line existed.
            val tile = if (fill < floor) fill.coerceAtLeast(1f) else fill.coerceIn(floor, ceiling)
            return DockWindow(tile, visible, 0, count)
        }
    }
}
