package com.uobidah.madridtv

import android.graphics.Bitmap
import android.graphics.Color
import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.datafeed.Clock
import com.uobidah.madridtv.datafeed.FeedRepository
import com.uobidah.madridtv.datafeed.Fetched
import com.uobidah.madridtv.datafeed.RawFetcher
import com.uobidah.madridtv.feed.ByteFetcher
import com.uobidah.madridtv.screenhome.CrestKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/**
 * A crest is joined on a published id and never on a name. team_crests.json keys its rows by "ys:<id>", "fotmob:<id>",
 * the Arabic name and the Latin name, and its Latin names are slug-shaped, so a lookup by a club's slug is a lookup by
 * name wearing a different hat. Five entries of the real file are called الأهلي; that is how his Egyptian card ended up
 * with the Saudi crest.
 *
 * Written as the case that would go red: a club whose slug is spelled exactly like another row's Latin name, carrying no
 * id, must resolve to no crest at all. And two clubs that share a name must each get their own row, by id.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
// Real pixels: the two rows are told apart by the colour their image decodes to, and a shadow bitmap has no pixels.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrestsAreNeverLookedUpByNameTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private val egypt = "https://imgs.ysscores.com/teams/150/9591694714907.png"
    private val saudi = "https://images.fotmob.com/image_resources/logo/teamlogo/2530.png"

    /** The first row's Latin name is spelled exactly like a club slug. That is the trap, not a typo. */
    private val crests = """
    {"source":"test","generated_at":"2026-12-04T22:40:00Z","teams":[
      {"ys_team_id":101745,"fotmob_id":null,"name_ar":"\u0627\u0644\u0623\u0647\u0644\u064a","name_latin":"newcastle","crest":"$egypt","crest_source":"test"},
      {"ys_team_id":null,"fotmob_id":2530,"name_ar":"\u0627\u0644\u0623\u0647\u0644\u064a","name_latin":"al-ahly","crest":"$saudi","crest_source":"test"}
    ]}
    """

    /** Each url decodes to a different flat colour, so a test can tell which row a crest came from. */
    private fun png(url: String): ByteArray {
        val colour = if (url == egypt) Color.RED else Color.BLUE
        val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    private fun cache(): CrestCache {
        val repo = FeedRepository(
            RawFetcher { url -> if (url.contains("team_crests.json")) Fetched.Body(crests) else Fetched.Offline },
            Clock { 1_796_404_000_000L }
        )
        return CrestCache(ctx.resources, repo, ByteFetcher { url -> png(url) })
    }

    private fun card(slug: String?, fotmobId: String?, ysId: String?): MatchCard = MatchCard(
        matchKey = "2026-12-05|17:00|home|away",
        kickoffUtcMs = 1_796_404_000_000L,
        competitionAr = null, roundAr = null,
        homeNameAr = "\u0627\u0644\u0623\u0647\u0644\u064a", awayNameAr = "\u0627\u0644\u062e\u0635\u0645",
        homeSlug = slug, awaySlug = "other",
        homeFotmobId = fotmobId, awayFotmobId = null,
        live = null, goals = emptyList(), pairs = emptyList(),
        commentatorState = CommentatorState.UNKNOWN, commentatorNote = null,
        homeYsId = ysId
    )

    @Test
    fun aClubWithNoIdDrawsNoCrestEvenWhenItsSlugIsAnotherRowsName() {
        val c = cache()
        assertEquals("a club with no id must ask the crest file nothing", 0, c.warm(listOf(card("newcastle", null, null))))
        assertNull("the slug was answered as a name", c.crestOf(CrestKeys("newcastle", null, null)))
        assertNull(c.bitmap("newcastle"))
    }

    @Test
    fun twoClubsWithTheSameNameEachGetTheirOwnRowByItsId() {
        val c = cache()
        c.warm(listOf(card("al-ahly", null, "101745")))
        c.warm(listOf(card("other-club", "2530", null)))
        val egyptian = c.bitmap("ys:101745")
        val saudia = c.bitmap("fotmob:2530")
        assertNotNull("the ysscores id did not resolve", egyptian)
        assertNotNull("the fotmob id did not resolve", saudia)
        assertEquals("the ysscores id took the other row's crest", Color.RED, egyptian!!.getPixel(0, 0))
        assertEquals("the fotmob id took the other row's crest", Color.BLUE, saudia!!.getPixel(0, 0))
    }

    @Test
    fun theCrestIsKeptUnderTheIdThatFoundItAndNotUnderTheSlug() {
        val c = cache()
        c.warm(listOf(card("al-ahly", null, "101745")))
        assertNotNull(c.crestOf(CrestKeys("al-ahly", null, "101745")))
        assertNull("a crest was filed under a name, which is what a name lookup would then find", c.bitmap("al-ahly"))
    }
}
