package com.uobidah.madridtv.screenhome

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

/** The bundled set: 366 short ayahs, one per day, and the day-of-year index right in a leap year and a common one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BundledAyahSourceTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val zone = TimeZone.getTimeZone("Africa/Cairo")

    private fun dayOf(year: Int, month: Int, day: Int): Long = Calendar.getInstance(zone).apply {
        clear(); set(year, month, day, 12, 0, 0)
    }.timeInMillis

    @Test fun theSetIsThreeHundredAndSixtySixShortAyahsInMushafOrder() {
        val src = BundledAyahSource(ctx) { zone }
        assertEquals("366 entries", 366, src.count())
        val all = (1..366).map { d -> src.ayahFor(dayOf(2028, Calendar.JANUARY, 1) + (d - 1) * 86_400_000L)!! }
        assertTrue("every entry is 200 code points or fewer", all.all { it.textAr.codePointCount(0, it.textAr.length) <= 200 })
        assertTrue("the words are never empty", all.all { it.textAr.isNotBlank() && it.surahNameAr.isNotBlank() })
        // Strictly increasing through the mushaf: the year walks the Quran once, in order, never back.
        for (i in 1 until all.size) {
            val prev = all[i - 1]; val cur = all[i]
            assertTrue("entry $i goes forward: ${prev.surah}:${prev.number} -> ${cur.surah}:${cur.number}",
                cur.surah > prev.surah || (cur.surah == prev.surah && cur.number > prev.number))
        }
        assertTrue("the year reaches the end of the mushaf", all.last().surah >= 110)
        assertTrue("the set is spread, not four surahs", all.map { it.surah }.toSet().size >= 90)
    }

    @Test fun everyDayOfALeapYearGetsItsOwnAyahInOrder() {
        val src = BundledAyahSource(ctx) { zone }
        val start = dayOf(2028, Calendar.JANUARY, 1)
        val seen = (0 until 366).map { src.ayahFor(start + it * 86_400_000L)!! }
        assertEquals("366 distinct ayahs", 366, seen.map { it.surah to it.number }.toSet().size)
        // 29 February is day 60, so it must be entry 60.
        val feb29 = src.ayahFor(dayOf(2028, Calendar.FEBRUARY, 29))!!
        assertEquals("29 February is entry 60", seen[59].surah to seen[59].number, feb29.surah to feb29.number)
        // The wrap: 1 January is entry 1 and 31 December is entry 366.
        assertEquals("1 January is the first entry", seen[0].surah to seen[0].number, src.ayahFor(dayOf(2028, Calendar.JANUARY, 1))!!.let { it.surah to it.number })
        assertEquals("31 December is the last entry", seen[365].surah to seen[365].number, src.ayahFor(dayOf(2028, Calendar.DECEMBER, 31))!!.let { it.surah to it.number })
    }

    @Test fun aCommonYearUsesTheFirstThreeHundredAndSixtyFiveAndNeverWraps() {
        val src = BundledAyahSource(ctx) { zone }
        val start = dayOf(2027, Calendar.JANUARY, 1)
        val seen = (0 until 365).map { src.ayahFor(start + it * 86_400_000L)!! }
        assertEquals("365 distinct ayahs", 365, seen.map { it.surah to it.number }.toSet().size)
        assertEquals("no entry repeats at the end of a common year", seen.first().surah to seen.first().number, src.ayahFor(dayOf(2027, Calendar.JANUARY, 1))!!.let { it.surah to it.number })
        assertNotEquals("31 December of a common year is not the first entry", seen.first().surah to seen.first().number, src.ayahFor(dayOf(2027, Calendar.DECEMBER, 31))!!.let { it.surah to it.number })
    }
}
