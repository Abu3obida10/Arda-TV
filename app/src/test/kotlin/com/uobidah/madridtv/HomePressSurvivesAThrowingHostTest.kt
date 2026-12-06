package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.screenhome.CardModel
import com.uobidah.madridtv.screenhome.CardState
import com.uobidah.madridtv.screenhome.CrestArt
import com.uobidah.madridtv.screenhome.DockTile
import com.uobidah.madridtv.screenhome.HomeModel
import com.uobidah.madridtv.screenhome.MatchCardView
import com.uobidah.madridtv.screenhome.NewsBand
import com.uobidah.madridtv.screenhome.PrayerModel
import com.uobidah.madridtv.screenhome.StatusModel
import com.uobidah.madridtv.screenhome.WeatherModel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every control the home draws hands its press to the app: a card opens its match, the bar's chips open settings, the
 * menu, the radio, an input. Those callbacks run inside the click, on the main thread, and a throw in one of them used to
 * be a throw out of the click - which is the app closing while he presses a card, the first thing he ever presses.
 *
 * Written as the thing that would go red: a host whose openMatch throws does not take the press down with it, and the
 * card is still the control it was.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w1280dp-h720dp-mdpi-notouch")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomePressSurvivesAThrowingHostTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private class ThrowingHost : HomeHost.Host {
        var pressed = 0
        override fun openMatch(matchKey: String?) { pressed++; throw IllegalStateException("the app threw opening the match") }
        override fun openFavourites() {}
        override fun openSettings() {}
        override fun openHisn() {}
        override fun openIptv() {}
        override fun openMenu() {}
        override fun openRadio() {}
        override fun openHdmi(port: Int) {}
        override fun canSwitchInput(port: Int) = false
        override fun openApp(tile: DockTile) {}
        override fun openAllApps() {}
    }

    private fun card(name: String, slug: String, ysId: String?) = CardModel(
        "k", name, slug, null, "خصم", "opp", null, "الدوري", null, CardState.FINISHED, "انتهت المباراة",
        2, 1, null, null, null, null, null, null, emptyList(), emptyList(),
        clubYsId = ysId
    )

    private fun model(cards: List<CardModel>) = HomeModel(
        StatusModel("الجمعة 4 ديسمبر", null, false, "6:52 م"), cards,
        PrayerModel.Absent, WeatherModel.Absent, emptyList(), null, emptyList(), NewsBand(), null, emptyList(), null
    )

    private fun cardViews(v: View, out: MutableList<MatchCardView> = ArrayList()): List<MatchCardView> {
        if (v is MatchCardView) out.add(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) cardViews(v.getChildAt(i), out)
        return out
    }

    @Test
    fun aPressWhoseHostThrowsDoesNotCloseTheApp() {
        val host = ThrowingHost()
        val home = HomeHost(ctx, host, object : CrestArt {
            override fun crest(teamKey: String) = null
        })
        home.bind(
            HomeLoader.Loaded(
                model(listOf(card("الأهلي", "al-ahly-egypt", "101745"))),
                null,
                listOf<MatchCard>()
            )
        )
        val card = cardViews(home).first()

        card.performClick()

        assertEquals("the press never reached the app", 1, host.pressed)
    }
}
