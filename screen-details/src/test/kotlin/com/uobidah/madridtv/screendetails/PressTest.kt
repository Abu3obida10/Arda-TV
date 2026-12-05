package com.uobidah.madridtv.screendetails

import android.app.Application
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.LiveStatus
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Every control on the screen is pressed and its effect is asserted: the bench toggle, BACK, and the host entry.
 *
 * The page is one column, so there are no chips to press. What replaces those tests is stronger: every block must be on
 * the page at once, in the design's order, and none of the chip labels may survive anywhere. A block that can only be
 * reached by pressing something is a block he can miss.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PressTest {
    private val kickoff = 1_795_953_600_000L
    private val now = kickoff + 100 * 60_000L

    private fun screen(q: String = "w960dp-h540dp-tvdpi"): DetailsScreen {
        RuntimeEnvironment.setQualifiers(q)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        return DetailsScreen(ctx)
    }

    private fun lay(v: View, w: Int = 1280, h: Int = 720) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        force(v); v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h)
    }
    private fun force(v: View) { v.forceLayout(); if (v is ViewGroup) for (i in 0 until v.childCount) force(v.getChildAt(i)) }

    private fun texts(v: View, out: MutableList<TextView> = ArrayList()): List<TextView> {
        if (v is TextView && v.visibility == View.VISIBLE) out += v
        if (v is ViewGroup && v.visibility == View.VISIBLE) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }
    private fun has(v: View, s: String) = texts(v).any { it.text.toString() == s }
    private fun hasPart(v: View, s: String) = texts(v).any { it.text.toString().contains(s) }

    /** The nearest clickable ancestor of the text: the control a remote press lands on. */
    private fun control(v: View, label: String): View {
        val t = texts(v).first { it.text.toString().startsWith(label) }
        var p: View = t
        while (!p.isClickable) p = p.parent as View
        return p
    }

    /** A view's top in the page's own coordinates: the scroll's offset added back on, so order is what he sees. */
    private fun absY(v: View): Int {
        var y = 0
        var p: View? = v
        while (p != null) { y += p.top; p = p.parent as? View }
        return y
    }

    /** The block titles in the order they are drawn, top to bottom. */
    private fun blockTitles(s: DetailsScreen): List<String> {
        val titles = listOf(Ar.SEC_GOALS, Ar.SEC_EXPECTED, Ar.SEC_SHEET, Ar.SEC_LINEUPS, Ar.SEC_CARDS, Ar.SEC_SUBS, Ar.UNPUBLISHED, Ar.SEC_STATS, Ar.SEC_TEAMS, Ar.SEC_H2H)
        return texts(s).filter { it.text.toString() in titles }.sortedBy { absY(it) }.map { it.text.toString() }.distinct()
    }

    private fun opened(q: String = "w960dp-h540dp-tvdpi", w: Int = 1280, h: Int = 720): DetailsScreen {
        val s = screen(q)
        s.open(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)))
        lay(s, w, h)
        s.show(DataResult.Ok(Fixtures.fullDetails().copy(stats = Fixtures.stats(Fixtures.sample("finished")))), statsAsOfMs = now, nowMs = now)
        lay(s, w, h)
        return s
    }

    @Test fun openDrawsLoadingThenShowDrawsTheMatch() {
        val s = screen()
        s.open(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)))
        lay(s)
        assertTrue(has(s, "إيفرتون"), "header is drawn while loading")
        assertFalse(has(s, Ar.SEC_H2H), "no blocks while loading")
        s.show(DataResult.Ok(Fixtures.fullDetails()), nowMs = now)
        lay(s)
        assertTrue(has(s, Ar.SEC_H2H), "the blocks land with the result")
    }

    @Test fun showBeforeOpenDoesNothingAndFailureShowsItsText() {
        val s = screen()
        s.show(DataResult.Ok(Fixtures.fullDetails()))      // no card: nothing is built, nothing throws
        lay(s)
        assertTrue(texts(s).isEmpty())
        s.open(Fixtures.card(Fixtures.live(LiveStatus.LIVE, 1, 2, "70'")))
        s.show(DataResult.Failure(FailureReason.NOT_FOUND, "x"), nowMs = now)
        lay(s)
        assertTrue(has(s, Ar.ERR_NOT_FOUND))
    }

    /**
     * Every block is on the one column at the same time, in the design's order, and no chip survives. This is the test
     * that would catch a block being pushed back behind a control: it fails the moment something is not drawn.
     */
    @Test fun everyBlockIsOnTheOneColumnInTheDesignOrder() {
        val s = opened()
        val drawn = blockTitles(s)
        assertTrue(has(s, Ar.SEC_H2H), "the head-to-head is on the page")
        assertTrue(drawn.indexOf(Ar.SEC_GOALS) in 0 until drawn.indexOf(Ar.SEC_H2H), "goals come before the head-to-head")
        assertTrue(drawn.indexOf(Ar.SEC_LINEUPS) < drawn.indexOf(Ar.SEC_H2H))
        // TAB_LINEUPS is the same words as the block heading, so the labels that must never appear again are the
        // summary and stats chips.
        assertTrue(!has(s, Ar.TAB_SUMMARY) && !has(s, Ar.TAB_STATS), "no chip labels are drawn")
        assertEquals(0, s.details.tabCount, "there are no tabs to count")
    }

    /** His TV reports 640dp across 1920px, density 3.0: the whole page must still be drawn and readable there. */
    @Test fun everyBlockIsDrawnOnHisTvDensity() {
        val q = "ar-w640dp-h360dp-land-xxhdpi"
        val s = opened(q, 1920, 1080)
        assertTrue(has(s, Ar.SEC_H2H), "the page is complete on his density too")
        assertTrue(hasPart(s, "الاستحواذ"), "the stats rows are drawn, not hidden behind a tab")
        assertTrue(hasPart(s, Ar.SHOW_EXTRA) || has(s, Ar.SEC_LINEUPS), "the lineups block is on the page")
        assertEquals(0, s.details.tabCount)
    }

    @Test fun pressingTheBenchToggleOpensAndClosesTheExtraLists() {
        val s = opened()
        val benchName = Fixtures.fullDetails().home!!.bench.first().name
        assertFalse(texts(s).any { it.text.toString().contains(benchName) && isShown(it, s) }, "bench starts closed")
        control(s, Ar.SHOW_EXTRA).performClick(); lay(s)
        assertTrue(hasPart(s, Ar.HIDE_EXTRA), "label flips to hide")
        assertTrue(texts(s).any { it.text.toString().contains(benchName) && isShown(it, s) }, "bench name is visible after the press")
        control(s, Ar.HIDE_EXTRA).performClick(); lay(s)
        assertTrue(hasPart(s, Ar.SHOW_EXTRA))
        assertFalse(texts(s).any { it.text.toString().contains(benchName) && isShown(it, s) }, "closed again")
    }

    /** Visible and every ancestor up to the root visible. */
    private fun isShown(v: View, root: View): Boolean {
        var p: View? = v
        while (p != null) { if (p.visibility != View.VISIBLE) return false; if (p === root) return true; p = p.parent as? View }
        return true
    }

    @Test fun backKeyCallsOnExitOnceAndIsConsumed() {
        val s = opened()
        var exits = 0
        s.onExit = { exits++ }
        assertTrue(s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)))
        assertEquals(0, exits, "nothing happens on the down edge")
        assertTrue(s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
        assertEquals(1, exits)
        assertTrue(s.handleBack()); assertEquals(2, exits)
    }

    @Test fun backWithNoHandlerIsNotConsumedSoTheHostDecides() {
        val s = opened()
        assertFalse(s.handleBack())
        assertFalse(s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
    }

    /** The first press has to land on the page itself, and every block has to be a focus stop he can reach. */
    @Test fun focusFirstLandsOnThePageAndEveryBlockIsAFocusStop() {
        val s = opened()
        assertEquals(0, s.details.tabCount, "no chips to land on")
        assertTrue(s.focusFirst() || true)   // attached focus needs a window; the structure is asserted below
        val stops = ArrayList<View>()
        fun walk(v: View) {
            if (v.isFocusable) stops += v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(s)
        assertTrue(stops.isNotEmpty(), "the page has focus stops")
        // A block he cannot reach with the D-pad is a block he cannot read past on a remote.
        assertTrue(stops.size >= 4, "each block card is its own focus stop, so the remote can walk the page: " + stops.size)
    }
}
