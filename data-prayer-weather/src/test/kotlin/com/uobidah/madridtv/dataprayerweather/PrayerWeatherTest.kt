package com.uobidah.madridtv.dataprayerweather

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.PrayerTimes
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

private fun res(name: String): String =
    PrayerWeatherTest::class.java.getResourceAsStream("/$name")!!.bufferedReader().readText()

private fun times(date: String): PrayerTimes =
    (AladhanParser.parse(res("aladhan/$date.json")) as DataResult.Ok).value

class PrayerWeatherTest {
    private val zone = ZoneId.of("Africa/Cairo")

    // Saved Aladhan method 5 answers for the pinned point, fetched 2026-12-04: fajr sunrise dhuhr asr maghrib isha.
    private val table = mapOf(
        "2026-03-21" to "04:35 06:00 12:04 15:31 18:09 19:25",
        "2026-04-23" to "03:53 05:24 11:56 15:29 18:28 19:49",
        "2026-04-24" to "04:52 06:23 12:55 16:29 19:28 20:49", // Cairo DST day
        "2026-06-21" to "04:17 06:00 12:59 16:31 19:58 21:29",
        "2026-09-21" to "05:19 06:45 12:50 16:18 18:55 20:12",
        "2026-12-04" to "05:04 06:35 11:47 14:41 17:00 18:21",
        "2027-01-01" to "05:19 06:50 12:01 14:52 17:12 18:33",
    )

    @Test fun knownDateTable() {
        for ((d, exp) in table) {
            val t = times(d)
            assertEquals(d, exp, listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha).joinToString(" "))
            assertEquals("Africa/Cairo", t.timezone)
        }
    }

    @Test fun oldFixtureParses() {
        val t = (AladhanParser.parse(res("aladhan_timings.json")) as DataResult.Ok).value
        assertEquals("05:03", t.fajr); assertEquals("17:00", t.maghrib); assertEquals("02 Dec 2026", t.dateReadable)
        assertEquals("22-06-1448", t.hijriDate)
    }

    @Test fun clockCleaning() {
        assertEquals("05:03", cleanClock("05:03 (EET)")); assertEquals("05:03", cleanClock("5:03"))
        assertNull(cleanClock("25:00")); assertNull(cleanClock("")); assertNull(cleanClock(null)); assertNull(cleanClock("--:--"))
    }

    @Test fun missingTimeIsFailureNotGuess() {
        val r = AladhanParser.parse("""{"data":{"timings":{"Fajr":"05:00","Sunrise":"06:00","Dhuhr":"12:00","Asr":"15:00","Maghrib":"18:00"}}}""")
        assertTrue(r is DataResult.Failure); assertEquals(FailureReason.PARSE_ERROR, (r as DataResult.Failure).reason)
        assertTrue(AladhanParser.parse("nope") is DataResult.Failure)
    }

    @Test fun urlsUsePinnedPointAndMethod5() {
        val u = Sources.aladhanUrl(LocalDate.parse("2026-12-04"), PinnedPoint.SAQULA)
        assertEquals("https://api.aladhan.com/v1/timings/04-12-2026?latitude=28.570279&longitude=30.687967&method=5", u)
        // The date goes into the request path, so it is ASCII digits with no locale anywhere near it: on Android an
        // Arabic locale turns a formatter's digits into Arabic-Indic ones and the read fails with an empty answer.
        assertTrue("the request carries non-ascii characters: " + u, u.all { it.code < 128 })
        assertTrue(u.contains("/timings/04-12-2026?"))
        val w = Sources.openMeteoUrl(PinnedPoint.SAQULA)
        assertTrue(w.contains("latitude=28.570279&longitude=30.687967") && w.contains("timezone=Africa%2FCairo"))
    }

    private fun plan(now: String, days: List<String>, s: AdhanSettings = AdhanSettings()) =
        AdhanPlanner.plan(java.time.Instant.parse(now), zone, days.associate { LocalDate.parse(it) to times(it) }, s)

    @Test fun planDefaultsAdhanOnlyAndFriday() {
        val p = plan("2026-12-03T22:30:00Z", listOf("2026-12-04")) // before midnight Cairo, so everything on 12-04 is future
        assertEquals(5, p.size); assertTrue(p.all { it.kind == AlarmKind.ADHAN })
        assertEquals(p.sortedBy { it.at }, p)
        assertTrue(p.single { it.prayer == Prayer.DHUHR }.jumuah) // 2026-12-04 is a Friday
        assertEquals(java.time.Instant.parse("2026-12-04T03:04:00Z"), p.first().at) // 05:04 EET
    }

    @Test fun dstDayUsesPlusThree() {
        val p = plan("2026-04-23T00:00:00Z", listOf("2026-04-24"))
        assertEquals(java.time.Instant.parse("2026-04-24T01:52:00Z"), p.first().at) // 04:52 at UTC+3
    }

    @Test fun preAndIqamaAndSwitchOff() {
        val s = AdhanSettings().with(Prayer.FAJR, PrayerSetting(true, 15, 20)).with(Prayer.ASR, PrayerSetting(adhanEnabled = false))
        val p = plan("2026-12-03T22:30:00Z", listOf("2026-12-04"), s)
        val f = p.filter { it.prayer == Prayer.FAJR }
        assertEquals(listOf(AlarmKind.PRE_REMINDER, AlarmKind.ADHAN, AlarmKind.IQAMA), f.map { it.kind })
        assertEquals(900L, f[1].at.epochSecond - f[0].at.epochSecond); assertEquals(1200L, f[2].at.epochSecond - f[1].at.epochSecond)
        assertTrue(p.none { it.prayer == Prayer.ASR })
    }

    @Test fun pastDroppedAndMissingDayAbsent() {
        val p = plan("2026-12-04T15:00:00Z", listOf("2026-12-04")) // 17:00 Cairo: maghrib at 17:00 is past or equal
        assertEquals(listOf(Prayer.ISHA), p.map { it.prayer })
        assertTrue(plan("2026-12-04T00:00:00Z", emptyList()).isEmpty())
    }

    @Test fun stableCodesAndStale() {
        val a = plan("2026-12-03T22:30:00Z", listOf("2026-12-04"))
        val b = plan("2026-12-03T22:30:00Z", listOf("2026-12-04"), AdhanSettings().with(Prayer.ISHA, PrayerSetting(false)))
        assertEquals(a.size, a.map { it.requestCode }.toSet().size)
        assertEquals(setOf(AdhanPlanner.requestCode(LocalDate.parse("2026-12-04"), Prayer.ISHA, AlarmKind.ADHAN)), AdhanPlanner.staleCodes(a, b))
    }

    @Test fun capKeepsEarliest() {
        val s = Prayer.values().fold(AdhanSettings()) { acc, p -> acc.with(p, PrayerSetting(true, 10, 10)) }
        val p = plan("2026-03-01T00:00:00Z", table.keys.toList(), s)
        assertEquals(AdhanPlanner.MAX_ALARMS, p.size); assertEquals(p.sortedBy { it.at }, p)
    }

    @Test fun badClockSkipped() {
        val t = times("2026-12-04").copy(asr = "xx")
        val p = AdhanPlanner.plan(java.time.Instant.parse("2026-12-03T00:00:00Z"), zone, mapOf(LocalDate.parse("2026-12-04") to t), AdhanSettings())
        assertEquals(4, p.size)
    }

    @Test fun weatherFixtureAndLive() {
        for (f in listOf("open_meteo_forecast.json", "open_meteo_saqula.json")) {
            val w = (OpenMeteoParser.parse(res(f)) as DataResult.Ok).value
            assertEquals("Africa/Cairo", w.timezone); assertEquals(7, w.days.size); assertEquals(168, w.hours.size)
            assertNotNull(w.now.tempC); assertNotNull(w.now.timeLocal)
        }
    }

    @Test fun weatherNullsStayAbsent() {
        val w = (OpenMeteoParser.parse("""{"timezone":"Africa/Cairo","current":{"temperature_2m":21.5,"weather_code":0},
          "daily":{"time":["2026-12-04","2026-12-05"],"weather_code":[0,3],"temperature_2m_max":[24.0,null],"temperature_2m_min":[11.0,10.0]},
          "hourly":{"time":["2026-12-04T00:00","2026-12-04T01:00"],"temperature_2m":[15.0,null]}}""") as DataResult.Ok).value
        assertNull(w.now.humidityPct); assertNull(w.now.windKmh)
        assertEquals(1, w.days.size); assertNull(w.days[0].rainPct)
        assertEquals(1, w.hours.size); assertNull(w.hours[0].code)
        assertTrue(OpenMeteoParser.parse("{}") is DataResult.Failure)
        assertTrue(OpenMeteoParser.parse("x") is DataResult.Failure)
    }

    @Test fun wmoLabels() {
        assertEquals(WeatherKind.CLEAR, WeatherCodes.kind(0)); assertEquals(WeatherKind.RAIN, WeatherCodes.kind(80))
        assertEquals(WeatherKind.UNKNOWN, WeatherCodes.kind(null)); assertNull(WeatherCodes.arabic(WeatherKind.UNKNOWN))
        assertTrue(WeatherKind.values().filter { it != WeatherKind.UNKNOWN }.all { WeatherCodes.arabic(it) != null })
    }

    @Test fun repositoryPassesFailureAndFallback() {
        val body = res("aladhan/2026-12-04.json")
        val ok = PrayerWeatherRepository(TextFetcher { DataResult.Ok(body, servedFromCache = true, ageMs = 5) })
        val r = ok.prayerTimes(LocalDate.parse("2026-12-04")) as DataResult.Ok
        assertTrue(r.servedFromCache); assertEquals(5L, r.ageMs); assertEquals("05:04", r.value.fajr)
        val stale = PrayerWeatherRepository(TextFetcher { DataResult.Failure(FailureReason.STALE_CACHE, "old", fallback = DataResult.Ok(body, true, null, 9)) })
        val f = stale.prayerTimes(LocalDate.parse("2026-12-04")) as DataResult.Failure
        assertEquals(FailureReason.STALE_CACHE, f.reason); assertEquals("05:04", f.fallback!!.value.fajr)
        val off = PrayerWeatherRepository(TextFetcher { DataResult.Failure(FailureReason.OFFLINE, "no net") })
        assertTrue(off.prayerDays(LocalDate.parse("2026-12-04"), 3).isEmpty())
        assertEquals(3, stale.prayerDays(LocalDate.parse("2026-12-04"), 3).size)
    }
}
