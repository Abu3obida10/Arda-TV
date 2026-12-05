package com.uobidah.madridtv.hisn

enum class HKey { UP, DOWN, LEFT, RIGHT, OK, BACK }
enum class Tab { BROWSE, SEARCH, FAVS }
enum class Zone { TABS, GRID, KEYS, RESULTS, ROWS, OVERLAY }

/** One line of a dhikr list: the dhikr and, for a search hit, where to highlight. */
data class RowItem(val d: Dhikr, val chapterTitle: String, val hit: SearchHit? = null)

/** Every key on the search keyboard, in logical (right to left) order, 8 per row. */
object Keyboard {
    val LETTERS = "ابتثجحخدذرزسشصضطظعغفقكلمنهوي" + "ةىءئ"
    const val COLS = 8
    const val LETTER_ROWS = 4
    const val SPACE = "space"
    const val DELETE = "delete"
    const val CLEAR = "clear"
    /** Row 4 is the bottom row: space, delete, clear. */
    val BOTTOM = listOf(SPACE, DELETE, CLEAR)
    val ROWS = LETTER_ROWS + 1
    fun rowSize(r: Int) = if (r < LETTER_ROWS) COLS else BOTTOM.size
    fun keyAt(r: Int, c: Int): String = if (r < LETTER_ROWS) LETTERS[r * COLS + c].toString() else BOTTOM[c]
}

/**
 * All the screen's behaviour with no Android in it: focus, modes, counting, pinning, the done overlay and the
 * hold to reset. The view only draws this and forwards keys; a test drives it with a fake clock.
 * RTL: logical column 0 is the right-most one, so D-pad RIGHT moves to a lower column.
 */
class HisnController(
    val book: HisnBook,
    private val store: HisnStore,
    private val search: HisnSearch = HisnSearch(book)
) {
    companion object {
        const val HOLD_MS = 1500L
        const val ADVANCE_MS = 400L
        const val BROWSE_COLS = 3
        const val BROWSE_VISIBLE_ROWS = 6
    }

    var tab = Tab.BROWSE; private set
    var zone = Zone.GRID; private set
    var inReader = false; private set
    var onChange: (() -> Unit)? = null

    private val remaining = HashMap<String, Int>(store.counters())
    private val pinned = LinkedHashSet<String>(store.pins())

    // browse
    var gridIndex = 0; private set          // 0 = مفضلتي, then chapters in book order
    var gridTopRow = 0; private set
    val gridCount: Int get() = book.chapters.size + 1
    val gridRows: Int get() = (gridCount + BROWSE_COLS - 1) / BROWSE_COLS

    // search
    var query = ""; private set
    var keyRow = 0; private set
    var keyCol = 0; private set
    var hits: List<SearchHit> = emptyList(); private set
    var resultIndex = 0; private set
    var resultStar = false; private set

    // reader / favourites rows
    var rows: List<RowItem> = emptyList(); private set
    var rowIndex = 0; private set
    var starFocus = false; private set
    var readerChapter: Chapter? = null; private set
    private var readerOrigin = Tab.BROWSE

    // done overlay
    var overlay = false; private set
    var overlayButton = 0; private set   // 0 = الباب التالي, 1 = إعادة العدّ

    // hold to reset and the delayed focus advance
    private var holdKey: String? = null
    private var holdStart = 0L
    private var holdConsumed = false
    var advanceAt = -1L; private set
    private var advanceFrom = -1

    /**
     * The chapters on screen, counted in chapters like the header's "132 باباً". Card 0 is مفضلتي, so card k is chapter k
     * and the first screen shows chapters 1-17 (18 cards).
     */
    fun footerRange(): Pair<Int, Int> {
        val total = book.chapters.size
        val first = (gridTopRow * BROWSE_COLS).coerceIn(1, total)
        val last = ((gridTopRow + BROWSE_VISIBLE_ROWS) * BROWSE_COLS - 1).coerceAtMost(total)
        return first to last
    }
    val moreBelow: Boolean get() = gridTopRow + BROWSE_VISIBLE_ROWS < gridRows

    // ---- counters ----
    fun remaining(d: Dhikr): Int = (remaining[d.key] ?: d.repeat).coerceIn(0, d.repeat)
    fun isDone(d: Dhikr) = remaining(d) == 0
    fun isPinned(d: Dhikr) = d.key in pinned
    val pinnedDhikr: List<Dhikr> get() = book.chapters.flatMap { it.items }.filter { it.key in pinned }
    fun doneIn(items: List<Dhikr>) = items.count { isDone(it) }

    /** 0f..1f while an OK hold on a completed row is running, else -1. */
    fun holdProgress(now: Long): Float =
        if (holdKey == null || holdConsumed) -1f else ((now - holdStart).toFloat() / HOLD_MS).coerceIn(0f, 1f)
    val holding: Boolean get() = holdKey != null && !holdConsumed

    private fun changed() { onChange?.invoke() }

    fun flush() {
        store.setCounters(remaining.filter { (k, v) -> book.dhikr(k)?.let { v < it.repeat } == true })
    }

    // ---- entry ----
    fun openChapter(id: Int, dhikrIndex: Int = 0, origin: Tab = Tab.BROWSE) {
        val ch = book.chapter(id) ?: return
        readerChapter = ch
        readerOrigin = origin
        rows = ch.items.map { RowItem(it, ch.title) }
        rowIndex = dhikrIndex.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
        starFocus = false; overlay = false; inReader = true; zone = Zone.ROWS
        advanceAt = -1
        changed()
    }

    private fun showFavs() {
        tab = Tab.FAVS; inReader = false; readerChapter = null
        rows = pinnedDhikr.map { RowItem(it, book.chapter(it.chapterId)?.title ?: "") }
        rowIndex = 0; starFocus = false
        zone = if (rows.isEmpty()) Zone.TABS else Zone.ROWS
        changed()
    }

    /** A finger on a tab: the same as moving to it with the remote and pressing OK. */
    fun tapTab(t: Tab) { setTab(t) }

    /** A finger on a card of the chapter grid: the card takes the focus and opens, as OK on it does. */
    fun tapGrid(idx: Int) {
        if (inReader || tab != Tab.BROWSE || idx !in 0 until gridCount) return
        zone = Zone.GRID; gridIndex = idx
        key(HKey.OK, 0L)
    }

    /** A finger on a key of the search keyboard: it types that key. */
    fun tapKey(r: Int, c: Int) {
        if (inReader || tab != Tab.SEARCH || r !in 0 until Keyboard.ROWS || c !in 0 until Keyboard.rowSize(r)) return
        zone = Zone.KEYS; keyRow = r; keyCol = c
        key(HKey.OK, 0L)
    }

    /** A finger on a search result: it opens, as OK on it does. */
    fun tapResult(k: Int) {
        if (inReader || tab != Tab.SEARCH || k !in hits.indices) return
        zone = Zone.RESULTS; resultIndex = k; resultStar = false
        key(HKey.OK, 0L)
    }

    private fun setTab(t: Tab) {
        if (inReader) closeReader(silent = true)
        when (t) {
            Tab.BROWSE -> { tab = t; zone = Zone.GRID }
            Tab.SEARCH -> { tab = t; zone = Zone.KEYS; refreshHits() }
            Tab.FAVS -> showFavs()
        }
        changed()
    }

    private fun closeReader(silent: Boolean = false) {
        flush()
        inReader = false; overlay = false; readerChapter = null; advanceAt = -1; cancelHold()
        tab = readerOrigin
        when (readerOrigin) {
            Tab.BROWSE -> zone = Zone.GRID
            Tab.SEARCH -> { zone = Zone.RESULTS; refreshHits(keepIndex = true) }
            Tab.FAVS -> showFavs()
        }
        if (!silent) changed()
    }

    // ---- search ----
    private fun refreshHits(keepIndex: Boolean = false) {
        hits = search.search(query)
        if (!keepIndex) resultIndex = 0
        resultIndex = resultIndex.coerceIn(0, (hits.size - 1).coerceAtLeast(0))
        resultStar = false
    }

    fun typeText(s: String) { query = s; refreshHits(); changed() }

    private fun press(key: String) {
        when (key) {
            Keyboard.SPACE -> if (query.isNotEmpty() && !query.endsWith(' ')) query += " "
            Keyboard.DELETE -> query = query.dropLast(1)
            Keyboard.CLEAR -> query = ""
            else -> query += key
        }
        refreshHits()
    }

    // ---- keys ----
    @Suppress("UNUSED_PARAMETER")
    fun key(k: HKey, now: Long): Boolean {
        val handled = when {
            overlay -> overlayKey(k)
            zone == Zone.TABS -> tabsKey(k)
            zone == Zone.GRID -> gridKey(k)
            zone == Zone.KEYS -> keysKey(k)
            zone == Zone.RESULTS -> resultsKey(k)
            zone == Zone.ROWS -> rowsKey(k)
            else -> false
        }
        if (handled) changed()
        return handled
    }

    private fun tabsKey(k: HKey): Boolean {
        val order = listOf(Tab.BROWSE, Tab.SEARCH, Tab.FAVS)
        val i = order.indexOf(tab)
        return when (k) {
            HKey.RIGHT -> { if (i > 0) setTab(order[i - 1]); zone = Zone.TABS; true }
            HKey.LEFT -> { if (i < 2) setTab(order[i + 1]); zone = Zone.TABS; true }
            HKey.DOWN -> { zone = when (tab) { Tab.BROWSE -> Zone.GRID; Tab.SEARCH -> Zone.KEYS; Tab.FAVS -> if (rows.isEmpty()) Zone.TABS else Zone.ROWS }; true }
            HKey.OK -> { setTab(tab); true }
            else -> false
        }
    }

    private fun gridKey(k: HKey): Boolean {
        when (k) {
            HKey.UP -> if (gridIndex < BROWSE_COLS) { zone = Zone.TABS; return true } else gridIndex -= BROWSE_COLS
            HKey.DOWN -> if (gridIndex + BROWSE_COLS < gridCount) gridIndex += BROWSE_COLS
                else if (gridIndex / BROWSE_COLS < gridRows - 1) gridIndex = gridCount - 1
            HKey.RIGHT -> if (gridIndex % BROWSE_COLS > 0) gridIndex--
            HKey.LEFT -> if (gridIndex % BROWSE_COLS < BROWSE_COLS - 1 && gridIndex + 1 < gridCount) gridIndex++
            HKey.OK -> { if (gridIndex == 0) showFavs() else openChapter(book.chapters[gridIndex - 1].id, 0, Tab.BROWSE); return true }
            HKey.BACK -> return false
        }
        scrollGridToFocus()
        return true
    }

    /** One row per press. The sixth row is a fade, so a focus that lands on it scrolls one row. */
    private fun scrollGridToFocus() {
        val r = gridIndex / BROWSE_COLS
        val full = BROWSE_VISIBLE_ROWS - 1
        if (r < gridTopRow) gridTopRow = r
        else if (r >= gridTopRow + full) gridTopRow = r - full + 1
        gridTopRow = gridTopRow.coerceIn(0, (gridRows - BROWSE_VISIBLE_ROWS + 1).coerceAtLeast(0))
    }

    private fun keysKey(k: HKey): Boolean {
        when (k) {
            HKey.UP -> if (keyRow == 0) { zone = Zone.TABS; return true } else { keyRow--; keyCol = keyCol.coerceAtMost(Keyboard.rowSize(keyRow) - 1) }
            HKey.DOWN -> if (keyRow < Keyboard.ROWS - 1) { keyRow++; keyCol = keyCol.coerceAtMost(Keyboard.rowSize(keyRow) - 1) }
            HKey.RIGHT -> if (keyCol > 0) keyCol-- else if (hits.isNotEmpty()) { zone = Zone.RESULTS; resultStar = false }
            HKey.LEFT -> if (keyCol < Keyboard.rowSize(keyRow) - 1) keyCol++
            HKey.OK -> press(Keyboard.keyAt(keyRow, keyCol))
            HKey.BACK -> return false
        }
        return true
    }

    private fun resultsKey(k: HKey): Boolean {
        when (k) {
            HKey.UP -> if (resultIndex > 0) resultIndex-- else { zone = Zone.TABS; return true }
            HKey.DOWN -> if (resultIndex < hits.size - 1) resultIndex++
            HKey.LEFT -> if (!resultStar) resultStar = true   // the star is on the left of a result
            HKey.RIGHT -> if (resultStar) resultStar = false else { zone = Zone.KEYS }
            HKey.OK -> {
                val h = hits.getOrNull(resultIndex) ?: return true
                if (resultStar) togglePin(h.dhikr) else openChapter(h.dhikr.chapterId, h.dhikr.index, Tab.SEARCH)
            }
            HKey.BACK -> return false
        }
        return true
    }

    private fun rowsKey(k: HKey): Boolean {
        when (k) {
            HKey.UP -> if (rowIndex > 0) { rowIndex--; starFocus = false } else if (!inReader) { zone = Zone.TABS }
            HKey.DOWN -> if (rowIndex < rows.size - 1) { rowIndex++; starFocus = false }
            HKey.RIGHT -> starFocus = true     // the star is at the right end of a row
            HKey.LEFT -> starFocus = false
            HKey.OK -> {
                val r = rows.getOrNull(rowIndex) ?: return true
                if (starFocus) togglePin(r.d) // OK on the row itself never pins; see okDown
            }
            HKey.BACK -> return false
        }
        return true
    }

    private fun overlayKey(k: HKey): Boolean {
        when (k) {
            HKey.LEFT -> overlayButton = 1
            HKey.RIGHT -> overlayButton = 0
            HKey.OK -> {
                val ch = readerChapter
                if (overlayButton == 1 && ch != null) {
                    ch.items.forEach { remaining.remove(it.key) }
                    flush(); overlay = false; rowIndex = 0; starFocus = false
                } else if (ch != null) {
                    val next = book.chapters.getOrNull(book.indexOf(ch.id) + 1)
                    flush(); overlay = false
                    if (next != null) openChapter(next.id, 0, readerOrigin) else closeReader()
                }
            }
            HKey.BACK -> overlay = false
            else -> return false
        }
        return true
    }

    /** BACK that nothing inside consumed: leaves the reader, else tells the host to close the screen. */
    fun back(): Boolean {
        if (overlay) { overlay = false; changed(); return true }
        if (holdKey != null) { cancelHold(); changed(); return true }
        if (inReader) { closeReader(); return true }
        if (tab != Tab.BROWSE) { setTab(Tab.BROWSE); zone = Zone.GRID; changed(); return true }
        return false
    }

    // ---- OK on a row: one press = one count; hold on a completed row = reset ----
    fun okDown(now: Long): Boolean {
        if (overlay || zone != Zone.ROWS) return key(HKey.OK, now)
        val r = rows.getOrNull(rowIndex) ?: return true
        if (starFocus) return key(HKey.OK, now)
        val left = remaining(r.d)
        if (left > 0) {
            remaining[r.d.key] = left - 1
            if (left - 1 == 0) onCompleted(r.d, now)
        } else if (holdKey == null) {
            holdKey = r.d.key; holdStart = now; holdConsumed = false
        }
        changed(); return true
    }

    @Suppress("UNUSED_PARAMETER")
    fun okUp(now: Long) {
        if (holdKey != null) { cancelHold(); changed() }
    }

    private fun cancelHold() { holdKey = null; holdConsumed = false }

    private fun onCompleted(d: Dhikr, now: Long) {
        advanceAt = now + ADVANCE_MS
        advanceFrom = rows.indexOfFirst { it.d.key == d.key }
    }

    /** Called by the view on a timer. Fires the reset hold and the delayed move to the next unfinished row. */
    fun tick(now: Long) {
        val hk = holdKey
        if (hk != null && !holdConsumed && now - holdStart >= HOLD_MS) {
            remaining.remove(hk); holdConsumed = true; changed()
        }
        if (advanceAt in 0..now) {
            advanceAt = -1
            if (inReader && readerChapter != null && rows.isNotEmpty() && rows.all { isDone(it.d) }) {
                flush(); overlay = true; overlayButton = 0
            } else if (zone == Zone.ROWS && rowIndex == advanceFrom) {
                val next = (1..rows.size).map { (advanceFrom + it) % rows.size }.firstOrNull { !isDone(rows[it].d) }
                if (next != null) { rowIndex = next; starFocus = false }
            }
            changed()
        }
    }

    private fun togglePin(d: Dhikr) {
        if (!pinned.remove(d.key)) pinned.add(d.key)
        store.setPins(pinned)
        if (tab == Tab.FAVS && !inReader) {
            rows = pinnedDhikr.map { RowItem(it, book.chapter(it.chapterId)?.title ?: "") }
            if (rows.isEmpty()) { zone = Zone.TABS; starFocus = false }
            rowIndex = rowIndex.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
        }
    }
}
