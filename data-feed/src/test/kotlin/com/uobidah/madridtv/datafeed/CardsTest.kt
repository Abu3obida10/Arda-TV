package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.Origin
import com.uobidah.madridtv.contracts.Side
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

private fun real(name: String): String =
    CardsTest::class.java.getResourceAsStream("/real/$name")?.readBytes()?.toString(Charsets.UTF_8) ?: fail("missing resource $name")

class CardsTest {
    private val rows by lazy { BroadcastParser.parse(real("match_channels.json")).also { assertTrue(it.issues.size <= 1, it.issues.toString()) }.value!!.first }
    private val scorers by lazy { ScorersParser.parse(real("match_scorers.json")).value!!.first }

    @Test fun broadcastRealCopy() {
        assertEquals(289, rows.size)
        val v = rows.first { it.matchKey == "2026-11-29|13:00|valencia|osasuna" }
        assertEquals("فالنسيا", v.home); assertEquals("Valencia CF", v.homeEn); assertEquals("valencia", v.homeSlug)
        assertEquals("10267", v.fotmobHomeId); assertEquals("5868150", v.fotmobMatchId); assertEquals("1933", v.ysChampionshipId)
        assertEquals("الجولة 14", v.roundAr); assertEquals(CommentatorState.ANNOUNCED, v.commentatorState)
        assertEquals("بي إن سبورت 3", v.pairs[0].channel); assertEquals("عبدالله الغامدي", v.pairs[0].commentator)
        assertEquals(Origin.YS, v.pairs[0].origin); assertEquals(setOf(Origin.YS, Origin.TELEGRAM, Origin.OTHER), v.pairs[0].originSet)
        assertEquals(3, v.pairs[0].sourceCount); assertEquals("ysscores.com", v.pairs[0].sourceLabel)
        assertTrue("Valencia" in v.homeNames && "فالنسيا" in v.homeNames)
        assertNull(v.venueAr); assertNull(v.refereeAr) // the file's junk "stadium" field is never used as a venue
    }

    @Test fun commentatorStatesAndPairRules() {
        assertEquals(1, rows.count { it.matchKey == "2026-12-04|19:00|mc-algiers|zamalek-sc" })
        assertEquals(CommentatorState.ANNOUNCED, rows.first { it.matchKey == "2026-12-04|19:00|mc-algiers|zamalek-sc" }.commentatorState)
        assertEquals(18, rows.count { it.commentatorState == CommentatorState.UNKNOWN })
        assertEquals(CommentatorState.UNKNOWN, BroadcastParser.commentatorState("confirmed", false))
        assertEquals(CommentatorState.UNKNOWN, BroadcastParser.commentatorState("something-new", true))
        assertTrue(rows.all { r -> r.pairs.all { it.channel.isNotEmpty() } })
        // a source label we have no enum for is not turned into another origin
        assertTrue(rows.any { r -> r.pairs.any { it.origin == null } })
        assertEquals(0, BroadcastParser.parse("""{"schema":2,"matches":[{"match_key":"k"}]}""").value!!.first.size)
        assertNull(BroadcastParser.parse("""{"schema":3,"matches":[]}""").value)
    }

    @Test fun scorersRealCopy() {
        assertEquals(109, scorers.size)
        val rm = scorers.first { it.matchKey == "2026-12-02|18:00|real-sociedad|real-madrid" }
        assertEquals(0, rm.scoreHome); assertEquals(4, rm.scoreAway); assertEquals(4, rm.goals.size)
        assertEquals("إدواردو كامافينجا", rm.goals[0].playerNameAr); assertEquals(Side.AWAY, rm.goals[0].side); assertEquals(51, rm.goals[0].minute)
        assertEquals(GoalState.CONFIRMED, rm.goals[0].state)
        val all = scorers.flatMap { it.goals }
        assertEquals(15, all.count { it.type == "disallowed" })
        assertTrue(all.filter { it.type == "disallowed" }.all { it.state == GoalState.CANCELLED })
        assertEquals(345, all.size) // 349 published, 4 without a scorer name are dropped, not given a name
        assertEquals(5, all.count { it.type == "unknown" })
        assertTrue(all.any { it.state == GoalState.UNCONFIRMED })
    }

    @Test fun goalWithoutNameIsDroppedAndReported() {
        val p = ScorersParser.parse("""{"schema":1,"rows":[{"match_key":"k","date":"d","kickoff_utc":"2026-12-02T18:00:00Z","competition":"c","home_name_ar":"h","away_name_ar":"a","final_score":[1,0],"scorers":[{"player_name_ar":null,"side":"home","minute":63}]}]}""")
        assertEquals(0, p.value!!.first[0].goals.size); assertEquals(1, p.issues.size)
        assertEquals(1, p.value!!.first[0].scoreHome)
    }

    @Test fun cardsJoinByExactKeyOnly() {
        val live = Mapping.liveScores(FeedParsers.matchLive(real("match_live.json")).value!!).value
        val now = IsoTime.parse("2026-12-04T15:30:00Z")!!
        val cards = CardJoin.cards(rows, live, scorers, null, emptyMap(), now)
        assertEquals(289, cards.size)
        assertEquals(139, cards.count { it.live != null })
        assertTrue(cards.zipWithNext().all { (a, b) -> a.kickoffUtcMs <= b.kickoffUtcMs })
        val rm = cards.first { it.matchKey == "2026-12-02|18:00|real-sociedad|real-madrid" }
        assertEquals(4, rm.goals.size); assertNotNull(rm.live); assertEquals(4, rm.live!!.scoreAway)
        assertEquals("real-madrid", rm.awaySlug)
        assertEquals(rows.first { it.matchKey == rm.matchKey }.fotmobAwayId, rm.awayFotmobId)
        // a card with no live row has no live score, not a 0-0
        val noLive = cards.first { it.live == null }
        assertNull(noLive.live); assertTrue(noLive.goals.isEmpty() || scorers.any { it.matchKey == noLive.matchKey })
        // "not announced yet" is withdrawn once kickoff has passed
        val started = cards.first { r -> rows.first { it.matchKey == r.matchKey }.commentatorState == CommentatorState.NOT_ANNOUNCED_YET && r.kickoffUtcMs < now }
        assertEquals(CommentatorState.UNKNOWN, started.commentatorState)
        val future = cards.first { r -> rows.first { it.matchKey == r.matchKey }.commentatorState == CommentatorState.NOT_ANNOUNCED_YET && r.kickoffUtcMs > now }
        assertEquals(CommentatorState.NOT_ANNOUNCED_YET, future.commentatorState)
    }

    @Test fun inPlayGoalsComeFromTicksAndAnUnnamedOneIsKeptWithoutAName() {
        val feed = FeedParsers.liveTicks("""{"schema":1,"paused":false,"matches":{"k":{"status":"LIVE","held_events":0,"stale":false,"events":[{"type":"goal","team":"home","minute":10,"player":"X","state":"unconfirmed"},{"type":"goal","team":"away","minute":20,"player":null,"state":"unconfirmed"}]}}}""").value!!
        val row = rows[0].copy(matchKey = "k", kickoffUtcMs = 0)
        val cards = CardJoin.cards(listOf(row), emptyList(), emptyList(), Mapping.liveTicks(feed).value, Mapping.tickEvents(feed).value, 1_000)
        assertEquals(2, cards[0].goals.size); assertEquals("X", cards[0].goals[0].playerNameAr); assertEquals("", cards[0].goals[1].playerNameAr); assertEquals(GoalState.UNCONFIRMED, cards[0].goals[0].state)
        // paused feed: leftovers are not used
        val paused = FeedParsers.liveTicks("""{"schema":1,"paused":true,"matches":{"k":{"status":"LIVE","held_events":0,"stale":false,"events":[{"type":"goal","team":"home","minute":10,"player":"X","state":"confirmed"}]}}}""").value!!
        val c2 = CardJoin.cards(listOf(row), emptyList(), emptyList(), Mapping.liveTicks(paused).value, Mapping.tickEvents(paused).value, 1_000)
        assertTrue(c2[0].goals.isEmpty())
    }

    @Test fun daysGroupByLocalCalendarDay() {
        val cairo = TimeZone.getTimeZone("Africa/Cairo") // UTC+2 in December
        val mk = { k: String, t: String -> rows[0].copy(matchKey = k, kickoffUtcMs = IsoTime.parse(t)!!) }
        val cards = CardJoin.cards(listOf(mk("a", "2026-12-04T21:59:00Z"), mk("b", "2026-12-04T22:00:00Z"), mk("c", "2026-12-05T10:00:00Z")), emptyList(), emptyList(), null, emptyMap(), 0)
        val d = CardJoin.days(cards, cairo)
        assertEquals(listOf("2026-12-04", "2026-12-05"), d.map { it.date })
        assertEquals(listOf("a"), d[0].cards.map { it.matchKey }); assertEquals(listOf("b", "c"), d[1].cards.map { it.matchKey })
    }

    @Test fun repositoryMatchCardsAndFallback() {
        // The card path reads five files, not four: match_center.json carries the per-match team ids the crests are
        // joined on and the scorers' faces. It was added to FeedRepository without being added here, so this list is
        // the stale side of that change. Every file the card path reads belongs in it, and a good read of all five is
        // the only read that may report no gaps.
        val files = listOf("match_channels.json", "match_live.json", "match_scorers.json", "live_ticks.json", "match_center.json").associateWith { real(it) }
        var net = true
        val repo = FeedRepository({ u -> if (!net) Fetched.Offline else if (u.contains("workers.dev")) Fetched.HttpStatus(500) else files[u.substringAfterLast('/')]?.let { Fetched.Body(it) } ?: Fetched.HttpStatus(404) }, { 10_000L })
        val ok = repo.matchCards() as DataResult.Ok
        assertEquals(289, ok.value.size)
        // The gap list names the overlay feeds that were not Ok on a read the cards still built from, so a red here has
        // to say which one instead of failing bare: match_live, match_scorers, live_ticks or match_center.
        assertTrue(repo.lastCardGaps().isEmpty(), "gaps on a good read: ${repo.lastCardGaps()}")
        net = false
        val f = repo.matchCards() as DataResult.Failure
        assertEquals(FailureReason.OFFLINE, f.reason); assertEquals(289, f.fallback!!.value.size); assertTrue(f.fallback!!.servedFromCache)
        // Offline, all four overlay reads fail, so all four are named, in the order matchCards appends them.
        assertEquals(listOf("match_live", "match_scorers", "live_ticks", "match_center"), repo.lastCardGaps())
    }

    @Test fun cardsWithoutAnyBroadcastCopyIsAFailureWithoutFallback() {
        val repo = FeedRepository({ Fetched.HttpStatus(404) }, { 0L })
        val f = repo.matchCards() as DataResult.Failure
        assertEquals(FailureReason.NOT_FOUND, f.reason); assertNull(f.fallback)
    }
}
