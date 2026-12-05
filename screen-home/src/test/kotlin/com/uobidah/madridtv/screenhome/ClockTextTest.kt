package com.uobidah.madridtv.screenhome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

/** The 12-hour marker, including the two cases that usually break: midnight and noon. */
class ClockTextTest {
    private val cairo = 120

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        LocalDateTime.of(y, mo, d, h, mi).toInstant(ZoneOffset.ofTotalSeconds(cairo * 60)).toEpochMilli()

    @Test fun eveningIsPm() = assertEquals("6:52:00 م", HomeModelBuilder.clockText(at(2026, 12, 4, 18, 52), cairo))

    @Test fun lateEveningIsPm() = assertEquals("11:05:00 م", HomeModelBuilder.clockText(at(2026, 12, 4, 23, 5), cairo))

    @Test fun midnightIsTwelveAm() = assertEquals("12:05:00 ص", HomeModelBuilder.clockText(at(2026, 12, 5, 0, 5), cairo))

    @Test fun noonIsTwelvePm() = assertEquals("12:30:00 م", HomeModelBuilder.clockText(at(2026, 12, 4, 12, 30), cairo))

    @Test fun morningIsAm() = assertEquals("11:47:00 ص", HomeModelBuilder.clockText(at(2026, 12, 4, 11, 47), cairo))

    @Test fun earlyMorningIsAm() = assertEquals("5:04:00 ص", HomeModelBuilder.clockText(at(2026, 12, 4, 5, 4), cairo))

    @Test fun theBarClockIsTwentyFourHour() = assertEquals("03:50:00", HomeModelBuilder.clock24(at(2026, 12, 4, 3, 50), cairo))

    @Test fun theBarClockAfterNoonStaysTwentyFourHour() = assertEquals("15:50:00", HomeModelBuilder.clock24(at(2026, 12, 4, 15, 50), cairo))

    @Test fun theBarClockAtMidnightIsZero() = assertEquals("00:05:00", HomeModelBuilder.clock24(at(2026, 12, 5, 0, 5), cairo))
}

/** The one-formatter contract: the hour and its marker are rendered together, never composed. */
class ClockTextSourceTest {
    private val cairo = 120
    private fun at(h: Int, mi: Int): Long =
        LocalDateTime.of(2026, 12, 4, h, mi).toInstant(ZoneOffset.ofTotalSeconds(cairo * 60)).toEpochMilli()

    @Test fun everyHourHasLatinDigitsAndOnePlainSpace() {
        for (h in 0..23) {
            val t = HomeModelBuilder.clockText(at(h, 7), cairo)
            assertTrue("hour $h: Arabic-Indic digit in [$t]", t.none { it in '\u0660'..'\u0669' })
            assertTrue("hour $h: Arabic-Indic digit in [$t]", t.none { it in '\u06F0'..'\u06F9' })
            assertTrue("hour $h: non-breaking space in [$t]", !t.contains('\u00A0') && !t.contains('\u202F'))
            assertEquals("hour $h: parts of [$t]", 2, t.split(" ").size)
        }
    }

    @Test fun markerIsTheArabicOne() {
        for (h in 0..23) {
            val marker = HomeModelBuilder.clockText(at(h, 7), cairo).split(" ")[1]
            assertTrue("hour $h: marker [$marker]", marker == HomeText.AM || marker == HomeText.PM)
        }
    }
}

/** A favourite whose name differs from the file by a hamza or an alef maqsura still finds its fixture. */
class FromFixtureNearMissTest {
    private val now = java.time.LocalDateTime.of(2026, 12, 4, 15, 50).toInstant(java.time.ZoneOffset.ofHours(2)).toEpochMilli()

    private fun input(name: String, fileHome: String) = HomeInput(
        nowMs = now, tzOffsetMinutes = 120,
        favourites = listOf(Favourite("al-ahly", name)),
        matches = com.uobidah.madridtv.contracts.DataResult.Failure(com.uobidah.madridtv.contracts.FailureReason.NO_DATA, "none"),
        prayer = com.uobidah.madridtv.contracts.DataResult.Failure(com.uobidah.madridtv.contracts.FailureReason.NO_DATA, "none"),
        weather = com.uobidah.madridtv.contracts.DataResult.Failure(com.uobidah.madridtv.contracts.FailureReason.NO_DATA, "none"),
        favouriteFixtures = listOf(FavFixture("k1", fileHome, "أسكو كارا", now + 3_600_000L, "كأس الكونفيدرالية"))
    )

    @Test fun hamzaAndAlefMaqsuraStillFindTheFixture() {
        for (variant in listOf("الأهلي", "الأهلى", "الاهلي")) {
            val m = HomeModelBuilder.build(input(variant, "الأهلي"))
            val c = m.cards.first()
            assertEquals("variant [$variant] lost its fixture", "k1", c.matchKey)
            assertEquals("variant [$variant] has no opponent", "أسكو كارا", c.oppName)
        }
    }

    @Test fun aDifferentClubIsNotMatched() {
        val m = HomeModelBuilder.build(input("الزمالك", "الأهلي"))
        assertEquals("a different club matched a fixture", null, m.cards.first().matchKey)
    }
}
