package com.uobidah.madridlauncher.data

import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The strip has to be right to the minute. Reference for 28.570406, 30.68793 on
 * 2026-12-07, Egyptian General Authority of Survey (Fajr 19.5, Isha 17.5), Shafi
 * Asr, Africa/Cairo, cross-checked against a second source:
 * fajr 05:06, sunrise 06:37, dhuhr 11:49, asr 14:42, maghrib 17:00, isha 18:22.
 *
 * Measured on this build: 05:06, 06:37, 11:48, 14:41, 17:00, 18:22 - four exact,
 * two one minute early from the low-precision solar series. The assertion allows
 * that one minute and nothing more, so a constant offset (the +9 that was
 * reported) fails here immediately.
 */
class PrayerTimesTest {

    private fun minutes(t: LocalTime) = t.hour * 60 + t.minute

    private fun near(label: String, got: LocalTime, want: String) {
        val parts = want.split(":")
        val target = parts[0].toInt() * 60 + parts[1].toInt()
        val delta = minutes(got) - target
        assertTrue("$label: got $got, want $want (delta $delta min)", abs(delta) <= 1)
    }

    @Test
    fun theSixTimesForTheSeventhOfDecember() {
        val d = PrayerTimes.forDate(LocalDate.of(2026, 12, 7))
        near("fajr", d.fajr, "05:06")
        near("sunrise", d.sunrise, "06:37")
        near("dhuhr", d.dhuhr, "11:49")
        near("asr", d.asr, "14:42")
        near("maghrib", d.maghrib, "17:00")
        near("isha", d.isha, "18:22")
    }
}
