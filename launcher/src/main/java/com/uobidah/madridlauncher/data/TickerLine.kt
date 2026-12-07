package com.uobidah.madridlauncher.data

/**
 * What the home strip carries, and in what order.
 *
 * The strip used to hold six headlines (`take(6)`), which was never a design, only
 * a number that fitted a short file. The feed now runs to 120 items in a six-hour
 * window, so the line is cut into segments of ten and the segment is chosen by the
 * clock: every headline reaches the screen, the text shaped at any moment stays
 * bounded on a 1 GB box, and the segment index is derived from the list in hand
 * every time, never cached, because the file is rebuilt every fifteen minutes and
 * a cached index would point at different rows and show the same story twice.
 */
object TickerLine {

    const val SEGMENT_SIZE = 10

    /** How long one segment owns the strip. The line completes one loop in this. */
    const val SEGMENT_MS = 22_000L

    /** How many segments a list of [itemCount] holds; zero for an empty list. */
    fun segmentCount(itemCount: Int): Int =
        if (itemCount <= 0) 0 else (itemCount + SEGMENT_SIZE - 1) / SEGMENT_SIZE

    /**
     * Which segment shows at [elapsedMs]. Clamped to the list in hand, so a window
     * that shrank to six items cannot ask for a segment that does not exist.
     */
    fun segmentIndexAt(elapsedMs: Long, itemCount: Int): Int {
        val count = segmentCount(itemCount)
        if (count == 0) return 0
        return ((elapsedMs.coerceAtLeast(0L) / SEGMENT_MS) % count).toInt()
    }

    /** The headlines in the segment showing at [elapsedMs]. */
    fun segmentAt(elapsedMs: Long, items: List<String>): List<String> {
        if (items.isEmpty()) return emptyList()
        val from = segmentIndexAt(elapsedMs, items.size) * SEGMENT_SIZE
        return items.subList(from, minOf(from + SEGMENT_SIZE, items.size))
    }

    /** The line itself, for the segment showing at [elapsedMs]. */
    fun lineAt(elapsedMs: Long, items: List<String>, separator: String = "   •   "): String =
        segmentAt(elapsedMs, items).joinToString(separator)

    /** How far into its own loop the strip is, so the wrap lands on a segment change. */
    fun phaseMs(elapsedMs: Long): Long = elapsedMs.coerceAtLeast(0L) % SEGMENT_MS
}
