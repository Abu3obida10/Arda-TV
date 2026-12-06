package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.datafeed.Clock
import com.uobidah.madridtv.datafeed.FeedRepository
import com.uobidah.madridtv.datafeed.Fetched
import com.uobidah.madridtv.datafeed.RawFetcher
import com.uobidah.madridtv.dataprayerweather.PinnedPoint
import com.uobidah.madridtv.dataprayerweather.PrayerWeatherRepository
import com.uobidah.madridtv.dataprayerweather.TextFetcher
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

/**
 * The dock, the headlines, the verse and the fixtures are host-supplied parts of the home model, and they are read on
 * whatever thread called the load - the app's own refresh thread. A throw in any of them was a throw out of the loader on
 * that thread, and a throw that leaves a thread uncaught is the process dying on Android: the app's launcher list is a
 * PackageManager query, and a query that throws is not the home's fault.
 *
 * Written as the thing that would go red: a dock that throws is an empty dock, it is reported, and it reaches no uncaught
 * handler.
 */
class HomeLoaderSurvivesAThrowingDockReadTest {
    private val cairo = ZoneId.of("Africa/Cairo")
    private val now = Instant.parse("2026-12-04T23:00:00Z").toEpochMilli()

    @Test
    fun aDockThatThrowsIsAnEmptyDockAndNotAnUncaughtThrow() {
        val uncaught = AtomicReference<Throwable?>(null)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val faults = CopyOnWriteArrayList<String>()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught.set(e) }
        try {
            val loader = HomeLoader(
                repo = FeedRepository(RawFetcher { Fetched.Offline }, Clock { now }),
                zone = cairo,
                sky = PrayerWeatherRepository(
                    TextFetcher { DataResult.Failure(FailureReason.OFFLINE, "no network") },
                    PinnedPoint.SAQULA
                ),
                dock = { throw IllegalStateException("the launcher list threw") },
                onFault = { name, _, _ -> faults.add(name) }
            )

            val loaded = loader.load(now)

            assertNull("a throwing dock escaped the loader on the caller's thread", uncaught.get())
            assertTrue("the failed dock read was not reported", faults.contains("home-dock"))
            assertTrue("a dock that threw produced tiles anyway", loaded.model.dock.isEmpty())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous)
        }
    }
}
