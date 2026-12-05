package com.uobidah.madridtv.screenhome

import android.view.View
import com.uobidah.madridtv.designkit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * He filmed the band with the start of its first headline missing, cut off right beside the عاجل tag. Two things were
 * wrong: the line began moving the moment the band appeared, so its first words were only ever on screen for an instant,
 * and the band's clipping edge sat 8 units from the tag, close enough that the cut read as the tag eating the words.
 *
 * Written as the assertions that go red if either returns: the band must stand still through the start hold, and its
 * line must end a real gap short of the tag.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TickerBandStartTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val skin = HomeSkins.of(DEFAULT_HOME_STYLE)
    private val W = 1218f
    private val long = TickerEntry.Headline(
        "\u0627\u0644\u0623\u0647\u0644\u064a \u064a\u0633\u062a\u0639\u062f \u0644\u0645\u0648\u0627\u062c\u0647\u0629 \u0627\u0644\u0642\u0627\u062f\u0633\u064a\u0629 \u0641\u064a \u0627\u0644\u062f\u0648\u0631\u064a \u0627\u0644\u0633\u0639\u0648\u062f\u064a \u0648\u0627\u0644\u0646\u0635\u0631 \u064a\u0646\u062a\u0638\u0631 \u0627\u0644\u062e\u0628\u0631",
        null
    )

    /** The religious line keeps a slot at the band's left end, so the news line has less room than it used to. This line
     * is long enough to overflow what is left, with margin: the fixture, not the assertion, carries that. */
    private val third = TickerEntry.Headline(
        "\u0627\u0644\u0646\u0635\u0631 \u064a\u0646\u062a\u0638\u0631 \u0627\u0644\u062e\u0628\u0631 \u0627\u0644\u0645\u0642\u0628\u0644 \u0645\u0646 \u0627\u0644\u062f\u0648\u0631\u064a", null)
    private val fourth = TickerEntry.Headline(
        "\u062e\u0628\u0631 \u062c\u062f\u064a\u062f \u0648\u0635\u0644 \u0648\u0647\u0648 \u0641\u064a \u0627\u0644\u0643\u0627\u0631\u062a", null)

    private fun band(): TickerView {
        val v = TickerView(ctx)
        v.bind(listOf(long, TickerEntry.Headline("\u062e\u0628\u0631 \u062b\u0627\u0646", null), third, fourth), skin, W)
        val w = ctx.dp(W); val h = ctx.dp(50f)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        return v
    }

    @Test
    fun theBandHoldsTheStartOfTheLineBeforeItScrolls() {
        val v = band()
        assertTrue("the line must be longer than the band for this test to mean anything", v.scrolls)
        val a = v.animationForTest() ?: throw AssertionError("the band built no animation, so nothing would ever move")
        val plan = v.planForTest() ?: throw AssertionError("the band has no cycle to hold at the start of")
        a.start()
        // A third of the way into the hold: the line has not moved, so its beginning is on screen and readable.
        a.currentPlayTime = plan.holdMs / 3
        assertEquals("the line is moving while the start of the first headline should still be in place", 0f, v.positionForTest(), 0.01f)
        // Half way through the scroll it has moved, and it ends at the end of the line, held there before it restarts.
        a.currentPlayTime = plan.holdMs + plan.scrollMs / 2
        assertTrue("the band does not scroll after the hold", v.positionForTest() > 0f)
        a.currentPlayTime = plan.holdMs + plan.scrollMs + plan.holdMs / 2
        assertEquals("the line is not held at its end before it restarts", v.overflowForTest(), v.positionForTest(), 0.5f)
    }

    @Test
    fun theLineEndsClearOfTheTag() {
        val v = band()
        val tag = v.tagForTest() ?: throw AssertionError("the \u0639\u0627\u062c\u0644 tag is not in the band at all")
        val gap = tag.left - v.viewportForTest().right
        assertTrue("the line's edge sits " + gap + "px from the tag: close enough that the cut reads as the tag eating the first headline", gap >= ctx.dp(12f))
    }
}
