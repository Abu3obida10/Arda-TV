package com.uobidah.madridtv.screensearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Where the remote can go and what a press does. The rules are all in [SearchController], so they are checked here
 * without a screen, a device or a drawing pass.
 */
class SearchControllerTest {

    private val data = Samples.data()
    private fun start() = SearchController.initial(data, Samples.now)

    private fun move(s: SearchState, dx: Int, dy: Int) = SearchController.move(s, dx, dy)

    @Test fun theScreenOpensOnAnswersNotOnAnEmptyField() {
        val s = start()
        assertEquals(SearchZone.RESULTS, s.zone)
        assertFalse(s.loading)
        assertTrue(s.results.isNotEmpty())
        assertTrue(s.chips.isNotEmpty())
    }

    @Test fun downWalksTheListAndStopsAtTheLastRow() {
        var s = start()
        s = move(s, 0, 1)
        assertEquals(1, s.resultIndex)
        repeat(s.results.size + 5) { s = move(s, 0, 1) }
        assertEquals(s.results.size - 1, s.resultIndex)
    }

    @Test fun upFromTheFirstRowGoesToTheChips() {
        var s = start()
        s = move(s, 0, -1)
        assertEquals(SearchZone.CHIPS, s.zone)
        s = move(s, 0, -1)
        assertEquals(SearchZone.BAR, s.zone)
        s = move(s, 0, 1)
        assertEquals(SearchZone.CHIPS, s.zone)
        s = move(s, 0, 1)
        assertEquals(SearchZone.RESULTS, s.zone)
    }

    @Test fun theBarIsWalkedRightToLeft() {
        var s = start().copy(zone = SearchZone.BAR, barIndex = 0)
        // A step to the physical left is one index on, because the row is drawn right to left.
        s = move(s, -1, 0)
        assertEquals(1, s.barIndex)
        s = move(s, 1, 0)
        assertEquals(0, s.barIndex)
        s = move(s, 1, 0)
        assertEquals(0, s.barIndex)
    }

    @Test fun theBarEndsOnTheWayOut() {
        var s = start().copy(zone = SearchZone.BAR)
        repeat(10) { s = move(s, -1, 0) }
        assertEquals(s.backIndex, s.barIndex)
        val step = SearchController.select(s, data, Samples.now)
        assertEquals(SearchAction.Exit, step.action)
    }

    @Test fun aTabPressSwitchesTheListAndKeepsTheFocusOnTheBar() {
        var s = start().copy(zone = SearchZone.BAR, barIndex = SearchTab.CHANNELS.ordinal)
        s = SearchController.select(s, data, Samples.now).state
        assertEquals(SearchTab.CHANNELS, s.tab)
        assertEquals(SearchZone.BAR, s.zone)
        assertTrue(s.results.all { it is SearchResult.Channel })
    }

    @Test fun pressingAMatchAsksTheHostToOpenIt() {
        val s = start()
        val step = SearchController.select(s, data, Samples.now)
        assertTrue(step.action is SearchAction.OpenMatch)
        assertEquals("m-ahly", (step.action as SearchAction.OpenMatch).card.matchKey)
    }

    @Test fun pressingAnAppOrASettingAsksTheHostForThatOne() {
        val apps = SearchController.setTab(start(), SearchTab.APPS, data, Samples.now).let {
            SearchController.setQuery(it, "youtube", data, Samples.now)
        }
        val a = SearchController.select(apps, data, Samples.now).action
        assertTrue(a is SearchAction.OpenApp)
        assertEquals("YouTube", (a as SearchAction.OpenApp).app.label)

        val sets = SearchController.setTab(start(), SearchTab.SETTINGS, data, Samples.now).let {
            SearchController.setQuery(it, "الأذان", data, Samples.now)
        }
        val b = SearchController.select(sets, data, Samples.now).action
        assertTrue(b is SearchAction.OpenSetting)
        assertEquals("switch:prayer.adhan", (b as SearchAction.OpenSetting).key)
    }

    @Test fun pressingAChannelNarrowsTheListToItsMatches() {
        val s = SearchController.setTab(start(), SearchTab.CHANNELS, data, Samples.now).let {
            SearchController.setQuery(it, "بي ان سبورت 1", data, Samples.now)
        }
        val step = SearchController.select(s, data, Samples.now)
        assertNull(step.action)
        assertEquals("بي إن سبورت 1 HD", step.state.channel)
        assertTrue(step.state.results.all { it is SearchResult.Match })
        assertEquals(1, step.state.results.size)
    }

    @Test fun aChipSearchesWhatItSays() {
        var s = start().copy(zone = SearchZone.CHIPS, chipIndex = 1)
        val chip = s.chips[1]
        s = SearchController.select(s, data, Samples.now).state
        assertEquals(chip, s.query)
        assertEquals(SearchZone.RESULTS, s.zone)
        assertTrue(s.results.isNotEmpty())
    }

    @Test fun theLastChipOpensTheKeyboard() {
        var s = start().copy(zone = SearchZone.CHIPS)
        repeat(6) { s = move(s, -1, 0) }
        assertEquals(s.typeChipIndex, s.chipIndex)
        s = SearchController.select(s, data, Samples.now).state
        assertTrue(s.keyboard)
        assertEquals(SearchZone.KEYS, s.zone)
    }

    @Test fun typingNarrowsTheListAndTheKeyboardStaysOpen() {
        var s = start().copy(keyboard = true, zone = SearchZone.KEYS)
        // "ريال": ر, ي, ا, ل are all on the letter rows.
        for (ch in listOf("ر", "ي", "ا", "ل")) {
            val pos = SearchKeyboard.rows.withIndex().firstNotNullOf { (r, row) -> row.indexOf(ch).takeIf { it >= 0 }?.let { r to it } }
            s = s.copy(keyRow = pos.first, keyCol = pos.second)
            s = SearchController.select(s, data, Samples.now).state
        }
        assertEquals("ريال", s.query)
        assertTrue(s.keyboard)
        assertEquals(listOf("ريال مدريد - برشلونة"), s.results.map { it.title })
    }

    @Test fun theDoneKeyPutsTheKeyboardAwayAndKeepsTheQuery() {
        var s = start().copy(keyboard = true, zone = SearchZone.KEYS, keyRow = SearchKeyboard.commandRow, keyCol = SearchKeyboard.commands.indexOf(SearchKeyboard.DONE))
        s = SearchController.select(s, data, Samples.now).state
        assertFalse(s.keyboard)
        assertEquals(SearchZone.RESULTS, s.zone)
    }

    @Test fun theKeysAreWalkedWithFourArrowsAndNeverLeaveTheGrid() {
        var s = start().copy(keyboard = true, zone = SearchZone.KEYS, keyRow = 1, keyCol = 0)
        s = move(s, 0, 1)
        s = move(s, 0, 1)
        s = move(s, 0, 1)
        assertEquals(SearchKeyboard.commandRow, s.keyRow)
        s = move(s, -1, 0)
        assertTrue(s.keyCol <= SearchKeyboard.rowLength(s.keyRow) - 1)
        // A step right off the first column goes back to the answers, which sit to the right of the keyboard.
        s = s.copy(keyCol = 0)
        s = move(s, 1, 0)
        assertEquals(SearchZone.RESULTS, s.zone)
    }

    @Test fun backClosesTheKeyboardThenTheChannelThenTheQueryThenTheScreen() {
        var s = start().copy(keyboard = true)
        var step = SearchController.back(s, data, Samples.now)
        assertNotNull(step)
        assertFalse(step!!.state.keyboard)

        s = step.state.copy(channel = "بي إن سبورت 1 HD", query = "بي إن سبورت 1 HD")
        step = SearchController.back(s, data, Samples.now)
        assertNull(step!!.state.channel)
        assertEquals("", step.state.query)

        s = start().let { SearchController.setQuery(it, "الأهلي", data, Samples.now) }
        step = SearchController.back(s, data, Samples.now)
        assertEquals("", step!!.state.query)

        assertNull(SearchController.back(start(), data, Samples.now))
    }

    @Test fun theLastFiveSearchesAreRememberedNewestFirst() {
        var s = start()
        for (q in listOf("أ", "ب", "ج", "د", "ه", "و")) s = SearchController.remembered(s, q)
        assertEquals(listOf("و", "ه", "د", "ج", "ب"), s.recents)
        s = SearchController.remembered(s, "ج")
        assertEquals(listOf("ج", "و", "ه", "د", "ب"), s.recents)
    }

    @Test fun recentsComeFirstInTheChipRow() {
        val s = SearchController.initial(data, Samples.now, recents = listOf("مانشستر"))
        assertEquals("مانشستر", s.chips.first())
    }

    @Test fun theListNeverFocusesARowThatIsNotThere() {
        var s = start()
        repeat(5) { s = move(s, 0, 1) }
        s = SearchController.setQuery(s, "زززز", data, Samples.now)
        assertTrue(s.results.isEmpty())
        assertEquals(0, s.resultIndex)
    }

    @Test fun aFailedFixtureReadIsSaidOutLoudAndTheRestStillSearches() {
        val d = Samples.dataWithoutMatches()
        val s = SearchController.bind(SearchState(), d, Samples.now)
        assertEquals(SearchNotice.MATCHES_UNAVAILABLE, s.notice)
        val q = SearchController.setQuery(s, "التخطيط", d, Samples.now)
        assertTrue(q.results.any { it is SearchResult.Setting })
    }
}
