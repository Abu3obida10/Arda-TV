package com.uobidah.madridtv.scorers

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.designkit.Glyphs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every control on the screen, pressed, with the effect asserted from the tree that is actually laid out. A render
 * only shows what a picture looks like; these tests show what a press does.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-mdpi")
class ScorersControlsTest {

    private val body: String by lazy {
        val s = javaClass.classLoader!!.getResourceAsStream("fixtures/league_scorers.json")
        assertNotNull("the fixture bundle is on the test classpath", s)
        s!!.bufferedReader().readText()
    }

    private val entries: List<ScEntry> by lazy { ScorersPresenter.entries(ScorersParser.parse(body)) }

    /** Two competitions that both carry a full scorers and assists list, in the order the file lists them. */
    private val pair: List<ScEntry> by lazy {
        entries.filter { it.list(ScTab.SCORERS).size >= 15 && it.list(ScTab.ASSISTS).size >= 15 }.take(2)
    }

    private fun screen(design: ScDesign? = null, exit: () -> Unit = {}, retry: () -> Unit = {}): ScorersScreen {
        val ctx = RuntimeEnvironment.getApplication()
        val stored = HashMap<String, String>()
        val store = object : ScPrefStore {
            override fun readString(key: String): String? = stored[key]
            override fun writeString(key: String, value: String) { stored[key] = value }
        }
        return ScorersScreen(ctx).apply {
            crests = { null }
            photos = { null }
            this.store = store
            onExit = exit
            onRetry = retry
            bind(pair)
            if (design != null) showLayout(design)
        }
    }

    private fun measure(v: View) {
        v.measure(
            View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
        )
        v.layout(0, 0, 1280, 720)
    }

    private fun tagged(root: View, tag: String): List<View> {
        val out = ArrayList<View>()
        fun walk(v: View) {
            if (v.tag == tag) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    private fun texts(root: View): List<String> {
        val out = ArrayList<String>()
        fun walk(v: View) {
            if (v is TextView) out.add(v.text.toString())
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    private fun rows(root: View): Int = tagged(root, "sc-row").size

    @Test
    fun theAssistsTabPressSwitchesTheListToAssists() {
        val s = screen(ScDesign.CARDS)
        measure(s)
        val scorersFirst = pair[0].list(ScTab.SCORERS).first()
        val assistsFirst = pair[0].list(ScTab.ASSISTS).first()
        assertTrue("the scorers list is on screen first", texts(s).any { it.contains(Glyphs.foldForDisplay(scorersFirst.name)) })
        val tabs = tagged(s, "sc-tab")
        assertEquals("both tabs are on screen", 2, tabs.size)
        // RTL: the first tab drawn is the right-hand one, which is the scorers tab; the assists tab is the other one.
        val assistsTab = tabs.first { tab -> texts(tab).any { it == ScorersText.TAB_ASSISTS } }
        assistsTab.performClick()
        measure(s)
        val after = texts(s)
        assertTrue("the assists list is on screen after the press", after.any { it.contains(Glyphs.foldForDisplay(assistsFirst.name)) })
        assertEquals("still fifteen rows", 15, rows(s))
        assertTrue("no penalty wording on the assists tab", after.none { it.contains(ScorersText.PEN_WORD) || it.contains(ScorersText.COL_PEN) })
    }

    @Test
    fun theCompetitionArrowAdvancesAndGoesBack() {
        val s = screen(ScDesign.CARDS)
        measure(s)
        val firstName = Glyphs.foldForDisplay(pair[0].name)
        val secondName = Glyphs.foldForDisplay(pair[1].name)
        assertTrue("the first competition is on screen", texts(s).any { it == firstName })
        val arrows = tagged(s, "sc-comp")
        assertEquals("two arrows", 2, arrows.size)
        // RTL: the right-hand control is drawn first and goes back; the left-hand one advances.
        val back = arrows.first()
        val advance = arrows.last()
        assertEquals("the back control points right", ">", texts(back).first())
        assertEquals("the advance control points left", "<", texts(advance).first())

        advance.performClick()
        measure(s)
        assertTrue("advance moved to the second competition", texts(s).any { it == secondName })
        assertTrue("and its players with it", texts(s).any { it.contains(Glyphs.foldForDisplay(pair[1].list(ScTab.SCORERS).first().name)) })

        back.performClick()
        measure(s)
        assertTrue("back returned to the first competition", texts(s).any { it == firstName })
    }

    @Test
    fun aCompetitionChipPressSelectsThatCompetition() {
        val s = screen(ScDesign.PODIUM)
        measure(s)
        val chips = tagged(s, "sc-comp")
        assertTrue("the podium lists its competitions as chips", chips.size >= 2)
        val target = chips.first { texts(it).any { t -> t == Glyphs.foldForDisplay(pair[1].name) } }
        target.performClick()
        measure(s)
        assertTrue(
            "the header now names the pressed competition",
            texts(s).count { it == Glyphs.foldForDisplay(pair[1].name) } >= 1
        )
        assertEquals("still fifteen rows", 15, rows(s))
    }

    @Test
    fun aRailRowPressSelectsThatCompetition() {
        val s = screen(ScDesign.BARS)
        measure(s)
        val railRows = tagged(s, "sc-comp")
        assertTrue("the rail lists its competitions", railRows.size >= 2)
        val target = railRows.first { texts(it).any { t -> t == Glyphs.foldForDisplay(pair[1].name) } }
        target.performClick()
        measure(s)
        val after = texts(s)
        assertTrue("the chart is now the pressed competition", after.any { it == Glyphs.foldForDisplay(pair[1].name) })
        assertTrue("and its top scorer is on the bars", after.any { it.contains(Glyphs.foldForDisplay(pair[1].list(ScTab.SCORERS).first().name)) })
        assertEquals("fifteen bars", 15, rows(s))
    }

    @Test
    fun theRetryButtonPressCallsTheHost() {
        var retries = 0
        val s = screen(ScDesign.CARDS, retry = { retries++ })
        s.showFailure()
        measure(s)
        val retry = tagged(s, "sc-retry").singleOrNull() ?: error("the retry control is not tagged")
        retry.performClick()
        assertEquals("one retry per press", 1, retries)
    }

    @Test
    fun backPressLeavesAndIsConsumed() {
        var exits = 0
        val s = screen(ScDesign.CARDS, exit = { exits++ })
        measure(s)
        assertTrue("back up is consumed", s.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
        assertEquals("one exit per press", 1, exits)
        val bare = ScorersScreen(RuntimeEnvironment.getApplication())
        assertTrue("without a listener the host keeps the key", !bare.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
    }

    @Test
    fun theShippedDefaultIsTheCardGridAndItComesFromOneValue() {
        val ctx = RuntimeEnvironment.getApplication()
        val stored = HashMap<String, String>()
        val store = object : ScPrefStore {
            override fun readString(key: String): String? = stored[key]
            override fun writeString(key: String, value: String) { stored[key] = value }
        }
        val s = ScorersScreen(ctx).apply { crests = { null }; photos = { null }; this.store = store }
        s.bind(pair)
        assertEquals("with nothing stored the screen ships the card grid", ScDesign.CARDS, s.layout)
        assertEquals("and that default is the one constant", ScDesign.CARDS, ScorersPrefs.DEFAULT)
        measure(s)
        assertEquals("fifteen cards", 15, rows(s))
        // The second layout stays reachable through the same single value, without a rebuild.
        ScorersPrefs.write(store, ScDesign.BARS)
        s.refreshLayout()
        measure(s)
        assertEquals("the stored value alone switches the layout", ScDesign.BARS, s.layout)
        assertEquals("and the bars draw fifteen rows", 15, rows(s))
        assertNotEquals("the two layouts are different views", ScDesign.CARDS, s.layout)
    }
}
