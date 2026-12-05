package com.uobidah.madridtv.dataprayerweather

import com.uobidah.madridtv.contracts.DataResult
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Anything that leaves this module as a request, a stored value or a filename is ASCII, whatever the device's locale is.
 * With an Arabic default locale an unpinned pattern writes Arabic-Indic digits into the Aladhan date, the request comes
 * back empty, and the screen shows "مواقيت الصلاة غير متاحة" as if the feed had no data. These tests run under ar-EG on
 * purpose: they are that bug, pinned.
 */
class LocalePinnedTest {
    private val ascii = Regex("^[\\x20-\\x7E]*$")

    private fun <T> underArabicLocale(body: () -> T): T {
        val saved = Locale.getDefault()
        return try {
            Locale.setDefault(Locale("ar", "EG"))
            body()
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test fun theRequestUrlsAreAsciiUnderAnArabicDefaultLocale() = underArabicLocale {
        val url = Sources.aladhanUrl(LocalDate.parse("2026-12-04"), PinnedPoint.SAQULA)
        assertTrue(url, ascii.matches(url))
        assertTrue(url, url.contains("/timings/04-12-2026?"))
        assertTrue(url, url.contains("method=5"))
        val meteo = Sources.openMeteoUrl(PinnedPoint.SAQULA)
        assertTrue(meteo, ascii.matches(meteo))
    }

    @Test fun aParsedTimeIsAsciiAndTheScreenReadsTwelveHours() = underArabicLocale {
        val body = """{"data":{"timings":{"Fajr":"05:04","Sunrise":"06:35","Dhuhr":"11:47","Asr":"14:41","Maghrib":"17:00","Isha":"18:21"},"date":{"readable":"04 Dec 2026","hijri":{"date":"22-06-1448"}},"meta":{"timezone":"Africa/Cairo"}}}"""
        val parsed = AladhanParser.parse(body) as DataResult.Ok
        assertEquals("05:04", parsed.value.fajr)
        assertTrue("a stored time is not ascii: ${parsed.value.fajr}", ascii.matches(parsed.value.fajr))
        assertEquals("5:04 ص", PrayerClock.clock(5, 4))
        assertEquals("2:41 م", PrayerClock.clock(14, 41))
        assertEquals("06:17:00", PrayerClock.countdown(6 * 3600 + 17 * 60))
    }

    @Test fun theStoredSettingsTextIsAsciiUnderAnArabicDefaultLocale() = underArabicLocale {
        val map = PrayerSettingsCodec.encode(PrayerSettings(adhanOff = setOf(Prayer.ASR), leadMinutes = 20, iqamaMinutes = 10))
        map.values.forEach { assertTrue(it, ascii.matches(it)) }
        assertEquals("20", map[PrayerSettingsCodec.KEY_LEAD])
    }
}
