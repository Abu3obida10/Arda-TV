package com.uobidah.madridtv.screenhome

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The two places the home prints a time it did not invent: the top bar's clock and an upcoming card's kickoff.
 *
 * Both were wrong in ways a person sees and a number does not. The bar drew "03:50:12" with no marker whenever the app
 * did not hand it a 24-hour reading, which leaves the reader guessing which half of the day it is; and a card's pill and
 * its body took the kickoff time from two fields, so a card could print 6:30 at the top and 6:00 in the middle. These
 * checks hold both to one reading each.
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

    /** The bar's clock is 24-hour and never carries a meridiem, whichever reading the app supplies. */
    @Test fun theBarClockIsTwentyFourHourAndCarriesNoMeridiem() {
        for (status in listOf(
            model.status,                                                // both readings present
            model.status.copy(clock24Text = ""),                         // only the 12-hour morning reading
            model.status.copy(clock24Text = "", clockText = "3:50:12 م")  // only a 12-hour evening reading
        )) {
            val v = HomeScreenView(ctx)
            v.bind(model.copy(status = status), HomeSkins.of(HomeStyle.ROYAL)) { null }
            HomeAudit.layoutOnly(v, 1280, 720)
            val shown = v.clockNum?.text?.toString().orEmpty()
            println("BARCLOCK in=" + status.clockText + "|" + status.clock24Text + " out=" + shown)
            assertTrue("the bar draws a clock: " + shown, shown.isNotEmpty())
            assertTrue("the bar's clock carries no meridiem: " + shown, !shown.contains("ص") && !shown.contains("م"))
            val hh = shown.substringBefore(":").toInt()
            assertTrue("the bar's clock is 24-hour: " + shown, hh in 0..23)
            if (status.clock24Text.isNotEmpty()) assertEquals("the app's own 24-hour reading is what is drawn", status.clock24Text, shown)
        }
        // The conversions themselves: morning stays, evening moves, and 12 moves to 12 and to 00.
        val v = HomeScreenView(ctx)
        for ((inText, want) in listOf("3:50:12 ص" to "03:50:12", "3:50:12 م" to "15:50:12", "12:05:00 م" to "12:05:00", "12:05:00 ص" to "00:05:00")) {
            v.bind(model.copy(status = model.status.copy(clockText = inText, clock24Text = "")), HomeSkins.of(HomeStyle.ROYAL)) { null }
            HomeAudit.layoutOnly(v, 1280, 720)
            assertEquals("12-hour " + inText + " becomes 24-hour", want, v.clockNum?.text?.toString())
        }
    }
}
