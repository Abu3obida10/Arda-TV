package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.datafeed.Clock
import com.uobidah.madridtv.datafeed.FeedRepository
import com.uobidah.madridtv.datafeed.Fetched
import com.uobidah.madridtv.datafeed.RawFetcher
import com.uobidah.madridtv.dataprayerweather.PinnedPoint
import com.uobidah.madridtv.dataprayerweather.PrayerWeatherRepository
import com.uobidah.madridtv.dataprayerweather.TextFetcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The alarm side is planned from the days the home read, so a day that was not read must simply not be in the map. The
 * bug this pins: tomorrow's read is a DataResult and was put straight into a map of times, so a failed read either
 * crashed the load or invented a time for Fajr.
 *
 * Written as the thing that would go red: with tomorrow's read failing and today's succeeding, the map handed to the
 * alarm side holds today and not tomorrow, and the next load - the refresh a minute later - asks again and picks
 * tomorrow up when it answers.
 */
class HomeLoaderKeepsAFailedTomorrowOutTest {
    private val cairo = ZoneId.of("Africa/Cairo")

    /** 01:00 on 5 December in Cairo, so today is the 5th and tomorrow the 6th. */
    private val now = Instant.parse("2026-12-04T23:00:00Z").toEpochMilli()
    private val today = LocalDate.of(2026, 12, 5)

    private val timings = """{"data":{"timings":{"Fajr":"05:04","Sunrise":"06:33","Dhuhr":"11:47","Asr":"14:41","Maghrib":"17:00","Isha":"18:21"}}}"""

    /** dd-MM-yyyy by hand with ASCII digits: no locale formatter may build a date that goes into a URL. */
    private fun aladhanDate(d: LocalDate): String =
        d.dayOfMonth.toString().padStart(2, '0') + "-" + d.monthValue.toString().padStart(2, '0') + "-" + d.year

    private var tomorrowAnswers = false

    private val fetcher = TextFetcher { url ->
        when {
            url.contains(aladhanDate(today)) -> DataResult.Ok(timings)
            url.contains(aladhanDate(today.plusDays(1))) ->
                if (tomorrowAnswers) DataResult.Ok(timings) else DataResult.Failure(FailureReason.OFFLINE, "no network")
            else -> DataResult.Failure(FailureReason.OFFLINE, "no network")
        }
    }

    private var planned: Map<LocalDate, PrayerTimes>? = null

    private fun loader(): HomeLoader = HomeLoader(
        repo = FeedRepository(RawFetcher { Fetched.Offline }, Clock { now }),
        zone = cairo,
        sky = PrayerWeatherRepository(fetcher, PinnedPoint.SAQULA),
        onPrayerTimes = { days -> planned = days }
    )

    @Test
    fun aFailedTomorrowIsNotPutInTheDayMapAndTheNextRefreshAsksAgain() {
        val l = loader()
        l.load(now)
        val first = planned
        assertTrue("the load handed the alarm side nothing at all", first != null)
        assertTrue("today was read and must be planned", first!!.containsKey(today))
        assertFalse("a failed tomorrow read was put in the day map as if it had times", first.containsKey(today.plusDays(1)))

        tomorrowAnswers = true
        l.load(now)
        val second = planned
        assertTrue("the next refresh did not retry tomorrow", second != null && second.containsKey(today.plusDays(1)))
        assertTrue("the retry lost today", second!!.containsKey(today))
    }
}
