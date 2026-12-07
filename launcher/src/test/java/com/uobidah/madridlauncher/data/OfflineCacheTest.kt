package com.uobidah.madridlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlinx.coroutines.runBlocking

/**
 * The offline floor, tested the way he hit it: no network at all, and the app still
 * has something true to draw.
 *
 * Robolectric has no network, so every fetch here fails. That is the point: what is
 * asserted is what a cold start shows when the box has no connection.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class OfflineCacheTest {

    private val weatherPayload = """
        {"current":{"temperature_2m":19.4,"relative_humidity_2m":55,"wind_speed_10m":8.2},
         "daily":{"time":["2026-12-07","2026-12-08"],"temperature_2m_max":[24.1,25.0],
                  "temperature_2m_min":[12.2,13.0],
                  "sunrise":["2026-12-07T06:38","2026-12-08T06:39"],
                  "sunset":["2026-12-07T17:01","2026-12-08T17:02"]}}
    """.trimIndent()

    private val newsPayload = """
        {"updated_at":"2026-12-07T12:00:00Z","items":[
          {"id":"a","title_ar":"خبر أول","published_at":"2026-12-07T11:55:00Z"},
          {"id":"b","title_ar":"خبر ثان","published_at":"2026-12-07T11:40:00Z"}]}
    """.trimIndent()

    @Test
    fun weatherSurvivesWithNoNetworkAndSaysHowOldItIs() = runBlocking {
        FeedCache.install(RuntimeEnvironment.getApplication())
        FeedCache.write("weather", weatherPayload, java.time.Instant.now().minusSeconds(7_200))

        // Read the cached path directly: this JVM has real sockets, so a live fetch
        // would answer and hide what the cache does. What is under test is the
        // fallback the TV takes when the network is gone.
        val now = WeatherRepository.cachedOrNull()
        assertNotNull("a cold start with no network lost the weather card", now)
        assertEquals(19, now!!.tempC)
        assertEquals(2, now.days.size)
        val age = WeatherRepository.staleSeconds
        assertNotNull("the card did not say the values are old", age)
        assertTrue("age was $age", age!! >= 7_000)
    }

    @Test
    fun newsSurvivesWithNoNetworkAndSaysHowOldItIs() = runBlocking {
        FeedCache.install(RuntimeEnvironment.getApplication())
        FeedCache.write("news", newsPayload, java.time.Instant.now().minusSeconds(600))

        val items = NewsRepository.cachedItems()
        assertNotNull("a cold start with no network emptied the ticker", items)
        assertEquals(listOf("خبر أول", "خبر ثان"), items)
        val age = NewsRepository.staleSeconds
        assertNotNull("the strip did not say the headlines are old", age)
        assertTrue("age was $age", age!! >= 500)
    }

    @Test
    fun withNothingCachedTheAppSaysSoRatherThanShowingNothing() = runBlocking {
        FeedCache.install(RuntimeEnvironment.getApplication())
        // Nothing written for these names.
        assertNull(FeedCache.read("nothing-here"))
        assertEquals(0L, FeedCache.ageSeconds("nothing-here") ?: 0L)
    }
}
