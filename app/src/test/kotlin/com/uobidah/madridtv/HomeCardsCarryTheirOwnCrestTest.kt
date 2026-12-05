package com.uobidah.madridtv

import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import com.uobidah.madridtv.datafeed.CrestParser
import com.uobidah.madridtv.screenhome.CardModel
import com.uobidah.madridtv.screenhome.CardState
import com.uobidah.madridtv.screenhome.CrestArt
import com.uobidah.madridtv.screenhome.DockTile
import com.uobidah.madridtv.screenhome.HomeModel
import com.uobidah.madridtv.screenhome.NewsBand
import com.uobidah.madridtv.screenhome.MatchCardView
import com.uobidah.madridtv.screenhome.PrayerModel
import com.uobidah.madridtv.screenhome.StatusModel
import com.uobidah.madridtv.screenhome.WeatherModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * His home had no crest on any card. The card has a slot for one, but the app never gave the home a crest source at all,
 * and the crest file is keyed by team id, which the card did not carry.
 *
 * Written as the case that bit him: his Egyptian الأهلي and the Saudi الأهلي on the same screen, each wearing its own
 * crest, neither able to resolve to the other, and a card with no id wearing nothing rather than a guessed badge.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeCardsCarryTheirOwnCrestTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private val egypt = "https://imgs.ysscores.com/teams/150/9591694714907.png"
    private val saudi = "https://images.fotmob.com/image_resources/logo/teamlogo/2530.png"

    /** The published shape of team_crests.json for the clubs in this test: five entries named الأهلي, ids only. */
    private val crests = """
    {"teams":[
      {"ys_team_id":179097,"name_ar":"الأهلي","name_latin":"Al Ahli SC","crest":"https://imgs.ysscores.com/teams/64/17873500708904.png","crest_source":"ysscores"},
      {"ys_team_id":101605,"name_ar":"الأهلي","name_latin":"Al Ahli SC (Bahrain)","crest":"https://imgs.ysscores.com/teams/64/1841692197774.png","crest_source":"ysscores"},
      {"ys_team_id":101745,"name_ar":"الأهلي","name_latin":"Al Ahly FC","crest":"$egypt","crest_source":"ysscores"},
      {"ys_team_id":2530,"name_ar":"الأهلي","name_latin":"Al Ahli SFC","crest":"$saudi","crest_source":"fotmob_cdn","fotmob_id":2530},
      {"ys_team_id":61224503,"name_ar":"الأهلي","name_latin":"Damascus Al Ahli Club","crest":"https://imgs.ysscores.com/teams/64/17648862277177.png","crest_source":"ysscores"}
    ]}
    """

    private val asked = ArrayList<String>()
    private val index = CrestParser.parse(crests).value!!

    /** The app's own lookup rule, from the crest file: the key it is asked for decides which club it answers with. */
    private val art = object : CrestArt {
        override fun crest(teamKey: String): Drawable? {
            asked.add(teamKey)
            return index.crestUrl(teamKey)?.let { ColorDrawable(it.hashCode()) }
        }
    }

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

    private fun crestColours(v: View, out: MutableList<Int> = ArrayList()): List<Int> {
        if (v is ImageView) (v.drawable as? ColorDrawable)?.let { out.add(it.color) }
        if (v is ViewGroup) for (i in 0 until v.childCount) crestColours(v.getChildAt(i), out)
        return out
    }

    @Test
    fun eachCardWearsItsOwnClubCrest() {
        val home = HomeHost(ctx, Host(), art)
        home.bind(HomeLoader.Loaded(model(listOf(card("الأهلي", "al-ahly-egypt", "101745"), card("الأهلي", "al-ahli-saudi", "2530"))), null))
        val cards = cardViews(home)
        // The home draws three columns whatever it is given: the cards it has, and a held place for a favourite with no
        // card. The held place is not a card (0313a66e made it an EmptySlotView), so the cards are the matches and the
        // columns are the layout's. The fact this test owns is which crest each *bound* card wears, at its own index.
        // The column count is asserted where it is visible: cardSlots is internal to screen-home, so the three-column
        // fact lives in CardColumnsTest, HomeHostTest and LiveRefreshTest. Here the fact is the cards.
        assertEquals("the home did not draw its two cards", 2, cards.size)
        val egyptColour = egypt.hashCode()
        val saudiColour = saudi.hashCode()
        assertEquals("his Egyptian card is not wearing the Egyptian crest", listOf(egyptColour), crestColours(cards[0]))
        assertEquals("the Saudi card is not wearing the Saudi crest", listOf(saudiColour), crestColours(cards[1]))
        assertNotEquals("the two الأهلي cards resolved to the same crest", egyptColour, saudiColour)
        // Nothing is left over to wear a crest: the third column is the held place, not a card. Proven above by the
        // card count and the column count, so there is no padding view here to ask about a crest.
        assertTrue(
            "a club was looked up by something other than its ids: " + asked,
            asked.all { it.startsWith(CrestArt.YS_PREFIX) || it.startsWith(CrestArt.FOTMOB_PREFIX) }
        )
    }

    @Test
    fun aCardWithNoIdWearsNothingEvenWhenTheNameIsInTheFile() {
        val home = HomeHost(ctx, Host(), art)
        home.bind(HomeLoader.Loaded(model(listOf(card("الأهلي", "al-ahly-egypt", null))), null))
        val cards = cardViews(home)
        // One match, so one card: the other two columns are held places and hold no crest of their own.
        assertEquals("the home did not draw its single card", 1, cards.size)
        assertEquals("a card with no team id drew a crest anyway: it can only have come from the club's name", emptyList<Int>(), crestColours(cards[0]))
    }

    @Test
    fun aCrestThatLandsAfterTheFirstFrameIsDrawnWhenTheHomeIsBoundAgain() {
        // The failure this guards: a crest that never lands looks exactly like a club with no crest, so the rebind the
        // app makes after its crest pass has to be provably able to put the badge on the card.
        val late = object : CrestArt {
            var ready = false
            override fun crest(teamKey: String): Drawable? =
                if (ready && teamKey == "ys:101745") ColorDrawable(egypt.hashCode()) else null
        }
        val home = HomeHost(ctx, Host(), late)
        val read = HomeLoader.Loaded(model(listOf(card("الأهلي", "al-ahly-egypt", "101745"))), null)
        home.bind(read)
        assertEquals("the card wore a crest before the pass had landed", emptyList<Int>(), crestColours(cardViews(home)[0]))
        late.ready = true
        // This is the call the app makes when the crest pass reports that it added something.
        home.bind(read)
        assertEquals("the crest landed but the rebind did not draw it", listOf(egypt.hashCode()), crestColours(cardViews(home)[0]))
    }
}
