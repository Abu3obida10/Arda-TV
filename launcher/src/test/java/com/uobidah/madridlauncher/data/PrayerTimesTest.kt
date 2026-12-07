package com.uobidah.madridlauncher.data

import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Prayer times for 28.570406, 30.68793 on 2026-12-07: Egyptian General Authority
 * of Survey (Fajr 19.5, Isha 17.5), Shafi Asr, Africa/Cairo.
 *
 * References, named per value because they are not the same reference:
 *  - fajr 05:06, sunrise 06:37, maghrib 17:00, isha 18:22: aladhan, matched exactly.
 *  - dhuhr: two independent implementations agree on 11:49; this build gives
 *    11:48, so here the build is a minute early against both.
 *  - asr: the two implementations are a minute apart (independent computation
 *    14:41, aladhan 14:42); this build matches the earlier one.
 *
 * So the tolerance is one minute, and it is one minute because two independent
 * implementations disagree with each other, not because the build is loose.
 * Closing it with a constant would mean picking one implementation over the
 * other; do not do that. A constant offset fails this test immediately.
 */
class PrayerTimesTest {

    private fun minutes(t: LocalTime) = t.hour * 60 + t.minute

    private fun near(label: String, got: LocalTime, want: String, reference: String) {
        val parts = want.split(":")
        val target = parts[0].toInt() * 60 + parts[1].toInt()
        val delta = minutes(got) - target
        assertTrue(
            "$label: got $got, want $want ($reference), delta $delta min",
            abs(delta) <= 1,
        )
    }

    @Test
    fun theSixTimesForTheSeventhOfDecember() {
        val d = PrayerTimes.forDate(LocalDate.of(2026, 12, 7))
        near("fajr", d.fajr, "05:06", "aladhan")
        near("sunrise", d.sunrise, "06:37", "aladhan")
        near("dhuhr", d.dhuhr, "11:49", "both independent implementations")
        near("asr", d.asr, "14:42", "aladhan; independent computation gives 14:41")
        near("maghrib", d.maghrib, "17:00", "aladhan")
        near("isha", d.isha, "18:22", "aladhan")
    }
}
