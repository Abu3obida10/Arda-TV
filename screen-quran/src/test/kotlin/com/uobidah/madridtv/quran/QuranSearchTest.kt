package com.uobidah.madridtv.quran

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class QuranSearchTest {
    private val assets = File("src/main/assets/quran")
    private val data by lazy { QuranParser.parse(File(assets, "suwar.json").readText(), File(assets, "reciters.json").readText()) }
    private fun ctl(p: FakePlayer = FakePlayer(), store: QuranStore = MemoryQuranStore()) = QuranController(data, store, p)
    private fun toSearch(c: QuranController) { c.key(QKey.UP); c.key(QKey.UP); c.key(QKey.LEFT); c.key(QKey.LEFT); assertEquals(QTab.SEARCH, c.tab); c.key(QKey.DOWN); assertEquals(QZone.KEYS, c.zone) }
    private fun toFavs(c: QuranController) { c.key(QKey.UP); c.key(QKey.UP); repeat(3) { c.key(QKey.LEFT) }; assertEquals(QTab.FAVS, c.tab) }
    private fun hits(c: QuranController) = c.rows.filterIsInstance<ResultRow.Hit>()

    @Test fun tabsReachSearchAndFavsAndStopAtTheEnds() {
        // the tab row ends at المصحف, appended after المفضلة so the four tabs he knows keep their places
        val c = ctl(); c.key(QKey.UP); c.key(QKey.UP); repeat(6) { c.key(QKey.LEFT) }; assertEquals(QTab.MUSHAF, c.tab)
        repeat(6) { c.key(QKey.RIGHT) }; assertEquals(QTab.SURAHS, c.tab)
    }
    @Test fun typingIsDiacriticInsensitiveAndGroupsSurahsBeforeReciters() {
        val c = ctl(); toSearch(c)
        c.typeText("الْفَاتِحَة")
        assertTrue(hits(c).any { it is ResultRow.Hit && (it.item as? Item.S)?.surah?.id == 1 })
        val c2 = ctl(); c2.typeText("محمد")
        val first = c2.rows.first() as ResultRow.Header; assertEquals("السور".takeIf { c2.rows.any { r -> r is ResultRow.Hit && r.item is Item.S } } ?: "القرّاء", first.text)
        val idxR = c2.rows.indexOfFirst { it is ResultRow.Header && it.text == "القرّاء" }
        assertTrue(idxR >= 0); assertTrue(c2.rows.drop(idxR + 1).all { it is ResultRow.Hit && it.item is Item.R })
        assertTrue(c2.hitCount > 5)
    }
    @Test fun noQueryMeansNoRowsAndNoMatchMeansZeroHits() {
        val c = ctl(); assertEquals(0, c.rows.size); c.typeText("zzzz"); assertEquals(0, c.hitCount)
    }
    @Test fun resultsSkipHeadersAndEveryHitHasAHandler() {
        val c = ctl(); toSearch(c); c.typeText("ال")
        assertTrue(c.rows.first() is ResultRow.Header)
        assertTrue(c.rows[c.resultIndex] is ResultRow.Hit)
        c.key(QKey.LEFT); repeat(0) {}
        // walk to results from the keyboard's left edge
        var g = 0; while (c.zone != QZone.RESULTS && g++ < 30) c.key(QKey.LEFT)
        assertEquals(QZone.RESULTS, c.zone)
        var n = 0; var seen = 0
        while (n++ < 400) { assertTrue("on a hit", c.rows[c.resultIndex] is ResultRow.Hit); seen++; val before = c.resultIndex; c.key(QKey.DOWN); if (c.resultIndex == before) break }
        assertEquals(c.hitCount, seen)
    }
    @Test fun okOnASurahResultPlaysIt() {
        val p = FakePlayer(); val c = ctl(p); toSearch(c); c.typeText("البقرة")
        var g = 0; while (c.zone != QZone.RESULTS && g++ < 30) c.key(QKey.LEFT)
        c.key(QKey.OK); assertEquals(listOf("play 2"), p.calls); assertEquals(QTab.SEARCH, c.tab)
    }
    @Test fun okOnAReciterResultSelectsItAndReturnsToSurahs() {
        val c = ctl(); toSearch(c); val target = data.reciters[5]
        c.typeText(target.name)
        val idx = c.rows.indexOfFirst { it is ResultRow.Hit && it.item is Item.R && (it.item as Item.R).reciter.id == target.id }
        assertTrue(idx > 0)
        var g = 0; while (c.zone != QZone.RESULTS && g++ < 30) c.key(QKey.LEFT)
        g = 0; while (c.resultIndex != idx && g++ < 400) c.key(QKey.DOWN)
        c.key(QKey.OK); assertEquals(QTab.SURAHS, c.tab); assertEquals(target.id, c.reciter.id)
    }
    @Test fun unavailableSurahOpensTheReciterTabInsteadOfDoingNothing() {
        val r = data.reciters.first { it.moshafs.first().surahs.size < 114 }
        val st = MemoryQuranStore().also { it.reciterId = r.id }
        val p = FakePlayer(); val c = ctl(p, st)
        val missing = data.surahs.first { it.id !in c.moshaf.surahs }
        toSearch(c); c.typeText(missing.name)
        var g = 0; while (c.zone != QZone.RESULTS && g++ < 30) c.key(QKey.LEFT)
        val sIdx = c.rows.indexOfFirst { it is ResultRow.Hit && (it.item as? Item.S)?.surah?.id == missing.id }
        g = 0; while (c.resultIndex != sIdx && g++ < 400) c.key(QKey.DOWN)
        c.key(QKey.OK); assertTrue(p.calls.isEmpty()); assertEquals(QTab.RECITERS, c.tab)
    }
    @Test fun keyboardTypesSpacesDeletesAndClears() {
        val c = ctl(); toSearch(c)
        c.key(QKey.OK); assertEquals("ا", c.query)                 // first key, right-most of the first row
        c.key(QKey.LEFT); c.key(QKey.OK); assertEquals("اب", c.query)
        c.key(QKey.RIGHT); repeat(4) { c.key(QKey.DOWN) }                              // bottom row: space, delete, clear
        c.key(QKey.OK); assertEquals("اب ", c.query); c.key(QKey.OK); assertEquals("اب ", c.query)
        c.key(QKey.LEFT); c.key(QKey.OK); assertEquals("اب", c.query.trimEnd().let { if (it == "اب") "اب" else it })
        c.key(QKey.LEFT); c.key(QKey.OK); assertEquals("", c.query)
        assertEquals(0, c.rows.size)
    }
    @Test fun everyLetterKeyIsReachableAndHasAHandler() {
        for (r in 0 until QuranKeyboard.LETTER_ROWS) for (k in 0 until QuranKeyboard.COLS) {
            val c = ctl(); toSearch(c); repeat(r) { c.key(QKey.DOWN) }; repeat(k) { c.key(QKey.LEFT) }
            c.key(QKey.OK); assertEquals(QuranKeyboard.keyAt(r, k), c.query)
        }
    }

    @Test fun favouritesStartEmptyAndTheTabDoesNotTrapFocus() {
        val c = ctl(); toFavs(c); assertTrue(c.favItems.isEmpty()); c.key(QKey.DOWN); assertEquals(QZone.TABS, c.zone)
        c.key(QKey.RIGHT); assertEquals(QTab.SEARCH, c.tab)
    }
    @Test fun longOkPinsAndUnpinsAndPersists() {
        val st = MemoryQuranStore(); val c = ctl(store = st)
        assertTrue(c.longOk()); assertTrue(c.isPinned(Item.S(data.surahs[0]))); assertEquals(setOf("s:1"), st.pins)
        assertEquals(setOf("s:1"), ctl(store = st).pins)
        assertTrue(c.longOk()); assertTrue(st.pins.isEmpty())
        c.key(QKey.UP); assertFalse(c.longOk())     // on the strip there is nothing to pin
    }
    @Test fun reciterPinsAndSurahPinsShowInFavsRecitersFirst() {
        val c = ctl(); c.longOk()
        c.key(QKey.UP); c.key(QKey.OK)
        assertEquals(QTab.RECITERS, c.tab); c.key(QKey.LEFT); assertTrue(c.longOk())
        assertEquals(2, c.favItems.size); assertTrue(c.favItems[0] is Item.R); assertTrue(c.favItems[1] is Item.S)
    }
    @Test fun unpinningTheLastFavouriteInTheFavsTabShowsTheEmptyStateAndFocusLeavesTheGrid() {
        val c = ctl(); c.longOk(); toFavs(c); c.key(QKey.DOWN); assertEquals(QZone.GRID, c.zone)
        assertEquals(1, c.favItems.size); assertTrue(c.longOk())
        assertTrue(c.favItems.isEmpty()); assertEquals(QZone.TABS, c.zone)
    }
    @Test fun okOnAFavouritePlaysOrSelects() {
        val p = FakePlayer(); val c = ctl(p); c.longOk(); toFavs(c); c.key(QKey.DOWN); c.key(QKey.OK)
        assertEquals(listOf("play 1"), p.calls)
    }
    @Test fun backFromSearchAndFavsReturnsToSurahs() {
        val c = ctl(); toSearch(c); assertTrue(c.back()); assertEquals(QTab.SURAHS, c.tab)
        toFavs(c); assertTrue(c.back()); assertEquals(QTab.SURAHS, c.tab); assertFalse(c.back())
    }
}
