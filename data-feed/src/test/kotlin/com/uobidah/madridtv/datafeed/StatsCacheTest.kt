package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.DataResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The details page reads match_stats.json on every open, and the file is 2.9 MB. The first read of a session pays for it;
 * every read after that is served the copy already on hand, so opening the same match twice downloads it once.
 */
class StatsCacheTest {

    private fun real(name: String): String =
        StatsCacheTest::class.java.getResourceAsStream("/real/$name")?.readBytes()?.toString(Charsets.UTF_8) ?: fail("missing resource $name")

    /** Counts the calls, so "nothing was downloaded" is a number and not a claim. */
    private class Counting(private val body: String) : RawFetcher {
        val urls = ArrayList<String>()
        override fun get(url: String): Fetched {
            urls += url
            return Fetched.Body(body)
        }
    }

    private class Tm(var t: Long) : Clock { override fun nowMs() = t }

    @Test
    fun theSecondReadOfTheSameSessionDownloadsNothing() {
        val net = Counting(real("match_stats.json"))
        val repo = FeedRepository(net, Tm(1_000))
        val first = repo.matchStats() as DataResult.Ok
        assertEquals(1, net.urls.size)
        assertEquals(false, first.servedFromCache)
        val second = repo.matchStats() as DataResult.Ok
        assertEquals(1, net.urls.size, "the copy on hand is served: no second download")
        assertEquals(true, second.servedFromCache)
        assertEquals(first.value.size, second.value.size)
        assertEquals(0L, second.ageMs)
    }

    @Test
    fun aCopyOlderThanTheWindowIsServedAtOnceAndRefreshedBehindIt() {
        val net = Counting(real("match_stats.json"))
        val tm = Tm(1_000)
        val repo = FeedRepository(net, tm)
        repo.matchStats()
        tm.t += 6 * 60_000L
        val stale = repo.matchStats() as DataResult.Ok
        assertEquals(true, stale.servedFromCache, "the page is not made to wait for the refresh")
        assertEquals(6 * 60_000L, stale.ageMs)
        assertEquals(302, stale.value.size)
        // The refresh runs behind the answer; it must reach the network without the caller waiting on it.
        val deadline = System.currentTimeMillis() + 5_000
        while (net.urls.size < 2 && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertEquals(2, net.urls.size)
    }

    @Test
    fun theWorkerIsAskedFirstAndTheRepoCopyIsTheFallback() {
        val body = real("match_stats.json")
        val asked = ArrayList<String>()
        val fetch = RawFetcher { url ->
            asked += url
            if (url.contains("workers.dev")) Fetched.HttpStatus(404) else Fetched.Body(body)
        }
        val repo = FeedRepository(fetch, Tm(0))
        val ok = repo.matchStats() as DataResult.Ok
        assertTrue(ok.value.isNotEmpty())
        assertEquals(2, asked.size)
        assertTrue(asked[0].startsWith(FeedUrls.WORKER_BASE))
        assertTrue(asked[1].startsWith(FeedUrls.RAW_BASE))
    }
}
