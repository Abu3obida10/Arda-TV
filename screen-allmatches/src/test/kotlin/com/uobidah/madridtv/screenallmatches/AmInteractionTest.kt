package com.uobidah.madridtv.screenallmatches

import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every control is pressed here and the effect is asserted: a state, a callback, or the view tree. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmInteractionTest {
    private val d = Harness.tv

    private fun press(s: AllMatchesScreen, tag: String) {
        val v = Harness.byTag<View>(s, tag)
        assertNotNull("no control tagged $tag", v)
        v!!.performClick()
        Harness.settle(s, d)
    }

    private fun cards(s: AllMatchesScreen) = Harness.byPrefix(s, "card:")

    private companion object {
        /** The two scorers of m3, which is finished 2-2: one goal a side. */
        const val RASHFORD = "\u0645\u0627\u0631\u0643\u0648\u0633 \u0631\u0627\u0634\u0641\u0648\u0631\u062F"
        const val SALAH = "\u0645\u062D\u0645\u062F \u0635\u0644\u0627\u062D"
        /** m1's disallowed goal. It is not a goal, so it is never drawn. */
        const val CANCELLED = "\u0645\u0644\u063A\u0649"
    }

    @Test fun eachTabShowsItsOwnDay() {
        val s = Harness.screen(d)
        assertEquals(Samples.drawn(Samples.TODAY), cards(s).size)
        val expected = listOf(
            AmTab.TOMORROW to 6,
            AmTab.YESTERDAY to 6,
            AmTab.TWO_DAYS_AGO to 0,
            AmTab.SCHEDULE to 24
        )
        for ((tab, drawn) in expected) {
            press(s, "tab:${tab.name}")
            assertEquals(tab, s.currentState.tab)
            assertEquals("$tab draws $drawn matches", drawn, cards(s).size)
        }
    }

    @Test fun aTabWithNoDataSaysSoInsteadOfShowingNothing() {
        val s = Harness.screen(d)
        press(s, "tab:${AmTab.TWO_DAYS_AGO.name}")
        assertTrue(cards(s).isEmpty())
        val empty = Harness.byTag<View>(s, "empty")
        assertNotNull("an empty day says so", empty)
        assertTrue(Harness.texts(s).contains(s.context.getString(R.string.am_empty_day)))
    }

    @Test fun eachDirectionChipChangesTheTreeAndTellsTheHost() {
        val s = Harness.screen(d)
        val chosen = mutableListOf<AmLayout>()
        s.listener = Harness.listener(onLayout = { chosen += it })
        press(s, "dir:${AmLayout.GRID.name}")
        assertEquals("the chosen chip does not fire again", emptyList<AmLayout>(), chosen)
        for (l in listOf(AmLayout.LIST, AmLayout.COMPACT, AmLayout.GRID)) {
            press(s, "dir:${l.name}")
            assertEquals(l, s.currentState.layout)
            assertNotNull("the body is rebuilt for ${l.name}", Harness.byTag<View>(s, "layout:${l.name}"))
            assertEquals("every direction draws the same matches", Samples.drawn(Samples.TODAY), cards(s).size)
        }
        assertEquals(listOf(AmLayout.LIST, AmLayout.COMPACT, AmLayout.GRID), chosen)
    }

    @Test fun theGridPutsTwoCardsOnOneLineAndTheOthersDoNot() {
        val s = Harness.screen(d, AmLayout.GRID)
        fun linesWithTwoCards(): Int {
            var n = 0
            Harness.walk(s) { v ->
                if (v is LinearLayout && v.orientation == LinearLayout.HORIZONTAL &&
                    (0 until v.childCount).count { (v.getChildAt(it).tag as? String)?.startsWith("card:") == true } >= 2
                ) n++
            }
            return n
        }
        assertTrue("the grid pairs cards", linesWithTwoCards() >= 1)
        press(s, "dir:${AmLayout.LIST.name}")
        assertEquals("the list is one per line", 0, linesWithTwoCards())
        press(s, "dir:${AmLayout.COMPACT.name}")
        assertEquals(0, linesWithTwoCards())
    }

    @Test fun theFavouritesChipFiltersAndUnfilters() {
        val s = Harness.screen(d)
        press(s, "fav")
        assertTrue(s.currentState.favouritesOnly)
        assertEquals(listOf("m1", "m2", "m3"), cards(s).map { (it.tag as String).removePrefix("card:") })
        assertTrue(Harness.texts(s).contains("الأهلي"))
        assertFalse("بيراميدز is not a favourite", Harness.texts(s).contains("بيراميدز"))
        press(s, "fav")
        assertFalse(s.currentState.favouritesOnly)
        assertEquals(Samples.drawn(Samples.TODAY), cards(s).size)
    }

    @Test fun theFilterSaysWhenNothingIsFavourite() {
        val s = Harness.screen(d)
        press(s, "tab:${AmTab.TWO_DAYS_AGO.name}")
        press(s, "fav")
        assertTrue(Harness.texts(s).contains(s.context.getString(R.string.am_empty_fav)))
    }

    @Test fun eachStarTogglesItsOwnSlug() {
        val s = Harness.screen(d)
        val slugs = mutableListOf<String>()
        s.listener = Harness.listener(onFav = { slugs += it })
        press(s, "star:home:m1")
        press(s, "star:away:m1")
        assertEquals(listOf("al-ahly", "zamalek"), slugs)
    }

    @Test fun pressingACardHandsOverTheKeyAndTheCard() {
        for (l in AmLayout.values()) {
            val s = Harness.screen(d, l)
            var got: Pair<String, String>? = null
            s.listener = Harness.listener(onOpen = { key, card -> got = key to card.matchKey })
            press(s, "card:m3")
            assertEquals("$l", "m3" to "m3", got)
        }
    }

    @Test fun theBackChipLeavesTheScreenAtTheFirstLevel() {
        val s = Harness.screen(d)
        var exits = 0
        s.listener = Harness.listener(onExit = { exits++ })
        press(s, "back")
        assertEquals(1, exits)
    }

    @Test fun backTurnsOffTheFilterThenGoesToTodayThenLeaves() {
        val s = Harness.screen(d)
        var exits = 0
        s.listener = Harness.listener(onExit = { exits++ })
        press(s, "tab:${AmTab.SCHEDULE.name}")
        press(s, "fav")
        press(s, "back")
        assertFalse(s.currentState.favouritesOnly)
        assertEquals(AmTab.SCHEDULE, s.currentState.tab)
        assertEquals(0, exits)
        press(s, "back")
        assertEquals(AmTab.TODAY, s.currentState.tab)
        assertEquals(0, exits)
        press(s, "back")
        assertEquals(1, exits)
    }

    @Test fun theBackKeyIsHandledTheSameWay() {
        val s = Harness.screen(d)
        var exits = 0
        s.listener = Harness.listener(onExit = { exits++ })
        press(s, "tab:${AmTab.TOMORROW.name}")
        assertTrue(s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)))
        assertTrue(s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
        assertEquals(AmTab.TODAY, s.currentState.tab)
        assertEquals(0, exits)
        assertTrue(s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)))
        assertFalse("at the first level the host is told to leave", s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
        assertEquals(1, exits)
    }

    @Test fun everyControlTakesFocusForTheDpad() {
        val s = Harness.screen(d)
        Harness.allowFocus(s)
        val tags = mutableListOf("back", "fav", "card:m1")
        tags += AmTab.values().map { "tab:${it.name}" }
        tags += AmLayout.values().map { "dir:${it.name}" }
        for (tag in tags) {
            val v = Harness.byTag<View>(s, tag)
            assertNotNull(tag, v)
            assertTrue("$tag is focusable", v!!.isFocusable)
            assertTrue("$tag takes focus", v.requestFocus())
        }
    }

    @Test fun dpadCentreOnAFocusedChipActivatesIt() {
        val s = Harness.screen(d)
        Harness.allowFocus(s)
        val chip = Harness.byTag<View>(s, "dir:${AmLayout.LIST.name}")
        assertNotNull(chip)
        assertTrue(chip!!.requestFocus())
        chip.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        chip.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
        Harness.settle(s, d)
        assertEquals(AmLayout.LIST, s.currentState.layout)
    }

    @Test fun dpadCentreOnAFocusedCardOpensTheMatch() {
        val s = Harness.screen(d)
        Harness.allowFocus(s)
        var opened: String? = null
        s.listener = Harness.listener(onOpen = { key, _ -> opened = key })
        val card = Harness.byTag<View>(s, "card:m2")
        assertNotNull(card)
        assertTrue(card!!.requestFocus())
        card.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        card.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals("m2", opened)
    }

    @Test fun theHeaderSaysTheDayTheCountAndWhereYouAre() {
        val s = Harness.screen(d)
        val title = Harness.byTag<View>(s, "title")
        assertNotNull(title)
        assertTrue(Harness.texts(s).contains(s.context.getString(R.string.am_title)))
        assertTrue(Harness.texts(s).contains("6 مباريات"))
        // The date block is one of the strings that is Arabic-Indic, so it is proved on the ٤ and the ٢, never on a
        // digit that looks the same in both forms.
        val subtitle = Harness.texts(s).firstOrNull { it.contains("\u0664/\u0661\u0662") }
        assertNotNull("the subtitle names the weekday and the Arabic-Indic date: ${Harness.texts(s)}", subtitle)
        assertTrue("the subtitle does not name the weekday: $subtitle", subtitle!!.length > "\u0664/\u0661\u0662".length)
        assertTrue("the date block is still Latin: ${Harness.texts(s)}", Harness.texts(s).none { it.contains("4/12") })
        press(s, "tab:${AmTab.SCHEDULE.name}")
        assertTrue(Harness.texts(s).contains(s.context.getString(R.string.am_subtitle_schedule)))
    }

    /** The number a pill carries, by tag: the kickoff for a match that has not started, the minute for a live one. */
    private fun pillNumber(s: AllMatchesScreen, key: String): String {
        val card = cards(s).firstOrNull { it.tag == "card:$key" } ?: error("no card $key")
        val n = Harness.byTag<android.widget.TextView>(card, "kickoff") ?: error("no pill number on $key: ${Harness.texts(card)}")
        return n.text.toString()
    }

    private fun hasArabicIndic(t: String) = t.any { it in '\u0660'..'\u0669' }

    @Test fun aLivePillsMinuteIsLatin() {
        // m1 is live. The score on the same line is Latin and the scorer minutes under it are Latin, so the minute is
        // Latin too: one quantity, one form.
        val t = pillNumber(Harness.screen(d), "m1")
        assertFalse("the live minute is Arabic-Indic: $t", hasArabicIndic(t))
        assertTrue("the live minute is not a Latin minute: $t", t.matches(Regex("[0-9]+(\\+[0-9]+)?'")))
    }

    @Test fun aNotStartedPillsKickoffIsArabicIndic() {
        // m2 has not started. A kickoff is a wall-clock time and this screen writes it in Arabic-Indic.
        val t = pillNumber(Harness.screen(d), "m2")
        assertTrue("the kickoff is not Arabic-Indic: $t", hasArabicIndic(t))
        assertFalse("the kickoff is Latin: $t", t.matches(Regex("[0-9]+:[0-9]+")))
    }

    @Test fun everyCardCarriesItsPill() {
        val s = Harness.screen(d)
        for (card in cards(s)) assertNotNull("a card without its pill", Harness.byTag<View>(card, "pill"))
        assertEquals(6, cards(s).count { Harness.byTag<View>(it, "pill") != null })
        press(s, "tab:${AmTab.SCHEDULE.name}")
        val badges = cards(s).mapNotNull { Harness.byTag<View>(it, "badge") }.map { (it as android.widget.TextView).text.toString() }.distinct()
        assertTrue("the schedule mixes days: $badges", badges.size >= 3)
        assertTrue(badges.contains(s.context.getString(R.string.am_tab_today)))
        assertTrue(badges.contains(s.context.getString(R.string.am_tab_yesterday)))
    }

    @Test fun theTabsAndChipsCannotScrollAway() {
        val s = Harness.screen(d, AmLayout.LIST)
        val pinned = Harness.byTag<View>(s, "pinned")
        val scroll = Harness.byTag<View>(s, "scroll") as android.widget.ScrollView
        assertNotNull(pinned)
        assertFalse("the bar is not inside the scroller", inside(pinned!!, scroll))
        assertFalse("no scrollbar", scroll.isVerticalScrollBarEnabled)
        val before = Harness.absRect(pinned, s)
        scroll.scrollTo(0, 300)
        Harness.idle()
        assertEquals(before, Harness.absRect(pinned, s))
        assertTrue("the list did scroll", scroll.scrollY > 0)
    }

    private fun inside(v: View, ancestor: View): Boolean {
        var p: View? = v
        while (p != null) { if (p === ancestor) return true; p = p.parent as? View }
        return false
    }

    /**
     * Inverted on 2026-12-05, not deleted and not weakened. Until that morning the rule was that this screen draws no
     * scorer and this test held it. Mostafa asked by voice note for the scorers on every match card and every row, and
     * 0001 is the patch that draws them, so the expectation now runs the other way. The other half of the same
     * instruction is guarded here too: a match with no goals draws no scorer line, and no word of ours stands in for
     * a goal the feed did not report. Every form is checked, COMPACT included: it grows a line for the scorers rather
     * than leaving the goals out, because every form is reachable from the direction chips on his own television.
     */
    @Test fun everyRowShowsItsScorersAndAMatchWithNoGoalsShowsNoLine() {
        for (l in AmLayout.values()) {
            val s = Harness.screen(d, l)
            // m3 is finished, 2-2, one goal a side, so each name fits a card half and which side it lands on is the point.
            val finished = Harness.byTag<View>(s, "card:m3") ?: error("$l has no card m3")
            val home = Harness.byTag<TextView>(finished, "scorers:home")
            val away = Harness.byTag<TextView>(finished, "scorers:away")
            assertNotNull("$l draws no home scorer line on a finished match", home)
            assertNotNull("$l draws no away scorer line on a finished match", away)
            assertTrue("$l: the home line is not the home side's scorer: ${home!!.text}",
                home.text.toString().contains(RASHFORD))
            assertTrue("$l: the away line is not the away side's scorer: ${away!!.text}",
                away.text.toString().contains(SALAH))
            val mid = Harness.absRect(finished, s).let { (it.left + it.right) / 2 }
            assertTrue("$l put the home scorers on the away half",
                Harness.absRect(home, s).let { (it.left + it.right) / 2 } > mid)
            assertTrue("$l put the away scorers on the home half",
                Harness.absRect(away, s).let { (it.left + it.right) / 2 } < mid)
            // m1 is live with goals on both sides. Whatever fits on the line, it is a whole reading of the goals.
            val withGoals = Harness.byTag<View>(s, "card:m1") ?: error("$l has no card m1")
            val line = Harness.byTag<TextView>(withGoals, "scorers:home")
            assertNotNull("$l draws no scorer line on a match with goals", line)
            assertTrue("$l drew an empty scorer line", line!!.text.toString().isNotEmpty())
            assertTrue("$l drew a disallowed goal", Harness.texts(s).none { it.contains(CANCELLED) })
            // m2 has not started and has no goals: the line is absent, not empty, and nothing of ours fills it.
            val none = Harness.byTag<View>(s, "card:m2") ?: error("$l has no card m2")
            assertTrue("$l drew a scorer line on a match with no goals", Harness.byPrefix(none, "scorers").isEmpty())
        }
    }

    @Test fun theMoreCountCarriesTheBidiMark() {
        val s = Harness.screen(d)
        var seen = 0
        Harness.walk(s) { v ->
            if (v.tag == "more" && v is android.widget.TextView) {
                seen++
                assertTrue(v.text.toString(), v.text.toString().startsWith("\u200E+"))
            }
        }
        assertTrue("m1 has three broadcast lines, so +2", seen >= 1)
    }

    @Test fun homeIsDrawnToTheRightOfAwayInEveryDirection() {
        for (l in AmLayout.values()) {
            val s = Harness.screen(d, l)
            val card = Harness.byTag<View>(s, "card:m1")
            assertNotNull("$l has no card", card)
            val home = Harness.byTag<View>(card!!, "name:home")
            val away = Harness.byTag<View>(card, "name:away")
            assertNotNull("$l home", home); assertNotNull("$l away", away)
            val h = Harness.absRect(home!!, s)
            val a = Harness.absRect(away!!, s)
            assertTrue("$l: home starts at ${h.left}, away at ${a.left}", h.left > a.left)
        }
    }

    @Test fun theScoreSitsNextToItsOwnTeamNotInTheMiddle() {
        for (l in AmLayout.values()) {
            val s = Harness.screen(d, l)
            val card = Harness.byTag<View>(s, "card:m1")!!
            val hs = Harness.byTag<View>(card, "score:home")!!
            val as_ = Harness.byTag<View>(card, "score:away")!!
            val hn = Harness.byTag<View>(card, "name:home")!!
            val an = Harness.byTag<View>(card, "name:away")!!
            assertEquals("$l home score is 5", "5", (hs as android.widget.TextView).text.toString())
            assertEquals("$l away score is 4", "4", (as_ as android.widget.TextView).text.toString())
            assertTrue("$l: the home score is nearer the home name than the away name",
                Math.abs(Harness.absRect(hs, s).left - Harness.absRect(hn, s).left) < Math.abs(Harness.absRect(hs, s).left - Harness.absRect(an, s).left))
        }
    }

    @Test fun anUnknownTeamIsWordsOnlyWithNoStarAndNoScore() {
        val s = Harness.screen(d)
        val card = Harness.byTag<View>(s, "card:m6")!!
        val home = Harness.byTag<View>(card, "name:home") as android.widget.TextView
        assertEquals(s.context.getString(R.string.am_absent), home.text.toString())
        assertNull(Harness.byTag<View>(card, "star:home:m6"))
        assertNull(Harness.byTag<View>(card, "score:home"))
        assertNotNull("the known side still has its name", Harness.byTag<View>(card, "name:away"))
    }

    private fun assertNull(v: Any?) = org.junit.Assert.assertNull(v)
}
