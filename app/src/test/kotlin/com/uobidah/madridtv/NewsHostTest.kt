package com.uobidah.madridtv

import com.uobidah.madridtv.datafeed.Clock
import com.uobidah.madridtv.datafeed.FeedRepository
import com.uobidah.madridtv.datafeed.Fetched
import com.uobidah.madridtv.datafeed.MemoryNewsStore
import com.uobidah.madridtv.datafeed.RawFetcher
import org.junit.Assert.assertTrue
import org.junit.Test

private fun fixture(name: String): String =
    NewsHostTest::class.java.getResourceAsStream("/real/$name")?.readBytes()?.toString(Charsets.UTF_8)
        ?: throw IllegalStateException("missing resource $name")

/**
 * The home's news strip has to be fed from the three publishers, not from match cards, and the log has to say how many
 * rows each read produced. His TV showed league, club, score across the whole width because the ticker was fed from
 * results and the headlines were dropped; this pins the wiring to the real feeds.
 */
class NewsHostTest {
    private val now = 1_796_404_000_000L

    private fun host(): NewsHost {
        val fetcher = RawFetcher { url ->
            when {
                url.contains("kooora") -> Fetched.Body(fixture("kooora_rss.xml"))
                url.contains("youm7") -> Fetched.Body(fixture("youm7_sports.xml"))
                url.contains("masrawy") -> Fetched.Body(fixture("masrawy_sports.xml"))
                url.contains("live_news") -> Fetched.Body(fixture("worker_live_news.json"))
                else -> Fetched.Offline
            }
        }
        return NewsHost(FeedRepository(fetcher, Clock { now }), Clock { now }, MemoryNewsStore())
    }

    @Test fun theStripReadsKoooraYoum7AndMasrawyAndTheLogCountsEachOne() {
        val host = host()
        val line = host.ingestPass()
        val ids = host.sourceIds()
        assertTrue(line, "kooora" in ids)
        assertTrue(line, "youm7" in ids)
        assertTrue(line, "masrawy" in ids)
        val rows = host.headlines()
        assertTrue("the strip came back empty: " + line, rows.isNotEmpty())
        for (source in listOf("kooora", "youm7", "masrawy")) {
            val n = Regex(source + "=(\\d+)").find(line)?.groupValues?.get(1)?.toIntOrNull()
            assertTrue("no row count for " + source + " in: " + line, n != null && n > 0)
        }
        assertTrue(line, line.contains("strip holds " + rows.size + " rows"))
        // the rows that reach the home are publisher headlines, and more than one publisher is behind them
        assertTrue(line, rows.size >= 3)
        assertTrue(line, rows.mapNotNull { it.source }.distinct().size >= 2)
    }
}
