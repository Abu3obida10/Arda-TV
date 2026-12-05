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

    /** A fresh lane row wins the clock; the score stays match_live's, because the lane is not a source of scores. */
    @Test fun theLanesClockBeatsTheRepoCopyAndTheScoreDoesNot() {
        val lane = LiveTickMatch("k", "LIVE", false, 0, 77, "77'", null)
        val shown = CardJoin.fresherOf(repoCopy, lane, liveLaneFresh = true)!!
        assertEquals("77'", shown.minute)
        assertFalse(shown.minuteStale)
        assertEquals(0, shown.scoreHome)
        assertEquals(0, shown.scoreAway)
        assertEquals(LiveStatus.LIVE, shown.status)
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
