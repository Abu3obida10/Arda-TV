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
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/**
 * The cache remembers when each crest key was last attempted, so a failed crest is not retried on every pass. That map
 * was a plain HashMap: a television that stays on for days sees a season's worth of clubs, and it kept every key for the
 * life of the process, in a cache whose bitmaps are otherwise capped at 240.
 *
 * Written as the thing that would go red: after a season's worth of distinct clubs the attempt map is still bounded.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrestAttemptMapStaysBoundedTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private fun png(): ByteArray {
        val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    /** A crest file naming [teams] clubs, each by its own ysscores id. */
    private fun crests(teams: Int): String {
        val rows = (1..teams).joinToString(",") { i ->
            """{"ys_team_id":$i,"fotmob_id":null,"name_ar":"\u0641\u0631\u064a\u0642 $i","name_latin":"team$i","crest":"https://imgs.ysscores.com/teams/$i.png","crest_source":"test"}"""
        }
        return """{"source":"test","generated_at":"2026-12-04T22:40:00Z","teams":[$rows]}"""
    }

    private fun card(i: Int): MatchCard = MatchCard(
        matchKey = "2026-12-05|17:00|$i|away",
        kickoffUtcMs = 1_796_404_000_000L,
        competitionAr = null, roundAr = null,
        homeNameAr = "\u0641\u0631\u064a\u0642 $i", awayNameAr = "\u0627\u0644\u062e\u0635\u0645",
        homeSlug = "team$i", awaySlug = "other",
        homeFotmobId = null, awayFotmobId = null,
        live = null, goals = emptyList(), pairs = emptyList(),
        commentatorState = CommentatorState.UNKNOWN, commentatorNote = null,
        homeYsId = i.toString()
    )

    @Test
    fun theAttemptMapDoesNotGrowWithEveryClubTheAppEverSees() {
        val teams = 600
        val repo = FeedRepository(
            RawFetcher { url -> if (url.contains("team_crests.json")) Fetched.Body(crests(teams)) else Fetched.Offline },
            Clock { 1_796_404_000_000L }
        )
        val bytes = png()
        // One pass, no budget: this test is about the map, not about how many crests a pass fetches.
        val cache = CrestCache(ctx.resources, repo, ByteFetcher { bytes }, maxPerPass = teams + 10, passBudgetMs = 120_000L)

        cache.warm((1..teams).map { card(it) })

        assertTrue(
            "the attempt map holds ${cache.attemptedCount} keys after $teams clubs: it is not bounded",
            cache.attemptedCount <= 512
        )
    }
}
