package com.uobidah.madridtv.screenhome

import com.uobidah.madridtv.designkit.dp
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The band says how old it is. Before this, a strip that had not refreshed for an hour looked exactly like a live one.
 *
 * Written as the assertion that goes red if the age is dropped or the note is laid over the headlines: the fresh band must
 * carry no age at all, and on a stale band the scrolling track must end before the note begins.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class TickerStaleAgeTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val skin = HomeSkins.of(DEFAULT_HOME_STYLE)
    private val W = 1218f

    private fun band(stale: Boolean, ageMs: Long?): TickerView {
        val v = TickerView(ctx)
        v.bind(
            listOf(
                TickerEntry.Headline("\u0623\u062E\u0628\u0627\u0631 \u0627\u0644\u064A\u0648\u0645 \u0643\u0627\u0645\u0644\u0629", null),
                TickerEntry.Headline("\u062E\u0628\u0631 \u062B\u0627\u0646", null)
            ),
            skin, W, stale, ageMs
        )
        val w = ctx.dp(W).toInt(); val h = ctx.dp(50f).toInt()
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        return v
    }

    private fun texts(v: View, out: MutableList<TextView> = ArrayList()): List<TextView> {
        if (v is TextView) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    private fun ageTexts(v: View) = texts(v).map { it.text.toString() }.filter { it.contains(HomeText.STALE) }

    @Test
    fun aFreshBandCarriesNoAge() {
        assertTrue("a fresh band must not claim an age: " + ageTexts(band(false, null)), ageTexts(band(false, null)).isEmpty())
    }

    @Test
    fun aStaleBandSaysHowOldItIs() {
        val shown = ageTexts(band(true, 42 * 60_000L))
        assertTrue("a stale band must say it is stale", shown.isNotEmpty())
        assertTrue("the age is the strip's own reading: " + shown, shown.single().contains("42"))
        assertFalse("nothing is drawn for an unknown age beyond the words: " + shown, shown.single().contains("null"))
    }

    @Test
    fun theNoteDoesNotSitOverTheHeadlines() {
        val v = band(true, 90 * 60_000L)
        val note = texts(v).first { it.text.toString().contains(HomeText.STALE) }
        // The scrolling track is the FrameLayout child that holds the rows.
        val track = (0 until v.childCount).map { v.getChildAt(it) }.firstOrNull { it is FrameLayout } ?: error("no track in the band")
        assertTrue("the track must end before the note begins: track=" + track.right + " note=" + note.left, track.right <= note.left)
        assertTrue("the note must stay inside the band: note.right=" + note.right + " band=" + v.width, note.right <= v.width)
    }
}
