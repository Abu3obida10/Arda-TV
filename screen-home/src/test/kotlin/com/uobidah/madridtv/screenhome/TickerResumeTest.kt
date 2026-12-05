package com.uobidah.madridtv.screenhome

import com.uobidah.madridtv.designkit.dp
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * He goes into كل المباريات and comes back and the band has started the headline again. The position belongs to the strip,
 * not to the view instance: the router builds a new home on every return, so a position held by the view is lost.
 *
 * These go red if the resume is dropped, and they would also go red if the band resumed a position that belongs to a
 * different set of headlines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class TickerResumeTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val skin = HomeSkins.of(DEFAULT_HOME_STYLE)
    private val long = TickerEntry.Headline("\u0623\u062E\u0628\u0627\u0631 \u0637\u0648\u064A\u0644\u0629 \u062C\u062F\u0627 \u062A\u062A\u062C\u0627\u0648\u0632 \u0639\u0631\u0636 \u0627\u0644\u0634\u0631\u064A\u0637 \u0628\u0643\u062B\u064A\u0631 \u062D\u062A\u0649 \u062A\u062A\u062D\u0631\u0643", null)

    private fun band(entries: List<TickerEntry>) = TickerView(ctx).also {
        it.bind(entries, skin, 1218f)
        val w = ctx.dp(1218f).toInt(); val h = ctx.dp(50f).toInt()
        it.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
        it.layout(0, 0, w, h)
    }

    @Test
    fun theSameBandComesBackWhereItWas() {
        val entries = listOf(long, TickerEntry.Headline("\u062E\u0628\u0631 \u0622\u062E\u0631", null))
        val first = band(entries)
        first.seekForTest(90f)
        val again = band(entries)
        assertEquals("a return to the home must not restart the headline", 90f, again.positionForTest(), 0.5f)
    }

    @Test
    fun aDifferentBandStartsAtTheBeginning() {
        val first = band(listOf(long))
        first.seekForTest(90f)
        val other = band(listOf(TickerEntry.Headline("\u062E\u0628\u0631 \u062C\u062F\u064A\u062F \u0645\u062E\u062A\u0644\u0641", null), long))
        assertEquals("a different band must not inherit the old position", 0f, other.positionForTest(), 0.5f)
    }
}
