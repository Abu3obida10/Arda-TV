package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.LiveStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

private fun real(name: String): String =
    FeedTest::class.java.getResourceAsStream("/real/$name")?.readBytes()?.toString(Charsets.UTF_8) ?: fail("missing resource $name")

class FeedTest {
    @Test fun isoTimeRoundTrips() {
        assertEquals(1796397219_000L, IsoTime.parse("2026-12-04T15:13:39Z"))
        assertEquals("2026-12-04T15:13:39.000Z", IsoTime.format(1796397219_000L))
        assertEquals(1796397219_551L, IsoTime.parse("2026-12-04T15:13:39.551Z"))
        assertNull(IsoTime.parse("2026-12-04 15:13"))
        assertEquals("1970-01-01T00:00:00.000Z", IsoTime.format(0))
    }

    @Test fun jsonHandlesEscapesAndRejectsGarbage() {
        val v = Json.parse("""{"a":"\u0627\n\"x","b":[1,2.5,null,true]}""") as JsonObj
        assertEquals("\u0627\n\"x", (v["a"] as JsonStr).value)
        assertEquals(4, (v["b"] as JsonArr).items.size)
        assertTrue(runCatching { Json.parse("{\"a\":1,}") }.isFailure)
        assertTrue(runCatching { Json.parse("{} x") }.isFailure)
    }

    @Test fun matchLiveRealCopy() {
        val p = FeedParsers.matchLive(real("match_live.json"))
        val rows = p.value!!
        assertEquals(139, rows.size)
        assertEquals(109, rows.count { it.status == MatchStatus.Finished })
        assertEquals(29, rows.count { it.status == MatchStatus.NotStarted })
        assertEquals(1, rows.count { it.status == MatchStatus.Live })
        assertTrue(p.issues.isEmpty(), p.issues.toString())
        val au = rows.first { it.matchKey == "2026-12-01|12:30|australia-u17|senegal-u17" }
        assertEquals("6831643", au.ysMatchId); assertEquals(0, au.scoreHome); assertEquals(2, au.scoreAway)
        assertEquals("أستراليا", au.homeAr); assertEquals("قاسم الشمري", au.commentatorAr)
        // absent stays absent: a match that has not started has no score, not 0
        val ns = rows.first { it.status == MatchStatus.NotStarted }
        assertNull(ns.minuteText)
        // every not-started row in the real copy has no score; absent stays null, never 0
        rows.filter { it.status == MatchStatus.NotStarted }.forEach { assertNull(it.scoreHome); assertNull(it.scoreAway) }
    }

    @Test fun matchLiveMapsToContractWithoutDefaults() {
        val rows = FeedParsers.matchLive(real("match_live.json")).value!!
        val m = Mapping.liveScores(rows)
        assertEquals(139, m.value.size)
        val finished = m.value.first { it.status == LiveStatus.FINISHED }
        assertNotNull(finished.scoreHome)
        assertTrue(m.value.filter { it.status == LiveStatus.NOT_STARTED }.all { it.minute == null })
    }

    @Test fun rowWithoutRequiredFieldIsDroppedNotRepaired() {
        val json = """{"schema":1,"rows":[{"match_key":"k1","home_ar":"a","away_ar":"b","status":"live"},{"home_ar":"a","away_ar":"b","status":"live"}]}"""
        val p = FeedParsers.matchLive(json)
        assertEquals(1, p.value!!.size)
        assertEquals(1, p.issues.size)
        // k1 lacks date/kickoff/state/read_at: the contract needs them, so it is dropped when mapping
        val m = Mapping.liveScores(p.value!!)
        assertEquals(0, m.value.size); assertEquals(1, m.issues.size)
    }

    @Test fun unknownStatusAndSchemaAreNeverGuessed() {
        val p = FeedParsers.matchLive("""{"schema":1,"rows":[{"match_key":"k","home_ar":"a","away_ar":"b","status":"postponed"}]}""")
        assertEquals(MatchStatus.Unknown, p.value!![0].status); assertEquals("postponed", p.value!![0].statusRaw)
        assertNull(FeedParsers.matchLive("""{"schema":2,"rows":[]}""").value)
        assertNull(FeedParsers.matchLive("not json").value)
        assertNull(FeedParsers.liveTicks("""{"schema":1}""").value)
    }

    @Test fun wrongTypedFieldReadsAsAbsentAndIsReported() {
        val p = FeedParsers.matchLive("""{"schema":1,"rows":[{"match_key":"k","home_ar":"a","away_ar":"b","status":"live","score_home":"2"}]}""")
        assertNull(p.value!![0].scoreHome)
        assertTrue(p.issues.any { it.path.endsWith("score_home") })
    }

    @Test fun liveTicksRealCopy() {
        val f = FeedParsers.liveTicks(real("live_ticks.json")).value!!
        assertEquals(15, f.matches.size)
        assertEquals(false, f.paused)
        val live = f.matches.single { it.isLive }
        assertEquals(13, live.minute); assertEquals("13'", live.minuteText); assertEquals("1st Half", live.statusText)
        assertEquals("none", live.confidenceScore)
        val ended = f.matches.first { it.matchKey == "2026-12-03|12:30|pharco-fc|ismaily-sc" }
        assertEquals(2, ended.homeGoals); assertNull(ended.minute)
        val masar = f.matches.first { it.matchKey == "2026-12-04|12:30|masar|mega-sport" }
        assertEquals(2, masar.events.count { it.isCancelled })
        assertNull(masar.events[0].player)
        val ev = Mapping.tickEvents(f).value[masar.matchKey]!!
        assertTrue(ev.any { it.state == GoalState.CANCELLED })
        assertTrue(ev.any { it.state == GoalState.UNCONFIRMED })
        val t = Mapping.liveTicks(f)
        assertEquals(15, t.value.matches.size); assertEquals(false, t.value.paused)
        assertEquals(13, t.value.matches.values.single { it.status == "LIVE" }.minute)
    }

    @Test fun unknownEventStateIsDroppedNotShownAsConfirmed() {
        val json = """{"schema":1,"paused":false,"matches":{"k":{"status":"LIVE","held_events":0,"stale":false,"events":[{"type":"goal","team":"home","state":"weird"},{"type":"goal","team":"away","state":"confirmed","minute":5}]}}}"""
        val f = FeedParsers.liveTicks(json).value!!
        val e = Mapping.tickEvents(f)
        assertEquals(1, e.value["k"]!!.size); assertEquals(1, e.issues.size)
    }

    @Test fun matchStatsRealCopy() {
        val p = FeedParsers.matchStats(real("match_stats.json"))
        val f = p.value!!
        assertEquals(302, f.matches.size)
        assertEquals(27, f.unkeyedFixtures.size)
        assertTrue(p.issues.isEmpty(), p.issues.take(5).toString())
        val first = f.matches[0]
        assertEquals(34, (first.stat("possession")!!.home as StatValue.Num).value)
        // YSscores prints "34%": kept as text in the source row
        assertEquals(StatValue.Text("34%"), first.stat("possession")!!.sources[1].home)
        val entries = Mapping.statsEntries(f)
        assertEquals(302, entries.size)
        assertEquals(34.0, entries[first.matchKey]!!.stats.first { it.key == "possession" }.home)
        // a stat no source has is absent, not zero
        val noXg = f.matches.filter { it.stat("xg") == null }
        assertTrue(noXg.isNotEmpty())
        noXg.forEach { assertNull(entries[it.matchKey]!!.stats.firstOrNull { s -> s.key == "xg" }) }
        // h2h and team info carried over
        assertTrue(entries.values.any { it.h2h.isNotEmpty() })
        assertTrue(entries.values.any { it.teamInfo?.home?.table?.position != null })
        assertTrue(f.matches.any { it.stats.any { s -> s.status == "conflict" && s.disagreement == true } })
    }

    @Test fun statTextBecomesNumberOnlyWhenWholeTextIsOne() {
        assertEquals(34.0, Mapping.number(StatValue.Text("34%")))
        assertEquals(1.25, Mapping.number(StatValue.Text("1.25")))
        assertNull(Mapping.number(StatValue.Text("13 (5)")))
        assertNull(Mapping.number(StatValue.Text("")))
    }

    @Test fun favoritesRealCopy() {
        val p = FeedParsers.favorites(real("favorites_fixtures.json"))
        val f = p.value!!
        assertTrue(p.issues.isEmpty(), p.issues.toString())
        assertEquals(listOf("real_madrid", "al_ahly", "man_utd"), f.teams)
        assertEquals("ريال مدريد", f.teamNamesAr["real_madrid"])
        assertEquals(9, f.matches.size)
        val m = f.matches.first { it.matchKey == "2026-12-05|15:00|manchester-united|coventry-city" }
        assertEquals("manchester-united", m.homeSlug); assertEquals("coventry-city", m.awaySlug)
        assertEquals("2026-12-05|15:00|مانشستر يونايتد|كوفنتري سيتي", m.legacyMatchKeyAr)
        assertEquals("man_utd", m.team); assertEquals(5795551L, m.fotmobMatchId)
        assertNull(m.pairs[0].channel); assertNull(m.pairs[0].commentator)
        assertEquals("not_announced_yet", m.commentatorState)
        assertTrue(f.matches.all { it.matchKey == "${it.date}|${it.matchKey.split('|')[1]}|${it.homeSlug}|${it.awaySlug}" })
    }

    private fun favJson(rowExtra: String) = """{"schema":"favorites-fixtures/1","generated_at":"2026-12-04T04:12:36Z","teams":[],"matches":[{"match_key":"k1","home":"a","away":"b"$rowExtra}]}"""

    @Test fun favoritesRowWithoutSlugsIsASchemaViolationNamingRowAndGeneratedAt() {
        val p = FeedParsers.favorites(favJson(""","home_slug":"x""""))
        assertNull(p.value)
        val msg = p.issues.single { it.message.startsWith("schema violation") }
        assertTrue("k1" in msg.message && "2026-12-04T04:12:36Z" in msg.message, msg.message)
        assertNull(FeedParsers.favorites(favJson(""","home_slug":null,"away_slug":"y"""")).value)
        assertNull(FeedParsers.favorites(favJson("")).value)
    }

    @Test fun favoritesUnknownSlugPassesThroughUnchanged() {
        val f = FeedParsers.favorites(favJson(""","home_slug":"unknown","away_slug":"coventry-city"""")).value!!
        assertEquals("unknown", f.matches[0].homeSlug); assertEquals("coventry-city", f.matches[0].awaySlug)
    }

    @Test fun repositoryKeepsLastGoodFavoritesWhenFileLosesItsSlugs() {
        var body = real("favorites_fixtures.json")
        val repo = FeedRepository({ Fetched.Body(body) }, Tm(0))
        assertEquals(9, (repo.favorites() as DataResult.Ok).value.matches.size)
        body = favJson("")
        val f = repo.favorites() as DataResult.Failure
        assertEquals(FailureReason.PARSE_ERROR, f.reason)
        assertTrue("schema violation" in f.detail && "k1" in f.detail, f.detail)
        assertEquals(9, f.fallback!!.value.matches.size)
        assertTrue(repo.lastIssues("favorites_fixtures.json").any { it.message.startsWith("schema violation") })
    }

    @Test fun cycleStampRealCopy() {
        val c = FeedParsers.cycleStamp(real("cycle_stamp.json")).value!!
        assertEquals(1796397219_000L, c.cycleAtUtcMs)
        assertEquals(5, c.lanes.size)
        assertNull(c.lanes.first { it.lane == "commentators" }.cadenceMin)
        assertEquals(7.5, c.lanes.first { it.lane == "scores" }.cadenceMin)
    }

    // ---- repository ----
    private class Net(var next: Fetched, val files: MutableMap<String, String> = HashMap()) : RawFetcher {
        var mode: Fetched? = null
        override fun get(url: String): Fetched = mode ?: files[url.substringAfterLast('/')]?.let { Fetched.Body(it) } ?: Fetched.HttpStatus(404)
    }
    private class Tm(var t: Long) : Clock { override fun nowMs() = t }

    @Test fun repositoryServesFreshThenFallsBackWithAge() {
        val net = Net(Fetched.Offline, mutableMapOf("match_live.json" to real("match_live.json")))
        val tm = Tm(1_000)
        val repo = FeedRepository(net, tm)
        val ok = repo.matchLive() as DataResult.Ok
        assertEquals(139, ok.value.size); assertEquals(false, ok.servedFromCache)
        assertEquals(1796397219_000L, ok.sourceUpdatedMs)
        tm.t = 61_000; net.mode = Fetched.Offline
        val f = repo.matchLive() as DataResult.Failure
        assertEquals(FailureReason.OFFLINE, f.reason)
        assertEquals(139, f.fallback!!.value.size); assertEquals(true, f.fallback!!.servedFromCache); assertEquals(60_000L, f.fallback!!.ageMs)
        net.mode = Fetched.HttpStatus(429)
        assertEquals(FailureReason.RATE_LIMITED, (repo.matchLive() as DataResult.Failure).reason)
        net.mode = Fetched.HttpStatus(500)
        assertEquals(FailureReason.HTTP_ERROR, (repo.matchLive() as DataResult.Failure).reason)
        net.mode = Fetched.Body("{\"schema\":9}")
        val pe = repo.matchLive() as DataResult.Failure
        assertEquals(FailureReason.PARSE_ERROR, pe.reason); assertNotNull(pe.fallback)
    }

    @Test fun repositoryWithNothingCachedHasNoFallback() {
        val net = Net(Fetched.Offline); net.mode = Fetched.HttpStatus(404)
        val f = FeedRepository(net, Tm(0)).liveTicks() as DataResult.Failure
        assertEquals(FailureReason.NOT_FOUND, f.reason); assertNull(f.fallback)
    }

    @Test fun repositoryReadsAllFilesFromRealCopies() {
        val names = listOf("match_live.json", "live_ticks.json", "match_stats.json", "favorites_fixtures.json", "cycle_stamp.json")
        val repo = FeedRepository(Net(Fetched.Offline, names.associateWith { real(it) }.toMutableMap()), Tm(5))
        assertEquals(139, (repo.matchLive() as DataResult.Ok).value.size)
        assertEquals(15, (repo.liveTicks() as DataResult.Ok).value.matches.size)
        assertTrue((repo.liveTickEvents() as DataResult.Ok).value.isNotEmpty())
        assertEquals(302, (repo.matchStats() as DataResult.Ok).value.size)
        assertTrue((repo.favorites() as DataResult.Ok).value.matches.isNotEmpty())
        assertEquals(5, (repo.cycleStamp() as DataResult.Ok).value.lanes.size)
        assertTrue(repo.lastIssues("match_stats.json").isEmpty())
    }

    @Test fun workerIsPrimaryRawIsFallbackForLiveTicks() {
        val raw = real("live_ticks.json"); val worker = real("worker_live_ticks.json")
        val files = HashMap<String, String>()
        val fetch = RawFetcher { url -> if (url.contains("workers.dev")) files["w"]?.let { Fetched.Body(it) } ?: Fetched.Offline else Fetched.Body(raw) }
        val repo = FeedRepository(fetch, Tm(0))
        assertEquals(15, (repo.liveTicks() as DataResult.Ok).value.matches.size)
        assertEquals(false, repo.liveTicksFromWorker())
        files["w"] = worker
        assertEquals(16, (repo.liveTicks() as DataResult.Ok).value.matches.size)
        assertEquals(true, repo.liveTicksFromWorker())
        files["w"] = "{\"schema\":7}" // worker answers garbage: raw file is used, not an empty success
        assertEquals(15, (repo.liveTicks() as DataResult.Ok).value.matches.size)
        assertEquals(false, repo.liveTicksFromWorker())
    }

    @Test fun bothLiveSourcesDownKeepsLastGoodAsFallback() {
        var up = true
        val repo = FeedRepository({ if (up) Fetched.Body(real("live_ticks.json")) else Fetched.Offline }, Tm(0))
        assertTrue(repo.liveTicks() is DataResult.Ok)
        up = false
        val f = repo.liveTicks() as DataResult.Failure
        assertEquals(FailureReason.OFFLINE, f.reason); assertNotNull(f.fallback)
    }

    @Test fun tickerRealCopy() {
        val p = NewsParser.parse(real("live_news.json"))
        val (items, ts) = p.value!!
        assertEquals(51, items.size); assertNotNull(ts); assertEquals(0, p.value!!.rejectedByKind)
        assertTrue(items.none { it.text.contains("&rlm;") })
        assertTrue(items.zipWithNext().all { (a, b) -> (a.publishedAtMs ?: 0) >= (b.publishedAtMs ?: 0) })
        assertEquals("باريس سان جيرمان بالعربية", items.first { it.text.contains("رودريغو مورا") }.source)
        assertTrue(items.none { it.text.isBlank() })
    }

    @Test fun tickerKeepsAbsentSourceAndTimeAbsent() {
        val p = NewsParser.parse("""{"schema":1,"items":[{"id":"a","text":" x &amp; y "},{"id":"a","text":"dup"},{"id":"b","text":"  "}]}""")
        val items = p.value!!.items
        assertEquals(1, items.size); assertEquals("x & y", items[0].text); assertNull(items[0].source); assertNull(items[0].publishedAtMs)
        assertEquals(2, p.issues.size)
    }

    @Test fun crestsRealCopyExactKeysOnly() {
        val idx = CrestParser.parse(real("team_crests.json")).value!!
        assertEquals("https://imgs.ysscores.com/teams/150/1871690196746.png", idx.crestUrl("ys:8633"))
        assertEquals("https://imgs.ysscores.com/teams/150/1871690196746.png", idx.crestUrl("ريال مدريد"))
        assertEquals("https://imgs.ysscores.com/teams/150/1871690196746.png", idx.crestUrl("Real Madrid"))
        assertEquals("https://images.fotmob.com/image_resources/logo/teamlogo/10260.png", idx.crestUrl("fotmob:10260"))
        assertNull(idx.crestUrl("real-madrid")) // slug is not a published key, no guessing
        assertNull(idx.crestUrl("Real Madri"))
        assertNull(idx.crestUrl(""))
    }

    @Test fun crestKeyWithTwoDifferentCrestsAnswersNull() {
        val idx = CrestParser.parse("""{"teams":[{"name_latin":"X","crest":"https://a/1.png"},{"name_latin":"x","crest":"https://a/2.png"},{"name_latin":"Y","crest":"http://insecure/1.png"}]}""").value!!
        assertNull(idx.crestUrl("x")); assertNull(idx.crestUrl("Y"))
    }
}
