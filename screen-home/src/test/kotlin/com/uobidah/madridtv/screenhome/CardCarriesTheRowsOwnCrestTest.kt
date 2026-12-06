package com.uobidah.madridtv.screenhome

import android.graphics.drawable.Drawable
import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The publisher puts each side's crest on the fixture's own row, and the Italian, Spanish and English rows carry no
 * club id at all. So the row's URL is the only thing that can reach a crest for them: the card carries it, and the
 * lookup asks it before any id.
 */
class CardCarriesTheRowsOwnCrestTest {

    private val now = 1_796_000_000_000L
    private val home = "https://imgs.ysscores.com/teams/150/home.png"
    private val away = "https://imgs.ysscores.com/teams/150/away.png"

    private fun card(ysIds: Boolean) = MatchCard(
        "2026-12-05|15:00|ys:1|ys:2", now + 3_600_000L, "الدوري الإيطالي", "x",
        "إنتر", "ميلان", "inter", "milan",
        (if (ysIds) "1" else null), (if (ysIds) "2" else null), null, emptyList(), emptyList(),
        CommentatorState.NOT_ANNOUNCED_YET, null, "confirmed",
        homeYsId = if (ysIds) "1" else null, awayYsId = if (ysIds) "2" else null,
        homeCrest = home, awayCrest = away
    )

    private fun model(c: MatchCard): CardModel = HomeModelBuilder.build(
        HomeInput(
            nowMs = now,
            tzOffsetMinutes = 120,
            favourites = listOf(Favourite("inter", "إنتر")),
            matches = DataResult.Ok(listOf(MatchDay("2026-12-05", listOf(c)))),
            prayer = DataResult.Failure(FailureReason.OFFLINE, "x"),
            weather = DataResult.Failure(FailureReason.OFFLINE, "x")
        )
    ).cards.single()

    /** A row with no club id at all still reaches its crest, because the URL travels with the card. */
    @Test fun aRowWithoutIdsStillCarriesItsCrestUrls() {
        val m = model(card(ysIds = false))
        assertEquals(home, m.clubCrestUrl)
        assertEquals(away, m.oppCrestUrl)
    }

    /** And the URL is on the side the club is on, not the other one. */
    @Test fun theUrlsFollowTheSideTheClubIsOn() {
        val m = model(card(ysIds = false))
        assertEquals("إنتر", m.clubName)
        assertEquals(home, m.clubCrestUrl)
        assertEquals(away, m.oppCrestUrl)
    }

    /** The lookup asks the row's URL before any id. */
    @Test fun theLookupAsksTheUrlFirst() {
        val asked = ArrayList<String?>()
        val art = object : CrestArt {
            override fun crest(teamKey: String): Drawable? { asked.add(teamKey); return null }
            override fun crestOfUrl(url: String?): Drawable? { asked.add(url); return FakeDrawable() }
        }
        art.crestForCard(CrestKeys(null, null, null, home))
        assertEquals(listOf<String?>(home), asked)
    }

    /** No URL and no id: nothing is asked and nothing is drawn. */
    @Test fun noUrlAndNoIdAsksForNothing() {
        val asked = ArrayList<String?>()
        val art = object : CrestArt {
            override fun crest(teamKey: String): Drawable? { asked.add(teamKey); return null }
            override fun crestOfUrl(url: String?): Drawable? { asked.add(url); return null }
        }
        assertNull(art.crestForCard(CrestKeys(null, null, null, null)))
        assertEquals(emptyList<String?>(), asked.filterNotNull())
    }

    private class FakeDrawable : Drawable() {
        override fun draw(canvas: android.graphics.Canvas) = Unit
        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) = Unit
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }
}
