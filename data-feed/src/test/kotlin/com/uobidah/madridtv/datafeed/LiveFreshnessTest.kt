package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveScore
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.LiveTickMatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

private fun liveFixture(name: String): String =
    LiveFreshnessTest::class.java.getResourceAsStream("/real/$name")?.readBytes()?.toString(Charsets.UTF_8)
        ?: fail("missing resource $name")

/**
 * The live score he sees must be the lane's own reading, not the repo copy of match_live.json, which lags by minutes.
 * These tests hold that line: the worker is the live path, the repo copy is only the fallback, and a fallback clock is
 * marked behind instead of being passed off as the current minute.
 */
class LiveFreshnessTest {
    private class Recorder(private val files: Map<String, String>, private val worker: String?) : RawFetcher {
        val seen = ArrayList<String>()
        override fun get(url: String): Fetched {
            seen += url
            if (url.contains("workers.dev")) return worker?.let { Fetched.Body(it) } ?: Fetched.Offline
            return files[url.substringAfterLast('/')]?.let { Fetched.Body(it) } ?: Fetched.HttpStatus(404)
        }
    }

    private class Tm(private val t: Long) : Clock { override fun nowMs() = t }

    private val repoFiles = listOf("match_live.json", "match_channels.json", "match_scorers.json", "live_ticks.json")
        .associateWith { liveFixture(it) }

    private val repoCopy = LiveScore(
        matchKey = "k", ysMatchId = null, date = "2026-12-04", kickoffUtcMs = 0L,
        homeAr = "\u0627\u0644\u0646\u0635\u0631", awayAr = "\u0627\u0644\u0642\u0627\u062f\u0633\u064a\u0629", competitionAr = null,
        status = LiveStatus.LIVE, minute = "70'", scoreHome = 0, scoreAway = 0,
        stadiumAr = null, refereeAr = null, channelAr = null, commentatorAr = null,
        state = "two_source_agree", sourceUrl = null, readAtMs = 0L,
    )

    /** While the worker answers, the live path reads the worker and never the repo copy of live_ticks.json. */
    @Test fun livePathNeverReadsTheRepoCopyWhenTheWorkerAnswers() {
        val net = Recorder(repoFiles, liveFixture("worker_live_ticks.json"))
        val repo = FeedRepository(net, Tm(0))
        assertTrue(repo.liveTicks() is DataResult.Ok)
        assertTrue(repo.liveTickEvents() is DataResult.Ok)
        assertEquals(true, repo.liveTicksFromWorker())
        val liveReads = net.seen.filter { it.endsWith("live_ticks.json") }
        assertTrue(liveReads.isNotEmpty(), "the live path made no read at all")
        assertTrue(liveReads.all { it.contains("workers.dev") }, "the live path read the repo copy: $liveReads")
    }

    /** A fresh lane row wins the clock; with no count of its own it never touches the score. */
    @Test fun theLanesClockBeatsTheRepoCopyAndTheScoreDoesNot() {
        val lane = LiveTickMatch("k", "LIVE", false, 0, 77, "77'", null)
        val shown = CardJoin.fresherOf(repoCopy, lane, liveLaneFresh = true)!!
        assertEquals("77'", shown.minute)
        assertFalse(shown.minuteStale)
        assertEquals(0, shown.scoreHome)
        assertEquals(0, shown.scoreAway)
        assertEquals(LiveStatus.LIVE, shown.status)
    }

    /**
     * His report on 2026-12-05: Man Utd v Coventry sat at مباشر 32' with no score at all. match_live.json had not been
     * republished since before the delayed kickoff (status delayed, score null) while the lane was in play with a
     * confirmed 3-0. The lane's count is keyed by the same match_key, so it needs no side guess and can fill the card.
     */
    @Test fun aConfirmedLaneCountFillsTheScoreTheRepoCopyDoesNotHave() {
        val behind = repoCopy.copy(status = LiveStatus.NOT_STARTED, minute = null, scoreHome = null, scoreAway = null)
        val lane = LiveTickMatch("k", "LIVE", false, 0, 35, "35'", null, homeGoals = 3, awayGoals = 0, scoreConfidence = "confirmed")
        val shown = CardJoin.fresherOf(behind, lane, liveLaneFresh = true)!!
        assertEquals(LiveStatus.LIVE, shown.status)
        assertEquals("35'", shown.minute)
        assertEquals(3, shown.scoreHome)
        assertEquals(0, shown.scoreAway)
    }

    /** A confirmed lane count is fresher than the lagging file, so it corrects a number the file still carries. */
    @Test fun aConfirmedLaneCountCorrectsTheRepoCopy() {
        val lane = LiveTickMatch("k", "LIVE", false, 0, 35, "35'", null, homeGoals = 3, awayGoals = 1, scoreConfidence = "confirmed")
        val shown = CardJoin.fresherOf(repoCopy, lane, liveLaneFresh = true)!!
        assertEquals(3, shown.scoreHome)
        assertEquals(1, shown.scoreAway)
    }

    /** A single-source count fills a hole and never overwrites the published file's own number. */
    @Test fun aSingleSourceCountOnlyFillsAHole() {
        val lane = LiveTickMatch("k", "LIVE", false, 0, 35, "35'", null, homeGoals = 3, awayGoals = 0, scoreConfidence = "single")
        val kept = CardJoin.fresherOf(repoCopy, lane, liveLaneFresh = true)!!
        assertEquals(0, kept.scoreHome)
        assertEquals(0, kept.scoreAway)
        val hole = repoCopy.copy(scoreHome = null, scoreAway = null)
        val filled = CardJoin.fresherOf(hole, lane, liveLaneFresh = true)!!
        assertEquals(3, filled.scoreHome)
        assertEquals(0, filled.scoreAway)
    }

    /** A disputed count, an empty one, or a row with no count at all never puts a number on the card. */
    @Test fun aDisputedOrAbsentCountIsNeverShown() {
        val hole = repoCopy.copy(scoreHome = null, scoreAway = null)
        val disputed = LiveTickMatch("k", "LIVE", false, 0, 35, "35'", null, homeGoals = 2, awayGoals = 2, scoreConfidence = "disputed")
        assertTrue(CardJoin.fresherOf(hole, disputed, liveLaneFresh = true)!!.scoreHome == null)
        val none = LiveTickMatch("k", "LIVE", false, 0, 35, "35'", null, homeGoals = 2, awayGoals = 2, scoreConfidence = "none")
        assertTrue(CardJoin.fresherOf(hole, none, liveLaneFresh = true)!!.scoreHome == null)
        val noCount = LiveTickMatch("k", "LIVE", false, 0, 35, "35'", null)
        assertTrue(CardJoin.fresherOf(hole, noCount, liveLaneFresh = true)!!.scoreHome == null)
    }

    /** No lane word for the match, no fresh lane read, or a lane row that lost its source: the clock is marked behind. */
    @Test fun withoutAFreshLaneWordTheClockIsMarkedBehind() {
        val lane = LiveTickMatch("k", "LIVE", false, 0, 77, "77'", null)
        assertTrue(CardJoin.fresherOf(repoCopy, lane, liveLaneFresh = false)!!.minuteStale)
        assertTrue(CardJoin.fresherOf(repoCopy, lane.copy(stale = true), liveLaneFresh = true)!!.minuteStale)
        assertTrue(CardJoin.fresherOf(repoCopy, null, liveLaneFresh = true)!!.minuteStale)
    }

    /** End to end on the real copies: with the worker down, every in-play card says its clock is behind. */
    @Test fun repoFallbackMarksInPlayCardsBehind() {
        val net = Recorder(repoFiles, null)
        val repo = FeedRepository(net, Tm(0))
        val cards = (repo.matchCards() as DataResult.Ok).value
        assertEquals(false, repo.liveTicksFromWorker())
        val inPlay = cards.filter { it.live?.status == LiveStatus.LIVE }
        assertTrue(inPlay.isNotEmpty(), "no in-play card in the fixtures")
        assertTrue(inPlay.all { it.live!!.minuteStale }, "an in-play card kept a clock taken from the repo copy")
    }
}
