package com.uobidah.madridtv.screenhome

import android.view.View
import android.widget.FrameLayout
import com.uobidah.madridtv.designkit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * He opens a card, comes back, and the band is showing the first headline again. Two things do it, and both are here.
 * News that arrived while he was away makes the band's list a different list, so the place saved for the old list is
 * refused and the band starts over; and the band holds at the start of its cycle with its own dissolve drawn over the
 * first words, so even a band standing still shows its first headline dimmed and cut beside the tag.
 *
 * The band's identity is the headline it leads with, not its exact list: a headline added at the end is the same band.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TickerKeepsItsPlaceTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val skin = HomeSkins.of(DEFAULT_HOME_STYLE)
    private val W = 420f

    /** The place is kept for the process, so one case must not start where the last one left off. */
    @Before fun forgetWhereTheBandWas() = TickerState.forget()

    private fun head(t: String) = TickerEntry.Headline(t, null)
    private val first = head("\u0627\u0644\u0623\u0647\u0644\u064a \u064a\u0633\u062a\u0639\u062f \u0644\u0645\u0648\u0627\u062c\u0647\u0629 \u0627\u0644\u0642\u0627\u062f\u0633\u064a\u0629 \u0641\u064a \u0627\u0644\u062f\u0648\u0631\u064a \u0627\u0644\u0633\u0639\u0648\u062f\u064a")
    private val second = head("\u0627\u0644\u0646\u0635\u0631 \u064a\u0646\u062a\u0638\u0631 \u0627\u0644\u062e\u0628\u0631 \u0627\u0644\u0645\u0642\u0628\u0644 \u0645\u0646 \u0627\u0644\u062f\u0648\u0631\u064a")
    private val third = head("\u062e\u0628\u0631 \u062c\u062f\u064a\u062f \u0648\u0635\u0644 \u0648\u0647\u0648 \u0641\u064a \u0627\u0644\u0643\u0627\u0631\u062a")

    private fun band(entries: List<TickerEntry>): TickerView {
        val v = TickerView(ctx)
        v.bind(entries, skin, W)
        val w = ctx.dp(W).toInt(); val h = ctx.dp(50f).toInt()
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        return v
    }

    @Test
    fun aHeadlineThatArrivesAtTheEndDoesNotRestartTheBand() {
        val v = band(listOf(first, second))
        assertTrue("the line has to be longer than the band for a place to exist", v.scrolls)
        v.seekForTest(90f)
        v.bind(listOf(first, second, third), skin, W)
        assertEquals("a headline arriving at the end must not send the band back to its first word",
            90f, v.positionForTest(), 0.5f)
    }

    @Test
    fun theBandComesBackWhereItWasAfterACard() {
        val holder = FrameLayout(ctx)
        val v = band(listOf(first, second))
        holder.addView(v)
        // Attaching starts the band's own clock, and a running animator owns translationX. This case is about the place
        // surviving a view instance, not about the clock, so the clock is stopped before the place is set.
        v.animationForTest()?.cancel()
        v.seekForTest(90f)
        holder.removeView(v)
        // A view in a detached holder never gets onDetachedFromWindow, so the test leaves the screen the way a detached
        // band does and the place is saved.
        v.stopForTest()
        val back = band(listOf(first, second, third))
        assertEquals("coming back from a card must not restart the band", 90f, back.positionForTest(), 0.5f)
    }

    /**
     * Thirty headlines, which is what a real feed looks like, and the same two facts have to hold there: the band is
     * identified by the headline it leads with, so one arriving at the end does not send it back to the first word,
     * and a band standing at its start still shows its first words whole. The text is the three headlines the other
     * cases use plus a running number: it is a fixture, not a claim about the news.
     */
    @Test
    fun thirtyHeadlinesKeepTheirPlaceAndHoldAtTheStart() {
        val thirty = listOf(first, second, third) + (4..30).map { head(third.title + " " + it) }
        val v = band(thirty)
        assertTrue("thirty headlines have to overflow the band for a place to exist", v.scrolls)
        v.seekForTest(180f)
        v.bind(thirty + head(third.title + " 31"), skin, W)
        assertEquals("a headline arriving at the end of thirty must not send the band back to its first word",
            180f, v.positionForTest(), 0.5f)
        val plan = v.planForTest() ?: throw AssertionError("the band has no cycle to hold at the start of")
        val anim = v.animationForTest() ?: throw AssertionError("the band never moves")
        anim.start()
        anim.currentPlayTime = plan.holdMs / 3
        assertEquals("with thirty headlines the first words read whole while the band holds at its start",
            0f, v.startDissolveAlphaForTest(), 0.01f)
    }

    @Test
    fun theFirstHeadlineIsNotDimmedWhileTheBandHoldsAtItsStart() {
        val v = band(listOf(first, second))
        val plan = v.planForTest() ?: throw AssertionError("the band has no cycle to hold at the start of")
        val anim = v.animationForTest() ?: throw AssertionError("the band never moves")
        anim.start()
        anim.currentPlayTime = plan.holdMs / 3
        assertEquals("the band's own dissolve is drawn over the first words while it holds at the start",
            0f, v.startDissolveAlphaForTest(), 0.01f)
        anim.currentPlayTime = plan.holdMs + plan.scrollMs / 2
        assertTrue("once the line is cut at its start edge the dissolve belongs there", v.startDissolveAlphaForTest() > 0.5f)
    }
}
