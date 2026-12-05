package com.uobidah.madridtv.screenhome

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The two places the home prints a time it did not invent: the top bar's clock and an upcoming card's kickoff.
 *
 * Both were wrong in ways a person sees and a number does not. The bar drew the digits of a twelve-hour reading with no
 * marker, which leaves the reader guessing which half of the day it is; and a card's pill and its body took the kickoff
 * time from two fields, so a card could print 6:30 at the top and 6:00 in the middle. These checks hold both to one
 * reading each: the clock twelve-hour with its meridiem drawn beside the digits, the card's two times the same value.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class TimeTextsAgreeTest : HomeRenderBase() {
    override val pxW = 1280
    override val pxH = 720

    private fun texts(v: View, into: MutableList<String> = ArrayList()): List<String> {
        if (v is TextView) into.add(v.text.toString())
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), into)
        return into
    }

    /** A card's pill time and the time in its middle are one value, on the model and on the drawn card. */
    @Test fun theCardsPillAndItsKickoffTimeAreOneValue() {
        val v = HomeScreenView(ctx)
        v.bind(model, HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.layoutOnly(v, 1280, 720)
        var checked = 0
        for (card in model.cards) {
            val kick = card.kickoffText ?: continue
            val pill = card.pill ?: continue
            val pillTime = pill.substringAfter("·", "").trim()
            if (pillTime.isNotEmpty()) {
                assertEquals("the pill and the card body disagree on the kickoff time of " + card.clubName, pillTime, kick)
                checked++
            }
        }
        assertTrue("at least one card carries a kickoff time to check", checked >= 1)
        // And on the drawn card: the body prints the same time the model gave it.
        val upcoming = model.cards.indexOfFirst { it.kickoffText != null }
        assertTrue("the upcoming card is on screen", upcoming in v.cardViews.indices)
        val drawn = texts(v.cardViews[upcoming])
        val kick = model.cards[upcoming].kickoffText!!
        println("KICKOFF drawn=" + drawn.joinToString(" | ") + " kick=" + kick)
        // The card draws the time and its meridiem as two runs, so each part is checked where it is drawn.
        for (part in kick.split(" ")) {
            assertTrue("the card draws the kickoff " + part + ": " + drawn.joinToString(" | "), drawn.contains(part))
        }
    }

    /**
     * The bar's clock is twelve-hour with its meridiem drawn beside the digits: the digits alone are ambiguous, and the
     * approved bar's "3:50" has no marker only because it is a still frame.
     */
    @Test fun theBarClockIsTwelveHourAndCarriesItsMeridiem() {
        for (status in listOf(
            model.status,                                        // 3:50:12 ص
            model.status.copy(clockText = "3:50:12 م")            // the evening half of the same reading
        )) {
            val v = HomeScreenView(ctx)
            v.bind(model.copy(status = status), HomeSkins.of(HomeStyle.ROYAL)) { null }
            HomeAudit.layoutOnly(v, 1280, 720)
            val digits = v.clockNum?.text?.toString().orEmpty()
            val mer = v.clockMer?.text?.toString().orEmpty()
            val wantMer = status.clockText.trim().substringAfter(" ", "")
            println("BARCLOCK in=" + status.clockText + " digits=" + digits + " mer=" + mer)
            assertEquals("the bar draws the digits of the reading", status.clockText.trim().substringBefore(" "), digits)
            assertEquals("the bar draws the reading's own meridiem beside the digits", wantMer, mer)
            assertTrue("the meridiem is drawn as its own run", mer.isNotEmpty() && !digits.contains(mer))
            val hh = digits.substringBefore(":").toInt()
            assertTrue("the bar's clock is twelve-hour: " + digits, hh in 1..12)
            assertNotNull("the meridiem view is on the bar", v.clockMer)
        }
    }
}
