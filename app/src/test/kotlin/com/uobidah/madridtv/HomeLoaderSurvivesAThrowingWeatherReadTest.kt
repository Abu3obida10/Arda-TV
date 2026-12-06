package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.DataResult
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
 * The weather read is the last of the three reads on the loader's own thread, and it was the only one left bare: today's
 * and tomorrow's prayer reads are each wrapped and reported, the weather was not. A throw that leaves a thread uncaught
 * is the process dying on Android, so one bad weather answer closed the app over a temperature.
 *
 * Written as the thing that would go red: a weather seam that throws must reach no uncaught handler, and it must be
 * reported as a failed read instead of disappearing into a dead thread.
 */
class HomeLoaderSurvivesAThrowingWeatherReadTest {
    private val cairo = ZoneId.of("Africa/Cairo")

    /** 01:00 on 5 December in Cairo, so the load has a today to read. */
    private val now = Instant.parse("2026-12-04T23:00:00Z").toEpochMilli()

    private val timings =
        """{"data":{"timings":{"Fajr":"05:04","Sunrise":"06:33","Dhuhr":"11:47","Asr":"14:41","Maghrib":"17:00","Isha":"18:21"}}}"""

    @Test
    fun aWeatherReadThatThrowsIsAFailedReadAndNotAnUncaughtThrow() {
        val uncaught = AtomicReference<Throwable?>(null)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val faults = CopyOnWriteArrayList<String>()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught.set(e) }
        try {
            // The prayer seam answers, the weather seam throws: exactly the shape of one parser failing on one payload.
            val sky = PrayerWeatherRepository(
                TextFetcher { url ->
                    if (url.contains("open-meteo")) throw IllegalStateException("the weather parse threw")
                    DataResult.Ok(timings)
                },
                PinnedPoint.SAQULA
            )
            val loader = HomeLoader(
                repo = FeedRepository(RawFetcher { Fetched.Offline }, Clock { now }),
                zone = cairo,
                sky = sky,
                onFault = { name, _, _ -> faults.add(name) }
            )

            val loaded = loader.load(now)

            assertNull("a throwing weather read escaped the loader's thread", uncaught.get())
            assertTrue("the failed weather read was not reported", faults.contains("home-weather"))
            // The home still came back: an offline read draws no card, and the failed band did not take the frame with it.
            assertTrue("the offline read drew cards it never read", loaded.model.cards.isEmpty())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous)
        }
    }
}
