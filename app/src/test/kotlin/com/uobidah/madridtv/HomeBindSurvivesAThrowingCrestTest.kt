package com.uobidah.madridtv

import android.graphics.drawable.Drawable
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
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.atomic.AtomicReference

/**
 * A crest comes from the network: the cache behind this seam fetches bytes, decodes them and answers with a drawable.
 * The home's bind asks it once per card, on the main thread, inside the layout that is being built. A throw there was a
 * throw out of the bind - the home's whole first frame, on the thread that draws it - so one bad crest answer closed the
 * app instead of leaving one card without a badge.
 *
 * Written as the thing that would go red: a crest source that throws leaves the card drawn without a crest, and nothing
 * escapes the bind.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w1280dp-h720dp-mdpi-notouch")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeBindSurvivesAThrowingCrestTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private class Host : HomeHost.Host {
        override fun openMatch(matchKey: String?) {}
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
    fun aCrestSourceThatThrowsLeavesTheCardDrawnWithoutACrest() {
        val uncaught = AtomicReference<Throwable?>(null)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught.set(e) }
        try {
            val home = HomeHost(ctx, Host(), object : CrestArt {
                override fun crest(teamKey: String): Drawable? = throw IllegalStateException("the crest source threw")
            })

            home.bind(
                HomeLoader.Loaded(
                    model(listOf(card("الأهلي", "al-ahly-egypt", "101745"))),
                    null,
                    listOf<MatchCard>()
                )
            )

            assertNull("a throwing crest escaped the home's bind", uncaught.get())
            assertEquals("the card was not drawn at all", 1, cardViews(home).size)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous)
        }
    }
}
