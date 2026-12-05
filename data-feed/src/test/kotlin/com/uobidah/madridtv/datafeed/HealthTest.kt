package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

private fun res(name: String): String =
    HealthTest::class.java.getResourceAsStream("/real/$name")?.readBytes()?.toString(Charsets.UTF_8) ?: fail("missing resource $name")

class HealthTest {
    private val fav by lazy { FeedParsers.favorites(res("favorites_1204.json")).value!! }
    private fun state(key: String) = FavoriteState.of(fav.matches.first { it.matchKey == key })

    @Test fun laneLateOnlyOverTwiceCadence() {
        val t0 = 1_000_000_000_000L
        val stamp = CycleStamp(t0, listOf(
            LaneStamp("scores", t0 - 14 * 60_000, 7.5), LaneStamp("channels", t0 - 61 * 60_000, 30.0),
            LaneStamp("lineups", t0 - 60 * 60_000, 30.0), LaneStamp("commentators", t0 - 5 * 3_600_000, null), LaneStamp("stats", null, 30.0)))
        val h = FeedHealth.lanes(stamp, t0).associateBy { it.lane }
        assertEquals(LaneStatus.FRESH, h.getValue("scores").status)      // 14 min <= 15
        assertEquals(LaneStatus.LATE, h.getValue("channels").status)     // 61 > 60
        assertEquals(LaneStatus.FRESH, h.getValue("lineups").status)     // exactly 2x is not late
        assertEquals(LaneStatus.NO_SCHEDULE, h.getValue("commentators").status); assertNull(h.getValue("commentators").noteAr)
        assertEquals(LaneStatus.NEVER_RUN, h.getValue("stats").status)
        assertEquals("آخر تحديث قبل ساعة", h.getValue("channels").noteAr)
    }

    @Test fun realCycleStampParses() {
        val s = FeedParsers.cycleStamp(res("cycle_stamp_1204.json")).value!!
        assertTrue(s.lanes.any { it.lane == "commentators" && it.cadenceMin == null })
        val h = FeedHealth.lanes(s, s.cycleAtUtcMs!!)
        assertEquals(LaneStatus.NO_SCHEDULE, h.first { it.lane == "commentators" }.status)
    }

    @Test fun liveHealthUsesWorkerStaleMs() {
        fun feed(stale: Long?, paused: Boolean?) = LiveTickFeed(1L, stale, paused, null, emptyList())
        assertFalse(FeedHealth.live(feed(1_000, false)).stale)
        val late = FeedHealth.live(feed(20 * 60_000, false)); assertTrue(late.stale); assertEquals("آخر تحديث قبل 20 دقيقة", late.noteAr)
        assertFalse(FeedHealth.live(feed(99 * 60_000, true)).stale) // paused: nothing is claimed
        val unknown = FeedHealth.live(feed(null, false)); assertFalse(unknown.stale); assertNull(unknown.ageMs)
    }

    @Test fun favouritesSettledOnlyWhenClean() {
        val ok = state("2026-12-09|20:00|arsenal|real-madrid".let { k -> fav.matches.first { it.date == "2026-12-09" }.matchKey })
        assertTrue(ok.kickoffSettled); assertEquals(4, ok.sourceCount); assertTrue("bbc_sport" in ok.sources)
        val osasuna = FavoriteState.of(fav.matches.first { it.date == "2026-12-13" && it.home == "ريال مدريد" })
        assertFalse(osasuna.kickoffSettled); assertEquals("disagree", osasuna.agreement)
        val ahly = FavoriteState.of(fav.matches.first { it.date == "2026-12-14" })
        assertEquals("agree", ahly.agreement); assertFalse(ahly.kickoffSettled) // the label says agree, the outlier says not settled
        assertEquals("kooora", ahly.outlier!!.source); assertEquals(false, ahly.outlier!!.reRead)
    }

    @Test fun everyDec8To14FavouriteLabelMatchesFeed() {
        for (f in fav.matches.filter { it.date!! >= "2026-12-08" }) {
            val s = FavoriteState.of(f)
            assertEquals(f.kickoffSources.size, s.sourceCount, f.matchKey)
            assertEquals(f.kickoffAgreement, s.agreement)
        }
    }

    @Test fun scorerAuditFlagsAndDemotes() {
        val rows = ScorersParser.parse(res("match_scorers_1204.json")).value!!.first
        val bad = rows.mapNotNull { ScorerAudit.of(it) }.filter { !it.consistent }.associateBy { it.matchKey }
        assertTrue(bad.isNotEmpty())
        val dakhlia = bad.getValue("2026-12-04|12:30|el-dakhlia-sc|tanta-sc")
        assertEquals(2, dakhlia.missingHome); assertEquals(0, dakhlia.surplusAway)
        val proxy = rows.first { it.matchKey == "2026-12-04|12:30|proxy-fc|la-viena-fc" }
        val applied = ScorerAudit.applied(proxy)
        for (sd in listOf(Side.HOME, Side.AWAY)) assertTrue(applied.goals.count { it.side == sd && it.state == GoalState.UNCONFIRMED } >= 1)
        assertTrue(ScorerAudit.of(applied)!!.let { it.countedHome == 2 }) // still listed, shown unconfirmed, never deleted
        val tersana = bad.getValue("2026-12-04|12:30|tersana-fc|entag-el-harby"); assertEquals(1, tersana.surplusHome)
    }

    @Test fun satelliteUsesDisplayAndKeepsFreshness() {
        val p = FeedParsers.satellite(res("match_satellite.json"))
        val f = p.value!!
        assertEquals(124, f.matches.size)
        assertNotNull(f.freshness); assertEquals(emptyList(), f.staleSources)
        assertEquals(30, f.freshness!!.first { it.source == "live-feed" }.ageMin)
        val e = f.matches.first { it.matchKey == "2026-12-04|12:40|neom-sc|al-kholood-club" }.confirmed.single()
        assertEquals("Thmanyah 2", e.channelRaw); assertEquals("ثمانية 2", SatelliteView.channelText(e))
        assertNull(SatelliteView.channelText(e.copy(channelDisplay = ""))) // empty display never falls back to the raw spelling
        assertNull(SatelliteView.channelText(e.copy(channelDisplay = null)))
    }

    @Test fun oldSatelliteFileHasNoFreshnessBlock() {
        val f = FeedParsers.satellite("""{"schema":"match-satellite/1","generated_at_utc":"2026-12-04T17:05:45Z","matches":[]}""").value!!
        assertNull(f.freshness); assertNull(SatelliteView.staleSources(f)) // unknown, not "none stale"
    }
}
