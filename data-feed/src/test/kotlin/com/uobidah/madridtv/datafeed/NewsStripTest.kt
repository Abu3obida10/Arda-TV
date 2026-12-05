package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.TickerItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

private const val H = 3_600_000L
private const val MIN = 60_000L

class NewsStripTest {
    private class Tm(var t: Long) : Clock { override fun nowMs() = t }
    private fun real(): List<TickerItem> =
        NewsStripTest::class.java.getResourceAsStream("/real/live_news.json")!!.readBytes().toString(Charsets.UTF_8).let { NewsParser.parse(it).value!!.items }
    private fun strip(tm: Tm, store: NewsStore = MemoryNewsStore(), interval: Long = 10 * MIN, max: Int = 100) = NewsStrip(tm, store, interval, maxRows = max, knownSources = TEST_SOURCES)

    @Test fun neverReadMeansHiddenNotEmptyBand() {
        assertEquals(StripView.Hidden, strip(Tm(0)).view())
    }

    @Test fun realFeedShowsNewestFirstAndFresh() {
        val items = real()
        val newest = items.maxOf { it.publishedAtMs!! }
        val tm = Tm(newest + 5 * MIN)
        val s = strip(tm); s.ingest("wire", NewsKind.TEXT, items)
        val v = s.view() as StripView.Show
        assertEquals(50, v.rows.size); assertEquals(false, v.stale) // 51 items, minus the one whose first line is a credit/role line (Titles: CREDIT_LINE)
        assertEquals(5 * MIN, v.newestRowAgeMs); assertEquals(0L, v.lastRefreshAgeMs)
        assertTrue(v.rows.zipWithNext().all { (a, b) -> a.publishedAtMs!! >= b.publishedAtMs!! })
        assertTrue(items.map { it.text }.toSet().containsAll(v.rows.map { it.text }.toSet()))
    }

    @Test fun staleWhenNotRefreshedWithinInterval() {
        val tm = Tm(1_000_000); val s = strip(tm)
        s.ingest("wire", NewsKind.TEXT, real())
        tm.t += 10 * MIN
        assertEquals(false, (s.view() as StripView.Show).stale) // exactly the interval is still current
        tm.t += 1
        val v = s.view() as StripView.Show
        assertEquals(true, v.stale); assertEquals(10 * MIN + 1, v.lastRefreshAgeMs)
    }

    @Test fun failedReadKeepsLastGoodRowsAndTurnsStale() {
        val tm = Tm(5_000_000_000); val s = strip(tm)
        s.ingest("wire", NewsKind.TEXT, listOf(TickerItem("a", "ch", tm.t - MIN)))
        tm.t += 47 * H; s.recordFailure("wire")
        val v = s.view() as StripView.Show
        assertEquals(listOf("a"), v.rows.map { it.text }); assertEquals(true, v.stale)
        assertEquals(tm.t, s.sources().single().lastFailMs)
    }

    // Rows are aged against the last successful read, so when every source fails the last good rows stay, flagged stale with the age of the last read.
    @Test fun lastGoodRowsStayWhenEverySourceFailsAndTheBandSaysHowOld() {
        val tm = Tm(5_000_000_000); val s = strip(tm)
        s.ingest("wire", NewsKind.TEXT, listOf(TickerItem("a", "ch", null)))
        s.recordFailure("wire")
        tm.t += 48 * H + 1
        val v = s.view() as StripView.Show
        assertEquals(1, v.rows.size); assertTrue(v.stale); assertEquals(48 * H + 1, v.lastRefreshAgeMs)
        s.recordFailure("wire"); tm.t += 10 * 24 * H
        assertEquals(1, (s.view() as StripView.Show).rows.size) // ten days of failure: still shown, still stale, age grows
    }

    @Test fun oldRowsGoOnceASuccessfulReadHappens48HoursLater() {
        val tm = Tm(5_000_000_000); val s = strip(tm)
        s.ingest("wire", NewsKind.TEXT, listOf(TickerItem("a", "ch", null)))
        tm.t += 48 * H + 1
        s.ingest("wire", NewsKind.TEXT, listOf(TickerItem("b", "ch", null)))
        assertEquals(listOf("b"), (s.view() as StripView.Show).rows.map { it.text })
    }

    @Test fun anOldPublishedPostIsNotKeptPast48HoursOfItsOwnAge() {
        val tm = Tm(5_000_000_000); val s = strip(tm)
        s.ingest("wire", NewsKind.TEXT, listOf(TickerItem("old", "ch", tm.t - 49 * H), TickerItem("new", "ch", tm.t - H)))
        assertEquals(listOf("new"), (s.view() as StripView.Show).rows.map { it.text })
    }

    @Test fun videoFeedsNeverReachTheStrip() {
        val s = strip(Tm(0))
        s.ingest("youtube", NewsKind.VIDEO, listOf(TickerItem("clip", "yt", 0)))
        assertEquals(StripView.Hidden, s.view()); assertEquals(1, s.rejectedVideoItems()); assertTrue(s.sources().isEmpty())
    }

    @Test fun repeatedReadsDoNotDuplicateAndBlankTextIsIgnored() {
        val tm = Tm(100); val s = strip(tm)
        val items = listOf(TickerItem("a", "ch", 1), TickerItem("  ", "ch", 2))
        s.ingest("wire", NewsKind.TEXT, items); tm.t = 200; s.ingest("wire", NewsKind.TEXT, items)
        assertEquals(1, (s.view() as StripView.Show).rows.size)
    }

    @Test fun maxRowsCapsTheBand() {
        val tm = Tm(0); val s = strip(tm, max = 5)
        s.ingest("wire", NewsKind.TEXT, (1..9).map { TickerItem("n$it", null, it.toLong()) })
        assertEquals(listOf("n9", "n8", "n7", "n6", "n5"), (s.view() as StripView.Show).rows.map { it.text })
    }

    @Test fun sourcesReportPerSourceFreshness() {
        val tm = Tm(1000); val s = strip(tm)
        s.ingest("wire", NewsKind.TEXT, listOf(TickerItem("a", null, null)))
        tm.t = 2000; s.recordFailure("kooora")
        assertEquals(SourceStamp("wire", 1000, null), s.sources().first { it.sourceId == "wire" })
        assertEquals(SourceStamp("kooora", null, 2000), s.sources().first { it.sourceId == "kooora" })
    }

    @Test fun repositoryResultsFeedTheStrip() {
        val tm = Tm(10); val s = strip(tm)
        s.ingestTicker("wire", DataResult.Ok(listOf(TickerItem("a", null, null))))
        s.ingestTicker("wire", DataResult.Failure(FailureReason.OFFLINE, "x", fallback = DataResult.Ok(listOf(TickerItem("zzz", null, null)), true)))
        assertEquals(listOf("a"), (s.view() as StripView.Show).rows.map { it.text }) // a failure's fallback is not re-ingested as new
        s.ingestTicker("wire", DataResult.Ok(listOf(TickerItem("cached", null, null)), servedFromCache = true))
        assertEquals(listOf("a"), (s.view() as StripView.Show).rows.map { it.text })
    }

    @Test fun storeRoundTripSurvivesRestartWithRealFeed() {
        val items = real(); val tm = Tm(items.maxOf { it.publishedAtMs!! } + MIN)
        var disk = ""
        val store = object : NewsStore {
            override fun load() = NewsSnapshotCodec.decode(disk)
            override fun save(snapshot: NewsSnapshot) { disk = NewsSnapshotCodec.encode(snapshot) }
        }
        strip(tm, store).ingest("wire", NewsKind.TEXT, items)
        tm.t += 2 * H // app restarted, nothing fetched yet
        val v = strip(tm, store).view() as StripView.Show
        assertEquals(50, v.rows.size); assertEquals(true, v.stale)
        assertTrue(items.map { it.text }.toSet().containsAll(v.rows.map { it.text }.toSet())) // the stored rows are all there; the credit-line row is not drawn
    }

    @Test fun damagedStoreReadsAsEmptyAndThrowingStoreDoesNotCrash() {
        assertEquals(NewsSnapshot(emptyList(), emptyList()), NewsSnapshotCodec.decode("{\"schema\":1,\"rows\":[{\"text\":\"x\"}],\"sources\":[]}"))
        assertEquals(NewsSnapshot(emptyList(), emptyList()), NewsSnapshotCodec.decode("garbage"))
        val bad = object : NewsStore { override fun load(): NewsSnapshot = throw RuntimeException("io"); override fun save(snapshot: NewsSnapshot) = throw RuntimeException("io") }
        val s = NewsStrip(Tm(0), bad, MIN, knownSources = TEST_SOURCES)
        assertEquals(StripView.Hidden, s.view())
        s.ingest("wire", NewsKind.TEXT, listOf(TickerItem("a", null, null)))
        assertEquals(1, (s.view() as StripView.Show).rows.size)
        assertNull((NewsSnapshotCodec.decode(NewsSnapshotCodec.encode(NewsSnapshot(listOf(StoredNewsRow("s", "q\"\\\n\u0627", null, null, 1, 2)), emptyList()))).rows.single().source))
    }

    @Test fun declaredNeverSourceIsReportedAndRefusesRows() {
        val tm = Tm(1000)
        val s = NewsStrip(tm, MemoryNewsStore(), 10 * MIN, declaredNever = mapOf("x" to "no polled public feed; not covered"), knownSources = TEST_SOURCES)
        s.ingest("x", NewsKind.TEXT, listOf(TickerItem("tweet", "x", 1)))
        s.recordFailure("x")
        assertEquals(StripView.Hidden, s.view())
        s.ingest("wire", NewsKind.TEXT, listOf(TickerItem("a", null, null)))
        tm.t = 2000; s.recordFailure("kooora")
        val rep = s.report().associateBy { it.sourceId }
        assertEquals(SourceState.LIVE, rep["wire"]!!.state)
        assertEquals(SourceState.FAILED, rep["kooora"]!!.state)
        assertEquals(SourceState.NEVER, rep["x"]!!.state); assertEquals("no polled public feed; not covered", rep["x"]!!.reason); assertNull(rep["x"]!!.lastOkMs)
        assertEquals(1, (s.view() as StripView.Show).rows.size)
    }

    @Test fun telegramSourceFlipsBackToLiveAfterARecovery() {
        val tm = Tm(1000); val s = strip(tm)
        s.ingest("wire", NewsKind.TEXT, listOf(TickerItem("a", null, null)))
        tm.t = 2000; s.recordFailure("wire")
        assertEquals(SourceState.FAILED, s.report().single().state)
        tm.t = 3000; s.ingest("wire", NewsKind.TEXT, listOf(TickerItem("a", null, null)))
        assertEquals(SourceState.LIVE, s.report().single().state)
    }

    @Test fun workerFeedIsPrimaryRepoCopyIsFallbackForTheTicker() {
        fun res(n: String) = NewsStripTest::class.java.getResourceAsStream("/real/$n")!!.readBytes().toString(Charsets.UTF_8)
        var workerUp = true
        val repo = FeedRepository({ u -> if (u.contains("workers.dev")) (if (workerUp) Fetched.Body(res("worker_live_news.json")) else Fetched.Offline) else Fetched.Body(res("live_news.json")) }, { 0L })
        val w = repo.tickerItems() as DataResult.Ok
        assertEquals(55, w.value.size); assertEquals(5, repo.lastTickerRejected()); assertEquals(true, repo.tickerFromWorker())
        assertTrue(w.value.none { it.text.contains("حان الآن موعد صلاة العشاء") })
        assertEquals(1796403915_000L, w.value.maxOf { it.publishedAtMs!! }) // worker row 17:05:15Z
        workerUp = false
        val f = repo.tickerItems() as DataResult.Ok
        assertEquals(51, f.value.size); assertEquals(false, repo.tickerFromWorker())
    }

    @Test fun kindOtherIsRejectedAndCountedInTheReport() {
        val raw = NewsStripTest::class.java.getResourceAsStream("/real/worker_live_news.json")!!.readBytes().toString(Charsets.UTF_8)
        val read = NewsParser.parse(raw).value!!
        assertEquals(55, read.items.size); assertEquals(5, read.rejectedByKind)
        val tm = Tm(1000); val s = strip(tm)
        s.ingestTicker("wire", DataResult.Ok(read.items), read.rejectedByKind)
        assertEquals(5, s.report().single().rejectedItems)
        assertEquals(53, (s.view() as StripView.Show).rows.size) // 55 items minus 2 credit/role-line rows
        // an item with no kind field is kept, a custom drop set is honoured
        val p = NewsParser.parse("""{"schema":1,"items":[{"id":"a","text":"x"},{"id":"b","text":"y","kind":"lineup"}]}""", setOf("lineup")).value!!
        assertEquals(listOf("x"), p.items.map { it.text }); assertEquals(1, p.rejectedByKind)
    }

    @Test fun declaredCoverageListsFilgoalYoutubeAndXAsNeverAndKoooraIsWired() {
        val s = NewsStrip(Tm(0), MemoryNewsStore(), 10 * MIN, declaredNever = NewsCoverage.DECLARED_NEVER, knownSources = TEST_SOURCES)
        s.ingest("wire", NewsKind.TEXT, listOf(TickerItem("a", null, null)))
        val rep = s.report().associateBy { it.sourceId }
        assertEquals(setOf("wire", "filgoal", "youtube", "x"), rep.keys)
        listOf("filgoal", "youtube", "x").forEach { assertEquals(SourceState.NEVER, rep[it]!!.state); assertTrue(!rep[it]!!.reason.isNullOrBlank()) }
        assertEquals("RSS returns 403, service no longer available", rep["filgoal"]!!.reason)
    }
}
