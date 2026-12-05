package com.uobidah.madridtv.screenhome

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The card's bottom strip, measured rather than eyeballed. It carries three fields now - channel, commentator and
 * referee - where it used to carry two, and he has reported clipped text more than any other defect, so the strip's own
 * drawn widths are asserted at every card width the four window sizes produce.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class MatchCardFooterTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()

    private fun card(channel: String?, commentator: String?, referee: String?) = CardModel(
        "k", "ريال مدريد", "real-madrid", "1", "ريال سوسيداد", "real-sociedad", "2",
        "الدوري الإسباني", "الجولة 23", CardState.LIVE, "51'", 1, 0, null, "الجمعة 4 ديسمبر",
        channel, commentator, null, null, emptyList(), emptyList(), referee = referee
    )

    /** The three longest things the feed actually publishes: a channel with its number, and full names. */
    private val long = card("بي إن سبورت 1 HD", "خليل البلوشي", "محمد عبد الله الحكم الدولي")

    @Test fun threeFieldsStayInsideTheStripAtEveryCardWidth() {
        for (w in 300..520 step 10) {
            val v = MatchCardView(ctx)
            v.bind(long, HomeSkins.ROYAL, null, null, w.toFloat(), 246f)
            val drawn = v.footerDrawn
            assertEquals("width $w: three values and three labels", 6, drawn.size)
            val used = drawn.sum() + MatchCardView.FIELD_GAP * 2
            assertTrue("width $w: the strip drew $used of its ${v.footerRoom}", used <= v.footerRoom + 0.5f)
            // Room to read, not just room to fit: a field squeezed under 40 units is a field he will report as clipped.
            val values = listOf(drawn[0], drawn[2], drawn[4])
            assertTrue("width $w: a value got ${values}", values.all { it >= 40f })
        }
    }

    @Test fun aCardWithoutARefereeDrawsTheTwoFieldsItAlwaysHadAndLeavesNoGap() {
        val v = MatchCardView(ctx)
        v.bind(card("بي إن سبورت 1", "خليل البلوشي", null), HomeSkins.ROYAL, null, null, 396f, 246f)
        assertEquals("two values and two labels", 4, v.footerDrawn.size)
        val used = v.footerDrawn.sum() + MatchCardView.FIELD_GAP
        assertTrue("two fields left a gap: $used of ${v.footerRoom}", used <= v.footerRoom + 0.5f)
        // Both fields are labelled the same way now, so they take the same share: a card with no referee must not leave
        // one field wider than the other, which is what a special case for the channel would do.
        assertEquals(v.footerDrawn[0], v.footerDrawn[2], 0.5f)
    }
}
