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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/**
 * A crest is drawn at about fifty pixels on a card. The bytes behind it are whatever the publisher put there, and the
 * cache keeps up to 240 of them: decoded at their own size, one poster-sized PNG is sixteen megabytes in the heap and a
 * schedule of them is more memory than his television has. The decode is bounded, and a file that cannot be decoded is a
 * crest that is not cached rather than a throw on the pass's thread.
 *
 * Written as the thing that would go red: a 1600x1600 crest comes back no larger than the bound, and it is still the
 * right crest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrestsAreDecodedBoundedTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private val poster = "https://imgs.ysscores.com/teams/150/poster.png"

    private val crests = """
    {"source":"test","generated_at":"2026-12-04T22:40:00Z","teams":[
      {"ys_team_id":101745,"fotmob_id":null,"name_ar":"\u0627\u0644\u0623\u0647\u0644\u064a","name_latin":"al-ahly","crest":"$poster","crest_source":"test"}
    ]}
    """

    /** 1600x1600 of flat red: ten megabytes decoded, and a real PNG so the bounds pass has something to read. */
    private fun posterBytes(): ByteArray {
        val bmp = Bitmap.createBitmap(1600, 1600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun cache(bytes: ByteArray): CrestCache {
        val repo = FeedRepository(
            RawFetcher { url -> if (url.contains("team_crests.json")) Fetched.Body(crests) else Fetched.Offline },
            Clock { 1_796_404_000_000L }
        )
        return CrestCache(ctx.resources, repo, ByteFetcher { bytes })
    }

    private fun card(): MatchCard = MatchCard(
        matchKey = "2026-12-05|17:00|home|away",
        kickoffUtcMs = 1_796_404_000_000L,
        competitionAr = null, roundAr = null,
        homeNameAr = "\u0627\u0644\u0623\u0647\u0644\u064a", awayNameAr = "\u0627\u0644\u062e\u0635\u0645",
        homeSlug = "al-ahly", awaySlug = "other",
        homeFotmobId = null, awayFotmobId = null,
        live = null, goals = emptyList(), pairs = emptyList(),
        commentatorState = CommentatorState.UNKNOWN, commentatorNote = null,
        homeYsId = "101745"
    )

    @Test
    fun aCrestIsDecodedAtADrawableSizeAndNotAtTheFilesOwnSize() {
        val c = cache(posterBytes())
        assertEquals("the crest was not fetched", 1, c.warm(listOf(card())))
        val bmp = c.bitmap("ys:101745")
        assertNotNull("a decodable crest was dropped", bmp)
        assertTrue(
            "decoded at ${bmp!!.width}x${bmp.height}: 240 of these is the heap gone on a 1 GB device",
            bmp.width <= 320 && bmp.height <= 320
        )
        assertEquals("the bounded decode is not the crest that was fetched", Color.RED, bmp.getPixel(0, 0))
    }

    @Test
    fun aCrestThatIsNotAnImageIsNotCachedAndDoesNotThrow() {
        val c = cache("this is not a png".toByteArray())
        assertEquals("bytes that are not an image were counted as a crest", 0, c.warm(listOf(card())))
        assertTrue(c.bitmap("ys:101745") == null)
    }
}
