package com.uobidah.madridtv.quran

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class QuranLogicTest {
    private val assets = File("src/main/assets/quran")
    private val data by lazy { QuranParser.parse(File(assets, "suwar.json").readText(), File(assets, "reciters.json").readText()) }
    private fun ctl(p: FakePlayer = FakePlayer(), store: QuranStore = MemoryQuranStore()) = QuranController(data, store, p)

    @Test fun dataIsComplete() {
        assertEquals(114, data.surahs.size)
        assertEquals((1..114).toList(), data.surahs.map { it.id })
        assertEquals(604, data.surahs.last().endPage)
        assertTrue(data.reciters.size > 200)
        assertTrue(data.reciters.all { r -> r.moshafs.all { it.server.startsWith("https://") } })
    }
    @Test fun audioUrlPadsTheSurahNumber() {
        val m = data.reciters.first().moshafs.first()
        assertTrue(m.audioUrl(7).endsWith("/007.mp3")); assertTrue(m.audioUrl(114).endsWith("/114.mp3"))
        assertFalse(m.audioUrl(7).contains("//007"))
    }
    @Test fun everySurahPageRangeAscendsAndSurahsRunInOrder() {
        for (s in data.surahs) assertTrue("surah ${s.id}: ${s.startPage} <= ${s.endPage}", s.startPage <= s.endPage)
        for (i in 1 until data.surahs.size) assertTrue("surah ${data.surahs[i].id} starts before the one before it", data.surahs[i].startPage >= data.surahs[i - 1].startPage)
        assertEquals(1, data.surahs.first().startPage); assertEquals(604, data.surahs.last().endPage)
        assertTrue(data.surahs.count { it.startPage < it.endPage } > 80)
    }
    @Test fun initialKeepsTheHamzaOrMaddaItStartsWith() {
        fun r(n: String) = Reciter(1, n, emptyList())
        assertEquals("إ", r("إبراهيم الأخضر").initials); assertEquals("أ", r("أكرم").initials)
        assertEquals("آ", r("آدم").initials); assertEquals("ا", r("احمد").initials)
        assertEquals(4, listOf("إ", "أ", "آ", "ا").toSet().size)
    }
    @Test fun toneNeverRepeatsAmongEightNeighboursAndEveryVisiblePageIsAllDifferent() {
        assertTrue(data.reciters.all { data.tone(it) in 0..7 })
        for (top in 0..(data.reciters.size / 4 - 2)) {
            val page = data.reciters.subList(top * 4, minOf(data.reciters.size, top * 4 + 8)).map { data.tone(it) }
            assertEquals("page at row $top: $page", page.size, page.toSet().size)
        }
        assertEquals(data.tone(data.reciters[3]), data.tone(data.reciters[3]))
    }
    @Test fun initialsAreTheFirstLetterOfTheFirstWordAndDifferPerName() {
        fun r(n: String) = Reciter(1, n, emptyList())
        assertEquals("أ", r("أكرم العلاقمي").initials); assertEquals("م", r("محمد الحديدان").initials)
        assertEquals("ع", r("عبد الباسط").initials); assertEquals("م", r("ماهر المعيقلي").initials)
        assertTrue(data.reciters.map { it.initials }.all { it.length == 1 && it != " " })
        assertTrue(data.reciters.map { it.initials }.toSet().size > 15)
    }
    @Test fun shortRiwayaDropsTheRecordingKind() { assertEquals("حفص عن عاصم", QuranParser.shortRiwaya("حفص عن عاصم - مرتل")) }

    @Test fun okOnASurahPlaysItAndQueuesTheRest() {
        val p = FakePlayer(); val c = ctl(p)
        c.key(QKey.OK)
        assertEquals(listOf("play 1"), p.calls)
        assertTrue(c.playerActive)
        assertEquals(1, c.state.request!!.surahNumber)
        assertEquals(data.reciters.first().name, c.state.request!!.reciterName)
    }
    @Test fun rtlColumnsRightKeyGoesToTheLowerColumn() {
        val c = ctl(); c.key(QKey.LEFT); assertEquals(1, c.surahIndex)
        c.key(QKey.RIGHT); assertEquals(0, c.surahIndex)
        c.key(QKey.RIGHT); assertEquals(0, c.surahIndex)
    }
    @Test fun gridScrollsAndReachesTheLastSurahWithItsRowVisible() {
        val c = ctl(); repeat(60) { c.key(QKey.DOWN) }
        val last = c.availableSurahs.size - 1
        assertEquals(last / 3, c.surahIndex / 3)
        assertTrue(c.surahIndex / 3 in c.surahTop until c.surahTop + QuranController.SURAH_ROWS)
    }
    @Test fun stripOpensRecitersAndPickingOneReturnsWithThatReciter() {
        val c = ctl(); c.key(QKey.UP); assertEquals(QZone.STRIP, c.zone)
        c.key(QKey.OK); assertEquals(QTab.RECITERS, c.tab)
        c.key(QKey.LEFT); c.key(QKey.OK)
        assertEquals(QTab.SURAHS, c.tab); assertEquals(data.reciters[1].id, c.reciter.id)
    }
    @Test fun backFromRecitersReturnsAndBackFromSurahsIsNotUsed() {
        val c = ctl(); c.key(QKey.UP); c.key(QKey.UP); c.key(QKey.LEFT)   // tabs: recitersTab
        assertEquals(QTab.RECITERS, c.tab)
        assertTrue(c.back()); assertEquals(QTab.SURAHS, c.tab)
        assertFalse(c.back())
    }
    @Test fun moshafChipCyclesOnlyWhenThereIsAChoiceAndFiltersTheSurahList() {
        val r = data.reciters.first { it.moshafs.size > 1 }
        val store = MemoryQuranStore().also { it.reciterId = r.id }
        val c = ctl(store = store); assertTrue(c.hasMoshafChoice)
        c.key(QKey.UP); c.key(QKey.LEFT); assertEquals(1, c.stripIndex)
        val before = c.moshaf.id; c.key(QKey.OK); assertNotEquals(before, c.moshaf.id)
        assertTrue(c.availableSurahs.all { it.id in c.moshaf.surahs })
        assertEquals(c.moshaf.id, store.moshafId)
        val single = ctl(); single.key(QKey.UP); single.key(QKey.LEFT); assertEquals(0, single.stripIndex)
    }
    @Test fun playerZoneControlsAllReachThePlayer() {
        val p = FakePlayer(); val c = ctl(p); c.key(QKey.OK)
        repeat(3) { c.key(QKey.UP) }   // grid row 0 -> strip -> tabs -> bar (wraps)
        assertEquals(QZone.PLAYER, c.zone); assertEquals(1, c.playerIndex)
        c.key(QKey.OK); assertEquals(PlayStatus.PAUSED, c.state.status)
        c.key(QKey.RIGHT); c.key(QKey.OK)       // prev (right-most)
        c.key(QKey.LEFT); c.key(QKey.LEFT); c.key(QKey.OK)  // next
        c.key(QKey.LEFT); c.key(QKey.OK)        // speed
        c.key(QKey.LEFT); c.key(QKey.OK)        // repeat
        assertEquals(listOf("play 1", "toggle", "prev", "next", "speed 1.25", "repeat true"), p.calls)
        c.key(QKey.UP); assertEquals(QZone.GRID, c.zone)
    }
    @Test fun barIsAlsoReachedByDownFromTheLastRowAndLeavesByDownToTabs() {
        val p = FakePlayer(); val c = ctl(p); c.key(QKey.OK)
        var g = 0; while (c.zone != QZone.PLAYER && g++ < 80) c.key(QKey.DOWN)
        assertEquals(QZone.PLAYER, c.zone); assertEquals(c.surahRows - 1, c.surahIndex / 3)
        c.key(QKey.DOWN); assertEquals(QZone.TABS, c.zone)
    }
    @Test fun noBarFocusWhenNothingPlays() { val c = ctl(); repeat(40) { c.key(QKey.DOWN) }; assertNotEquals(QZone.PLAYER, c.zone) }
    @Test fun mediaKeysWorkAnywhere() {
        val p = FakePlayer(); val c = ctl(p); c.key(QKey.OK)
        assertTrue(c.media("forward")); assertTrue(c.media("rewind")); assertTrue(c.media("toggle")); assertFalse(c.media("x"))
        assertEquals(listOf("play 1", "seek 10000", "seek -10000", "toggle"), p.calls)
    }
    @Test fun lastChoicesAreRestored() {
        val s = MemoryQuranStore(); val c = ctl(store = s); c.key(QKey.LEFT); c.key(QKey.DOWN); c.key(QKey.OK)
        val c2 = ctl(store = s)
        assertEquals(c.state.request!!.surahNumber, c2.availableSurahs[c2.surahIndex].id)
    }
    @Test fun playingMarkersFollowTheState() {
        val p = FakePlayer(); val c = ctl(p); c.key(QKey.OK)
        assertTrue(c.isPlayingSurah(data.surahs[0])); assertTrue(c.isPlayingReciter(c.reciter))
        c.key(QKey.DOWN); c.key(QKey.DOWN); c.key(QKey.DOWN); c.key(QKey.DOWN); c.key(QKey.DOWN); c.key(QKey.DOWN)
        c.key(QKey.OK); assertFalse(c.isPlayingSurah(data.surahs[0]))
    }
}
