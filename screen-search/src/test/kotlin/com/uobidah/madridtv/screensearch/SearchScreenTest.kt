package com.uobidah.madridtv.screensearch

import android.view.KeyEvent
import android.view.View
import com.uobidah.madridtv.contracts.MatchCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The screen under a remote. Every press goes in as a key event, the same way it arrives on the TV, and the answer is
 * read back from what the screen did: the state it holds, the rows it drew, and the call it made to its host.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SearchScreenTest {

    private fun press(s: SearchScreen, key: Int) {
        s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        Harness.idle()
        Harness.allowFocus(s)
        Harness.relayout(s)
        s.takeFocus()
        Harness.idle()
    }

    private fun down(s: SearchScreen, times: Int = 1) = repeat(times) { press(s, KeyEvent.KEYCODE_DPAD_DOWN) }
    private fun up(s: SearchScreen, times: Int = 1) = repeat(times) { press(s, KeyEvent.KEYCODE_DPAD_UP) }
    private fun left(s: SearchScreen, times: Int = 1) = repeat(times) { press(s, KeyEvent.KEYCODE_DPAD_LEFT) }
    private fun enter(s: SearchScreen) = press(s, KeyEvent.KEYCODE_DPAD_CENTER)

    /** The focus must be on something the viewer can see, with a box on screen, after every single move. */
    private fun assertFocusVisible(s: View, where: String) {
        val f = Harness.focused(s)
        assertNotNull("$where: nothing holds the focus", f)
        val r = Harness.clipRect(f!!, s)
        assertTrue("$where: focused ${f.javaClass.simpleName} tag=${f.tag} is not visible, clip=$r", r.width() > 0 && r.height() > 0)
    }

    /** Walks the keyboard to one key with a bounded number of presses, so a broken walk fails instead of spinning. */
    private fun walkToKey(s: SearchScreen, row: Int, col: Int) {
        repeat(40) {
            val cur = (Harness.focused(s)?.tag as? String)?.removePrefix("key:")?.split(":") ?: return@repeat
            val r = cur.getOrNull(0)?.toIntOrNull() ?: return@repeat
            val c = cur.getOrNull(1)?.toIntOrNull() ?: return@repeat
            if (r == row && c == col) return
            when {
                r < row -> down(s)
                r > row -> up(s)
                c < col -> left(s)
                else -> press(s, KeyEvent.KEYCODE_DPAD_RIGHT)
            }
        }
        assertEquals("the remote could not walk to key:" + row + ":" + col, "key:" + row + ":" + col, Harness.focused(s)?.tag)
    }

    @Test fun theScreenOpensWithAnswersUnderTheFocus() {
        val s = Harness.screen(Harness.tv)
        assertFocusVisible(s, "open")
        assertEquals("result:0", Harness.focused(s)!!.tag)
        assertTrue("the screen opened with " + Harness.byPrefix(s, "result:").size + " answers", Harness.byPrefix(s, "result:").size >= 3)
        assertTrue(Harness.byPrefix(s, "tab:").size == 5)
        assertTrue(Harness.byPrefix(s, "chip:").size >= 2)
    }

    @Test fun theListScrollsUnderTheFocusAndTheFocusStaysOnScreen() {
        val s = Harness.screen(Harness.tv)
        repeat(30) {
            down(s)
            assertFocusVisible(s, "down")
        }
        val last = Harness.byPrefix(s, "result:").last()
        assertEquals(last.tag, Harness.focused(s)!!.tag)
    }

    @Test fun theRemoteWalksUpToTheBarAndTabsSwitchWithTheCentreKey() {
        val s = Harness.screen(Harness.tv)
        up(s, 2)
        assertFocusVisible(s, "bar")
        assertEquals("tab:ALL", Harness.focused(s)!!.tag)
        left(s, 2) // right to left: two steps left is the third tab
        assertFocusVisible(s, "bar move")
        assertEquals("tab:CHANNELS", Harness.focused(s)!!.tag)
        enter(s)
        assertFocusVisible(s, "after tab")
        assertEquals(SearchTab.CHANNELS, s.currentState.tab)
        assertTrue(Harness.byPrefix(s, "result:").isNotEmpty())
        assertTrue(s.currentState.results.all { it is SearchResult.Channel })
    }

    @Test fun aChipSearchesItsOwnWords() {
        val s = Harness.screen(Harness.tv)
        up(s) // from the answers to the chips
        assertFocusVisible(s, "chips")
        assertEquals("chip:0", Harness.focused(s)!!.tag)
        left(s)
        enter(s)
        assertFocusVisible(s, "after chip")
        assertEquals(s.currentState.chips[1], s.currentState.query)
        assertTrue(Harness.byPrefix(s, "result:").isNotEmpty())
    }

    @Test fun theCentreKeyOnAMatchAsksTheHostToOpenIt() {
        val rec = Harness.Recorder()
        val s = Harness.screen(Harness.tv, listener = rec)
        down(s)
        enter(s)
        val card: MatchCard? = rec.match
        assertNotNull("no match was opened", card)
        assertEquals(s.currentState.results[1].let { (it as SearchResult.Match).card.matchKey }, card!!.matchKey)
    }

    @Test fun theCentreKeyOnAnAppOrASettingAsksTheHostForThatOne() {
        val rec = Harness.Recorder()
        val s = Harness.screen(Harness.tv, listener = rec, initialQuery = "YouTube")
        assertTrue(s.currentState.results.any { it is SearchResult.App })
        assertEquals("result:0", Harness.focused(s)!!.tag)
        enter(s)
        assertNotNull("no app was opened", rec.app)
        assertEquals("YouTube", rec.app!!.label)

        val rec2 = Harness.Recorder()
        val t = Harness.screen(Harness.tv, listener = rec2, initialQuery = "الأذان")
        assertTrue(t.currentState.results[0] is SearchResult.Setting)
        val named = (t.currentState.results[0] as SearchResult.Setting).setting.key
        enter(t)
        assertNotNull("no setting was opened", rec2.setting)
        assertEquals(named, rec2.setting)
    }

    @Test fun aChannelOpensTheMatchesItCarries() {
        val rec = Harness.Recorder()
        val s = Harness.screen(Harness.tv, listener = rec, initialQuery = "بي إن سبورت 1")
        // Channels live on their own tab; the answer that opens one is a channel row, not a match that happens to name it.
        up(s, 2) // the answers, then the chips, then the bar
        left(s, 2)
        enter(s)
        down(s, 2) // the chips, then the answers
        assertEquals("result:0", Harness.focused(s)!!.tag)
        assertTrue(s.currentState.results[0] is SearchResult.Channel)
        enter(s)
        assertNull(rec.match)
        assertEquals("بي إن سبورت 1 HD", s.currentState.channel)
        assertTrue(s.currentState.results.isNotEmpty())
        assertTrue(s.currentState.results.all { it is SearchResult.Match })
        assertFocusVisible(s, "channel opened")
    }

    @Test fun theTypeKeyOpensAKeyboardThatIsWalkedWithFourArrows() {
        val s = Harness.screen(Harness.tv)
        up(s)
        left(s, 6) // the type key sits at the end of the chip row
        assertEquals("chip:type", Harness.focused(s)!!.tag)
        enter(s)
        assertTrue(s.currentState.keyboard)
        assertFocusVisible(s, "keyboard")
        assertEquals("key:0:0", Harness.focused(s)!!.tag)
        down(s)
        assertFocusVisible(s, "key down")
        assertTrue((Harness.focused(s)!!.tag as String).startsWith("key:1:"))
        down(s)
        down(s)
        assertTrue((Harness.focused(s)!!.tag as String).startsWith("key:${SearchKeyboard.commandRow}:"))
        // Walk the whole command row and back, and the focus never leaves the keys.
        repeat(SearchKeyboard.rowLength(SearchKeyboard.commandRow)) { left(s) }
        assertFocusVisible(s, "key row end")
    }

    @Test fun aTypedLetterNarrowsTheAnswersAndTheKeyboardStaysOpen() {
        val s = Harness.screen(Harness.tv)
        up(s)
        left(s, 6)
        enter(s) // keyboard
        // Typing the four letters of "ريال" means walking to each one and pressing the centre key on it.
        for (ch in listOf("ر", "ي", "ا", "ل")) {
            val pos = SearchKeyboard.rows.withIndex().firstNotNullOf { (r, row) ->
                row.indexOf(ch).takeIf { it >= 0 }?.let { r to it }
            }
            walkToKey(s, pos.first, pos.second)
            enter(s)
        }
        assertEquals("ريال", s.currentState.query)
        assertTrue("the keyboard closed itself", s.currentState.keyboard)
        assertEquals(listOf("ريال مدريد - برشلونة"), s.currentState.results.map { it.title })
        assertFocusVisible(s, "typed")
    }

    @Test fun theDoneKeyClosesTheKeyboardAndTheAnswersTakeTheFocus() {
        val s = Harness.screen(Harness.tv)
        up(s)
        left(s, 6)
        enter(s)
        // "تم" is the last key of the command row.
        walkToKey(s, SearchKeyboard.commandRow, SearchKeyboard.commands.indexOf(SearchKeyboard.DONE))
        enter(s)
        assertFalse(s.currentState.keyboard)
        assertEquals("result:0", Harness.focused(s)?.tag)
        assertFocusVisible(s, "keyboard closed")
    }

    /**
     * The direction is real and it is pinned. The rows are ordered right to left because the containers are right to
     * left, not because anything is placed at a fixed x: the first tab is the rightmost thing in the bar, and the type
     * key is the leftmost thing in the chip row. A host laid out left to right cannot turn the screen around.
     */
    @Test fun theRowsReadRightToLeftAndTheHostCannotFlipThem() {
        for (d in Harness.devices) {
            val s = Harness.screen(d)
            val all = Harness.byTag<View>(s, "tab:ALL")!!
            val back = Harness.byTag<View>(s, "back")!!
            val chip0 = Harness.byTag<View>(s, "chip:0")!!
            val typeKey = Harness.byTag<View>(s, "chip:type")!!
            assertTrue(d.name + ": the first tab is not to the right of the back chip", Harness.absRect(all, s).left > Harness.absRect(back, s).left)
            assertTrue(d.name + ": the first chip is not to the right of the type key", Harness.absRect(chip0, s).left > Harness.absRect(typeKey, s).left)
            assertEquals(d.name + ": the screen did not resolve right to left", View.LAYOUT_DIRECTION_RTL, s.layoutDirection)

            // A host that lays itself out left to right must not reverse a single row.
            s.layoutDirection = View.LAYOUT_DIRECTION_LTR
            Harness.relayout(s)
            val all2 = Harness.byTag<View>(s, "tab:ALL")!!
            val back2 = Harness.byTag<View>(s, "back")!!
            assertEquals(d.name + ": the tab bar reversed when the host turned left to right", View.LAYOUT_DIRECTION_RTL, all2.layoutDirection)
            assertTrue(d.name + ": the bar order changed under a left-to-right host", Harness.absRect(all2, s).left > Harness.absRect(back2, s).left)
        }
    }

    /** The list keeps its header in every state, the keyboard included. */
    @Test fun theListKeepsItsHeaderWhileTheKeyboardIsOpen() {
        val s = Harness.screen(Harness.tv)
        val header = Harness.byTag<View>(s, "results_head")!!
        assertTrue("the answers list has no header", Harness.absRect(header, s).height() > 0)
        up(s)
        left(s, 6)
        enter(s)
        assertTrue(s.currentState.keyboard)
        val header2 = Harness.byTag<View>(s, "results_head")!!
        assertTrue("the header went away with the keyboard", Harness.absRect(header2, s).height() > 0)
        assertTrue(Harness.texts(s).any { it.contains("النتائج") })
    }

    @Test fun backStepsDownOneLayerAtATimeAndOnlyThenLeaves() {
        val rec = Harness.Recorder()
        val s = Harness.screen(Harness.tv, listener = rec, initialQuery = "بي إن سبورت 1")
        enter(s) // opens the channel
        assertEquals(0, rec.exits)
        press(s, KeyEvent.KEYCODE_BACK)
        assertNull("the channel was not closed", s.currentState.channel)
        assertEquals("", s.currentState.query)
        assertEquals(0, rec.exits)
        press(s, KeyEvent.KEYCODE_BACK)
        assertEquals("the screen did not leave", 1, rec.exits)
    }

    @Test fun aQueryThatMatchesNothingSaysSoInOneLineAndKeepsTheFocusUsable() {
        val s = Harness.screen(Harness.tv, initialQuery = "زززززز")
        assertTrue(s.currentState.results.isEmpty())
        val texts = Harness.texts(s)
        assertTrue(texts.any { it.contains("لا شيء يطابق") })
        assertFocusVisible(s, "no results")
    }

    @Test fun aLoadingScreenSaysWhatItIsDoing() {
        val s = Harness.screen(Harness.tv, bind = false)
        assertTrue(s.currentState.loading)
        assertTrue(Harness.texts(s).any { it.contains("جارٍ البحث") })
    }

    @Test fun theSameScreenHoldsTogetherAtHisWindowWidth() {
        val s = Harness.screen(Harness.wide)
        assertEquals(Harness.wide.wPx, s.width)
        assertFocusVisible(s, "wide")
        down(s, 12)
        assertFocusVisible(s, "wide down")
    }
}
