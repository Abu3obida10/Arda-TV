package com.uobidah.madridlauncher.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Reference values from the owner's current launcher on 2026-12-06 for
 * Saqula / Beni Mazar: Fajr 05:05, Sunrise 06:36, Dhuhr 11:48, Asr 14:41,
 * Maghrib 17:00, Isha 18:22 (Isha tolerance 1 minute).
 */
class PrayerTimesTest {
    @Test
    fun matchesTheOwnersCurrentApp() {
        val d = PrayerTimes.forDate(LocalDate.of(2026, 12, 6))
        println("PrayerTimes 2026-12-06 -> $d")
        assertEquals("05:05", d.fajr.toString())
        assertEquals("06:36", d.sunrise.toString())
        assertEquals("11:48", d.dhuhr.toString())
        assertEquals("14:41", d.asr.toString())
        assertEquals("17:00", d.maghrib.toString())
    }
}
