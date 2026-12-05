package com.uobidah.madridtv.dataprayerweather

import org.junit.Assert.assertEquals
import org.junit.Test

/** The plural rules, over the numbers the two stepper rows can actually hold. */
class ArabicMinutesTest {
    @Test fun oneAndTwoHaveTheirOwnWords() {
        assertEquals("دقيقة واحدة", ArabicMinutes.format(1))
        assertEquals("دقيقتان", ArabicMinutes.format(2))
    }

    @Test fun threeToTenTakeThePlural() {
        assertEquals("3 دقائق", ArabicMinutes.format(3))
        assertEquals("5 دقائق", ArabicMinutes.format(5))
        assertEquals("10 دقائق", ArabicMinutes.format(10))
    }

    @Test fun elevenAndAboveTakeTheSingular() {
        assertEquals("11 دقيقة", ArabicMinutes.format(11))
        assertEquals("30 دقيقة", ArabicMinutes.format(30))
        assertEquals("60 دقيقة", ArabicMinutes.format(60))
    }
}
