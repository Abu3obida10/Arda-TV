package com.uobidah.madridtv.quran

enum class QKey { UP, DOWN, LEFT, RIGHT, OK }
enum class QTab { SURAHS, RECITERS, SEARCH, FAVS, MUSHAF }
enum class QZone { TABS, STRIP, GRID, KEYS, RESULTS, PLAYER, MUSHAF }

/** What a card, a favourite or a search hit stands for. [key] is the pin key. */
sealed class Item(val key: String) {
    class S(val surah: Surah) : Item("s:${surah.id}")
    class R(val reciter: Reciter) : Item("r:${reciter.id}")
}

/** One line of the search results: a group header (not focusable) or a hit. */
sealed class ResultRow {
    class Header(val text: String) : ResultRow()
    class Hit(val item: Item) : ResultRow()
}

object QuranKeyboard {
    const val LETTERS = "ابتثجحخدذرزسشصضطظعغفقكلمنهوي" + "ةىءئ"
    const val COLS = 8
    const val LETTER_ROWS = 4
    const val SPACE = "space"; const val DELETE = "delete"; const val CLEAR = "clear"
    val BOTTOM = listOf(SPACE, DELETE, CLEAR)
    const val ROWS = LETTER_ROWS + 1
    fun rowSize(r: Int) = if (r < LETTER_ROWS) COLS else BOTTOM.size
    fun keyAt(r: Int, c: Int): String = if (r < LETTER_ROWS) LETTERS[r * COLS + c].toString() else BOTTOM[c]
}

/** All screen state and key handling. No Android in here, so it is tested on the JVM. Column 0 is the right-most card (RTL). */
class QuranController(val data: QuranData, private val store: QuranStore, val player: QuranPlayer) {
    companion object {
        const val SURAH_COLS = 3; const val SURAH_ROWS = 4
        const val REC_COLS = 4; const val REC_ROWS = 2
        const val RESULT_SLOTS = 4
        val SPEEDS = floatArrayOf(1f, 1.25f, 1.5f, 0.75f)
        const val PLAYER_CONTROLS = 5   // prev, play/pause, next, speed, repeat (right to left)
        const val SEEK_MS = 10_000L
        /** A request for "the last page of the surah", resolved once the screen has measured that surah. */
        const val LAST_PAGE = 9_999
    }

    var onChange: (() -> Unit)? = null
    var tab = QTab.SURAHS; private set
    var zone = QZone.GRID; private set
    var stripIndex = 0; private set        // 0 reciter chip, 1 moshaf chip
    var playerIndex = 1; private set
    var surahIndex = 0; private set
    var reciterIndex = 0; private set
    var favIndex = 0; private set
    var surahTop = 0; private set
    var reciterTop = 0; private set
    var favTop = 0; private set
    var keyRow = 0; private set
    var keyCol = 0; private set
    var query = ""; private set
    var resultIndex = 0; private set       // index into [rows]
    var resultTop = 0; private set
    var rows: List<ResultRow> = emptyList(); private set
    var pins: Set<String> = store.pins; private set

    var reciter: Reciter = data.reciters.firstOrNull { it.id == store.reciterId } ?: data.reciters.first(); private set
    var moshaf: Moshaf = reciter.moshafs.firstOrNull { it.id == store.moshafId } ?: reciter.moshafs.first(); private set

    init {
        player.onState = { reflowToBar(); onChange?.invoke() }
        reciterIndex = data.reciters.indexOf(reciter).coerceAtLeast(0)
        reciterTop = (reciterIndex / REC_COLS).coerceAtMost(maxOf(0, reciterRows - REC_ROWS))
        val s = availableSurahs.indexOfFirst { it.id == store.surah }
        surahIndex = if (s >= 0) s else 0
        surahTop = (surahIndex / SURAH_COLS).coerceAtMost(maxOf(0, surahRows - surahVisibleRows))
    }

    val availableSurahs: List<Surah> get() = data.surahs.filter { it.id in moshaf.surahs }
    val surahRows get() = (availableSurahs.size + SURAH_COLS - 1) / SURAH_COLS
    val reciterRows get() = (data.reciters.size + REC_COLS - 1) / REC_COLS
    val favRows get() = (favItems.size + SURAH_COLS - 1) / SURAH_COLS
    val hasMoshafChoice get() = reciter.moshafs.size > 1
    val playerActive get() = player.state.request != null && player.state.status != PlayStatus.STOPPED
    val state get() = player.state

    /** True while the player bar is on screen. Its band is reserved only when the bar exists; the grid takes it when it does not. */
    val barPresent get() = state.request != null

    // ------------------------------------------------------------ mushaf (the reading tab)

    /**
     * Where the reader is. The page count is not the controller's to know: a page is whatever fits the box after the
     * text is measured, so the screen hands the count back for the surah it has laid out. Until a screen says
     * otherwise the count is one page, which is also what a headless test sees.
     */
    var mushafPageCount: () -> Int = { 1 }
    var mushafSurah = (store.mushafSurah.takeIf { it in 1..MushafLoader.SURAH_COUNT }
        ?: store.surah.takeIf { it in 1..MushafLoader.SURAH_COUNT } ?: 1)
        private set
    private var pageWanted = store.mushafPage.coerceAtLeast(0)
    /** The page on screen: what was asked for, clamped to the pages this surah actually has in this box. */
    val mushafPage: Int get() = pageWanted.coerceIn(0, (mushafPageCount() - 1).coerceAtLeast(0))

    /** Opens the reader on [surah] at [page], and moves the surah grid's focus with it so both agree on where he is. */
    fun openMushaf(surah: Int, page: Int = 0) {
        mushafSurah = surah.coerceIn(1, MushafLoader.SURAH_COUNT)
        pageWanted = page.coerceAtLeast(0)
        persistMushaf()
        val i = availableSurahs.indexOfFirst { it.id == mushafSurah }
        if (i >= 0) { surahIndex = i; surahTop = clampTop(surahTop, i / SURAH_COLS, surahVisibleRows, surahRows) }
        changed()
    }

    private fun persistMushaf() { store.mushafSurah = mushafSurah; store.mushafPage = pageWanted }

    /** DOWN in the reader: the next page, or the first page of the next surah once this one is finished. */
    fun mushafNext(): Boolean {
        val last = (mushafPageCount() - 1).coerceAtLeast(0)
        when {
            mushafPage < last -> pageWanted = mushafPage + 1
            mushafSurah < MushafLoader.SURAH_COUNT -> { mushafSurah++; pageWanted = 0 }
            else -> return false
        }
        persistMushaf(); changed(); return true
    }

    /** UP in the reader: the page before, or the last page of the surah before once this one is at its first page. */
    fun mushafPrev(): Boolean {
        when {
            mushafPage > 0 -> pageWanted = mushafPage - 1
            mushafSurah > 1 -> { mushafSurah--; pageWanted = LAST_PAGE }   // clamped to whatever the surah before has
            else -> return false
        }
        persistMushaf(); changed(); return true
    }

    /** LEFT/RIGHT: one surah at a time, in mushaf order, at its first page. */
    fun mushafSurahBy(d: Int): Boolean {
        val n = (mushafSurah + d).coerceIn(1, MushafLoader.SURAH_COUNT)
        if (n == mushafSurah) return false
        openMushaf(n, 0)
        return true
    }

    /** Coming to the reader from the tab row opens the surah the grid has highlighted, so picking one there lands on it. */
    private fun syncMushafToGrid() {
        val s = availableSurahs.getOrNull(surahIndex)?.id ?: return
        if (s != mushafSurah) openMushaf(s, 0)
    }

    /**
     * Rows of surah cards the screen shows: four while the bar is on screen, five when it is not and its band is free.
     * The grid, the footer's range and the paging all read this one number, so what is drawn and what can be reached
     * never disagree.
     */
    val surahVisibleRows get() = if (barPresent) SURAH_ROWS else SURAH_ROWS + 1

    /** The same rule for the favourites grid: the band under it belongs to it when the bar is not on screen. */
    val favVisibleRows get() = if (barPresent) SURAH_ROWS else SURAH_ROWS + 1

    val moreBelowSurahs get() = surahTop + surahVisibleRows < surahRows
    val moreBelowReciters get() = reciterTop + REC_ROWS < reciterRows
    val moreBelowFavs get() = favTop + favVisibleRows < favRows
    val moreBelowResults get() = resultTop + RESULT_SLOTS < rows.size

    fun isAvailable(s: Surah) = s.id in moshaf.surahs
    fun isPinned(i: Item) = i.key in pins

    /** Favourites: reciters in list order, then surahs in mushaf order. */
    val favItems: List<Item> get() =
        data.reciters.filter { "r:${it.id}" in pins }.map { Item.R(it) } + data.surahs.filter { "s:${it.id}" in pins }.map { Item.S(it) }

    /** First and last card numbers (1-based) on screen, for the footer. */
    fun footerRange(): Pair<Int, Int> = when (tab) {
        QTab.SURAHS -> (surahTop * SURAH_COLS + 1) to minOf(availableSurahs.size, (surahTop + surahVisibleRows) * SURAH_COLS)
        QTab.RECITERS -> (reciterTop * REC_COLS + 1) to minOf(data.reciters.size, (reciterTop + REC_ROWS) * REC_COLS)
        QTab.FAVS -> (favTop * SURAH_COLS + 1) to minOf(favItems.size, (favTop + favVisibleRows) * SURAH_COLS)
        QTab.SEARCH -> (resultTop + 1) to minOf(rows.size, resultTop + RESULT_SLOTS)
        QTab.MUSHAF -> (mushafPage + 1) to (mushafPage + 1)
    }

    private fun changed() { onChange?.invoke() }

    private fun requestFor(s: Surah) = PlayRequest(
        reciter.id, reciter.name, moshaf.id, moshaf.name, s.id, s.name, moshaf.audioUrl(s.id), null
    )

    fun playSurah(s: Surah) {
        if (!isAvailable(s)) return
        store.reciterId = reciter.id; store.moshafId = moshaf.id; store.surah = s.id
        val list = availableSurahs
        player.play(requestFor(s), list.map { requestFor(it) })
        changed()
    }

    fun selectReciter(r: Reciter) {
        reciter = r; moshaf = r.moshafs.first()
        store.reciterId = r.id; store.moshafId = moshaf.id
        surahIndex = 0; surahTop = 0
        changed()
    }

    fun cycleMoshaf() {
        val i = reciter.moshafs.indexOf(moshaf)
        moshaf = reciter.moshafs[(i + 1) % reciter.moshafs.size]
        store.moshafId = moshaf.id
        surahIndex = 0; surahTop = 0
        changed()
    }

    fun cycleSpeed() {
        val i = SPEEDS.indexOfFirst { it == player.state.speed }
        player.setSpeed(SPEEDS[(i + 1) % SPEEDS.size])
    }

    fun isPlayingSurah(s: Surah): Boolean {
        val st = player.state; val r = st.request ?: return false
        return st.status == PlayStatus.PLAYING && r.moshafId == moshaf.id && r.surahNumber == s.id
    }
    fun isPlayingReciter(r: Reciter): Boolean {
        val st = player.state; return st.status == PlayStatus.PLAYING && st.request?.reciterId == r.id
    }

    // ------------------------------------------------------------ pins

    fun togglePin(i: Item) {
        pins = if (i.key in pins) pins - i.key else pins + i.key
        store.pins = pins
        if (tab == QTab.FAVS) {
            val n = favItems.size
            favIndex = if (n == 0) 0 else favIndex.coerceAtMost(n - 1)
            favTop = clampTop(favTop, favIndex / SURAH_COLS, SURAH_ROWS, favRows)
            if (n == 0) zone = QZone.TABS
        }
        changed()
    }

    /** The item under focus on the current tab, if the focus is on a card or a hit. */
    fun focusedItem(): Item? = when {
        zone == QZone.GRID && tab == QTab.SURAHS -> availableSurahs.getOrNull(surahIndex)?.let { Item.S(it) }
        zone == QZone.GRID && tab == QTab.RECITERS -> data.reciters.getOrNull(reciterIndex)?.let { Item.R(it) }
        zone == QZone.GRID && tab == QTab.FAVS -> favItems.getOrNull(favIndex)
        zone == QZone.RESULTS -> (rows.getOrNull(resultIndex) as? ResultRow.Hit)?.item
        else -> null
    }

    /** Long OK: pins or unpins the item under focus. Anywhere else it does nothing and says so by returning false. */
    fun longOk(): Boolean { val i = focusedItem() ?: return false; togglePin(i); return true }

    private fun activate(i: Item) {
        when (i) {
            is Item.S -> if (isAvailable(i.surah)) playSurah(i.surah) else { tab = QTab.RECITERS; zone = QZone.GRID }
            is Item.R -> { selectReciter(i.reciter); tab = QTab.SURAHS; zone = QZone.GRID }
        }
    }

    // ------------------------------------------------------------ search

    fun typeText(s: String) { query += s; recompute() ; changed() }

    private fun typeKey(k: String) {
        query = when (k) {
            QuranKeyboard.SPACE -> if (query.isEmpty() || query.endsWith(' ')) query else "$query "
            QuranKeyboard.DELETE -> query.dropLast(1)
            QuranKeyboard.CLEAR -> ""
            else -> query + k
        }
        recompute()
    }

    private fun recompute() {
        val tokens = QuranNormalizer.normalize(query).split(' ').filter { it.isNotEmpty() }
        val out = ArrayList<ResultRow>()
        if (tokens.isNotEmpty()) {
            val ss = data.surahs.filter { s -> val n = QuranNormalizer.normalize(s.name); tokens.all { it in n } }
            val rs = data.reciters.filter { r -> val n = QuranNormalizer.normalize(r.name); tokens.all { it in n } }
            if (ss.isNotEmpty()) { out += ResultRow.Header("السور"); ss.forEach { out += ResultRow.Hit(Item.S(it)) } }
            if (rs.isNotEmpty()) { out += ResultRow.Header("القرّاء"); rs.forEach { out += ResultRow.Hit(Item.R(it)) } }
        }
        rows = out; resultIndex = firstHit(); resultTop = 0
    }

    private fun firstHit() = rows.indexOfFirst { it is ResultRow.Hit }.coerceAtLeast(0)
    val hitCount get() = rows.count { it is ResultRow.Hit }

    private fun moveResult(d: Int): Boolean {
        var i = resultIndex + d
        while (i in rows.indices && rows[i] is ResultRow.Header) i += d
        if (i < 0 || i >= rows.size) {
            if (d < 0) zone = QZone.TABS else if (playerActive) zone = QZone.PLAYER
            return true
        }
        resultIndex = i
        // a header just above the first hit of a group stays visible when scrolling up
        val want = if (i > 0 && rows[i - 1] is ResultRow.Header) i - 1 else i
        resultTop = clampTop(resultTop, want, RESULT_SLOTS, rows.size).let { if (i >= it + RESULT_SLOTS) i - RESULT_SLOTS + 1 else it }
        return true
    }

    // ------------------------------------------------------------ navigation

    /**
     * The bar's arrival takes a row away from the grid and its departure gives one back (surahVisibleRows, favVisibleRows).
     * The clamp on the way through the grid only runs when the focus moves, so a grid already scrolled to its last row kept
     * a top that the smaller grid can no longer reach: the card under the focus, the one being played, stopped being drawn.
     * Every player state change re-clamps, so the focused card is on screen before and after the bar appears or goes.
     */
    private fun reflowToBar() {
        surahTop = clampTop(surahTop, surahIndex / SURAH_COLS, surahVisibleRows, surahRows)
        favTop = clampTop(favTop, favIndex / SURAH_COLS, favVisibleRows, favRows)
        reciterTop = clampTop(reciterTop, reciterIndex / REC_COLS, REC_ROWS, reciterRows)
    }

    private fun clampTop(top: Int, row: Int, visible: Int, rows: Int): Int {
        var t = top
        if (row < t) t = row
        if (row >= t + visible) t = row - visible + 1
        return t.coerceIn(0, maxOf(0, rows - visible))
    }

    private fun gridCols() = if (tab == QTab.RECITERS) REC_COLS else SURAH_COLS
    private fun gridVisible() = if (tab == QTab.RECITERS) REC_ROWS else if (tab == QTab.SURAHS) surahVisibleRows else favVisibleRows
    private fun gridCount() = when (tab) { QTab.SURAHS -> availableSurahs.size; QTab.RECITERS -> data.reciters.size; else -> favItems.size }

    private fun moveGrid(dRow: Int, dCol: Int): Boolean {
        val cols = gridCols(); val visible = gridVisible(); val count = gridCount()
        val rows = (count + cols - 1) / cols
        var idx = when (tab) { QTab.SURAHS -> surahIndex; QTab.RECITERS -> reciterIndex; else -> favIndex }
        val row = idx / cols; val col = idx % cols
        if (dRow != 0) {
            val nr = row + dRow
            if (nr < 0) { zone = if (tab == QTab.SURAHS) QZone.STRIP else QZone.TABS; if (zone == QZone.STRIP) stripIndex = 0; return true }
            if (nr >= rows) { if (playerActive) zone = QZone.PLAYER; return true }
            idx = minOf(count - 1, nr * cols + col)
        }
        if (dCol != 0) {
            val nc = col + dCol
            if (nc < 0 || nc >= cols || row * cols + nc >= count) return true
            idx = row * cols + nc
        }
        when (tab) {
            QTab.SURAHS -> { surahIndex = idx; surahTop = clampTop(surahTop, idx / cols, visible, rows) }
            QTab.RECITERS -> { reciterIndex = idx; reciterTop = clampTop(reciterTop, idx / cols, visible, rows) }
            else -> { favIndex = idx; favTop = clampTop(favTop, idx / cols, visible, rows) }
        }
        return true
    }

    private fun enterBelowTabs() {
        zone = when (tab) {
            QTab.SURAHS -> { stripIndex = 0; QZone.STRIP }
            QTab.RECITERS -> QZone.GRID
            QTab.FAVS -> if (favItems.isEmpty()) QZone.TABS else QZone.GRID
            QTab.SEARCH -> QZone.KEYS
            QTab.MUSHAF -> { syncMushafToGrid(); QZone.MUSHAF }
        }
    }

    /**
     * Selects a tab through the same door the keys use: the tab is set, then [enterBelowTabs] decides the zone exactly
     * as it does when OK is pressed on the tab row. A harness renders a screen directly instead of walking the keys to
     * it, and this way there is no second rule for where the focus lands.
     */
    internal fun showTab(t: QTab) { tab = t; enterBelowTabs() }

    private fun moveTab(d: Int) {
        val all = QTab.values(); tab = all[(tab.ordinal + d).coerceIn(0, all.size - 1)]
    }

    fun key(k: QKey): Boolean {
        val handled = when (zone) {
            QZone.TABS -> when (k) {
                QKey.LEFT -> { moveTab(1); true }        // RTL: left is the next tab
                QKey.RIGHT -> { moveTab(-1); true }
                QKey.DOWN, QKey.OK -> { enterBelowTabs(); true }
                QKey.UP -> { if (playerActive) zone = QZone.PLAYER; true }   // wraps to the bar: the lists are deep
            }
            QZone.STRIP -> when (k) {
                QKey.UP -> { zone = QZone.TABS; true }
                QKey.DOWN -> { zone = QZone.GRID; true }
                QKey.LEFT -> { if (hasMoshafChoice) stripIndex = 1; true }
                QKey.RIGHT -> { stripIndex = 0; true }
                QKey.OK -> {
                    if (stripIndex == 0) { tab = QTab.RECITERS; zone = QZone.GRID; reciterIndex = data.reciters.indexOf(reciter).coerceAtLeast(0); reciterTop = clampTop(reciterTop, reciterIndex / REC_COLS, REC_ROWS, reciterRows) }
                    else cycleMoshaf()
                    true
                }
            }
            QZone.GRID -> when (k) {
                QKey.UP -> moveGrid(-1, 0)
                QKey.DOWN -> moveGrid(1, 0)
                QKey.LEFT -> moveGrid(0, 1)     // RTL: left is the next column
                QKey.RIGHT -> moveGrid(0, -1)
                QKey.OK -> { focusedItem()?.let { activate(it) }; true }
            }
            QZone.KEYS -> when (k) {
                QKey.UP -> { if (keyRow == 0) zone = QZone.TABS else { keyRow--; keyCol = minOf(keyCol, QuranKeyboard.rowSize(keyRow) - 1) }; true }
                QKey.DOWN -> {
                    if (keyRow < QuranKeyboard.ROWS - 1) { keyRow++; keyCol = minOf(keyCol, QuranKeyboard.rowSize(keyRow) - 1) }
                    else if (playerActive) zone = QZone.PLAYER
                    true
                }
                QKey.RIGHT -> { if (keyCol > 0) keyCol--; true }
                QKey.LEFT -> {
                    if (keyCol < QuranKeyboard.rowSize(keyRow) - 1) keyCol++
                    else if (hitCount > 0) { zone = QZone.RESULTS }
                    true
                }
                QKey.OK -> { typeKey(QuranKeyboard.keyAt(keyRow, keyCol)); true }
            }
            QZone.RESULTS -> when (k) {
                QKey.UP -> moveResult(-1)
                QKey.DOWN -> moveResult(1)
                QKey.RIGHT -> { zone = QZone.KEYS; true }
                QKey.LEFT -> true
                QKey.OK -> { (rows.getOrNull(resultIndex) as? ResultRow.Hit)?.let { activate(it.item) }; true }
            }
            QZone.MUSHAF -> when (k) {
                QKey.DOWN -> mushafNext()
                QKey.UP -> if (mushafPrev()) true else { zone = QZone.TABS; true }
                QKey.LEFT -> mushafSurahBy(1)      // RTL: left is forward, the same as on the tab row
                QKey.RIGHT -> mushafSurahBy(-1)
                QKey.OK -> { tab = QTab.SURAHS; zone = QZone.GRID; true }   // OK opens the list a surah is picked from
            }
            QZone.PLAYER -> when (k) {
                QKey.UP -> { zone = when (tab) { QTab.SEARCH -> if (hitCount > 0) QZone.RESULTS else QZone.KEYS; QTab.FAVS -> if (favItems.isEmpty()) QZone.TABS else QZone.GRID; QTab.MUSHAF -> QZone.MUSHAF; else -> QZone.GRID }; true }
                QKey.DOWN -> { zone = QZone.TABS; true }
                QKey.LEFT -> { playerIndex = minOf(PLAYER_CONTROLS - 1, playerIndex + 1); true }
                QKey.RIGHT -> { playerIndex = maxOf(0, playerIndex - 1); true }
                QKey.OK -> {
                    when (playerIndex) {
                        0 -> player.prev(); 1 -> player.toggle(); 2 -> player.next()
                        3 -> cycleSpeed(); else -> player.setRepeat(!player.state.repeat)
                    }
                    true
                }
            }
        }
        if (zone == QZone.PLAYER && !playerActive) zone = when (tab) { QTab.SEARCH -> QZone.KEYS; QTab.FAVS -> if (favItems.isEmpty()) QZone.TABS else QZone.GRID; QTab.MUSHAF -> QZone.MUSHAF; else -> QZone.GRID }
        changed()
        return handled
    }

    /** Remote media keys, valid in any zone. */
    fun media(action: String): Boolean {
        when (action) {
            "toggle" -> player.toggle(); "next" -> player.next(); "prev" -> player.prev()
            "forward" -> player.seekBy(SEEK_MS); "rewind" -> player.seekBy(-SEEK_MS)
            else -> return false
        }
        changed(); return true
    }

    /** BACK: from any tab other than the surah list it returns to the surah list. On the surah list it is not used, so the host closes the screen. */
    fun back(): Boolean {
        if (tab != QTab.SURAHS) { tab = QTab.SURAHS; zone = QZone.GRID; changed(); return true }
        return false
    }

    fun stopAndRelease() { player.release() }
}
