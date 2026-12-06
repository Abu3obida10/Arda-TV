package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.datafeed.Clock
import com.uobidah.madridtv.datafeed.FeedRepository
import com.uobidah.madridtv.datafeed.Fetched
import com.uobidah.madridtv.datafeed.RawFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * match_stats names most matches by a key no other file uses any more, and the FotMob id is the one exact value the two
 * files share. It links only on an exact id, only when exactly one stats row claims it: a wrong match on the page is
 * worse than no stats at all.
 */
class StatsJoinByFotmobTest {

    private fun channels(key: String, fotmob: String?, ys: String? = null) = """
        {"schema":2,"matches":[{"match_key":"$key","date":"2026-12-06","kickoff_gmt":"18:00","kickoff_utc":"2026-12-06T18:00:00Z",
        "home":"هوم","away":"أواي","status":"confirmed","commentator_state":"none",
        ${if (fotmob == null) "" else "\"fotmob_match_id\":\"$fotmob\","}
        ${if (ys == null) "" else "\"ys_match_id\":\"$ys\","}
        "legacy_keys":["old|key"],"pairs":[]}]}
    """.trimIndent()

    private fun stats(rows: String) = """{"schema":1,"matches":[$rows]}"""

    private fun statsRow(key: String, fotmob: String?, statValue: Int) = """
        {"match_key":"$key",${if (fotmob == null) "" else "\"fotmob_match_id\":\"$fotmob\","}
         "kickoff_utc":"2026-12-06T18:00:00Z","state":"finished","home_name_ar":"هوم","away_name_ar":"أواي",
         "stats":[{"key":"possession","label_ar":"الاستحواذ","home":$statValue,"away":50}]}
    """.trimIndent()

    private fun loader(channelsJson: String, statsJson: String): MatchDetailsLoader {
        val files = mapOf("match_channels.json" to channelsJson, "match_stats.json" to statsJson)
        val net = RawFetcher { url ->
            files[url.substringAfterLast('/')]?.let { Fetched.Body(it) } ?: Fetched.HttpStatus(404)
        }
        return MatchDetailsLoader(FeedRepository(net, object : Clock { override fun nowMs() = 1_766_000_000_000L }))
    }

    private fun card(repo: FeedRepository) = (repo.matchCards() as DataResult.Ok).value.single()

    private fun load(channelsJson: String, statsJson: String) = run {
        val files = mapOf("match_channels.json" to channelsJson, "match_stats.json" to statsJson)
        val net = RawFetcher { url -> files[url.substringAfterLast('/')]?.let { Fetched.Body(it) } ?: Fetched.HttpStatus(404) }
        val repo = FeedRepository(net, object : Clock { override fun nowMs() = 1_766_000_000_000L })
        val c = card(repo)
        val d = (MatchDetailsLoader(repo).load(c).details as DataResult.Ok).value
        d to c
    }

    @Test
    fun aCardWhoseKeyMissesTakesTheStatsRowWithItsOwnFotmobId() {
        val (d, c) = load(channels("2026-12-06|18:00|new|key", "6580844"), stats(statsRow("2026-12-06|18:00|old|key", "6580844", 61)))
        assertEquals("6580844", c.fotmobMatchId)
        assertEquals(1, d.stats.size)
        assertEquals(61.0, d.stats.single().home!!, 0.001)
    }

    @Test
    fun theCurrentKeyStillWinsWhenBothExist() {
        val (d, _) = load(channels("2026-12-06|18:00|new|key", "6580844"), stats(statsRow("2026-12-06|18:00|new|key", "9999999", 12)))
        assertEquals(12.0, d.stats.single().home!!, 0.001)
    }

    @Test
    fun aLegacyKeyIsAskedBeforeTheId() {
        val (d, _) = load(channels("2026-12-06|18:00|new|key", "6580844"), stats(statsRow("old|key", "1111111", 7)))
        assertEquals(7.0, d.stats.single().home!!, 0.001)
    }

    @Test
    fun twoRowsClaimingTheSameIdLinkToNothing() {
        val rows = statsRow("2026-12-06|18:00|a|b", "6580844", 61) + "," + statsRow("2026-12-06|18:00|c|d", "6580844", 39)
        val (d, _) = load(channels("2026-12-06|18:00|new|key", "6580844"), stats(rows))
        assertTrue("an id two rows share must link to neither", d.stats.isEmpty())
    }

    @Test
    fun aCardWithoutTheIdGetsNoStatsRatherThanAGuess() {
        val (d, _) = load(channels("2026-12-06|18:00|new|key", null), stats(statsRow("2026-12-06|18:00|other|key", "6580844", 61)))
        assertTrue(d.stats.isEmpty())
    }
}
