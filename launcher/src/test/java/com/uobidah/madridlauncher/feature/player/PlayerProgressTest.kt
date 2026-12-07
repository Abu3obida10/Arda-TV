package com.uobidah.madridlauncher.feature.player

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * الغلطة اللي الرندر وقع فيها (#2 في docs/measure/CORRECTIONS.md): المقبض
 * والتعبئة كانوا عند 58% والأوقات عند 77.1%. الاختبارات دي بتثبت إن المستحيل
 * ده ميقدرش يتكرر: كل رقم في المشغل بيتولد من `fraction`.
 */
class PlayerProgressTest {

    private val duration = 3L * 3600_000 + 24 * 60_000 + 13_000 // 3:24:13
    private val position = 2L * 3600_000 + 37 * 60_000 + 30_000 // 2:37:30

    @Test
    fun fractionIsPositionOverDuration() {
        assertEquals(0f, PlayerProgress.fraction(0, duration), 0.0001f)
        assertEquals(1f, PlayerProgress.fraction(duration, duration), 0.0001f)
        assertEquals(0.7713f, PlayerProgress.fraction(position, duration), 0.001f)
    }

    @Test
    fun zeroDurationDoesNotDivideByZero() {
        assertEquals(0f, PlayerProgress.fraction(5000, 0), 0f)
        assertEquals(0f, PlayerProgress.fraction(5000, -1), 0f)
    }

    @Test
    fun knobAndFillComeFromTheSameFraction() {
        val trackLeft = 226f
        val trackWidth = 1523f
        val f = PlayerProgress.fraction(position, duration)
        val played = PlayerProgress.playedWidthPx(trackWidth, f)
        val knob = PlayerProgress.knobCenterX(trackLeft, trackWidth, f)
        // المسار عربي: التعبئة من اليمين، فمركز المقبض = الحافة اليمين − عرض التعبئة
        assertEquals(trackLeft + trackWidth - played, knob, 0.01f)
        // 77.1% ⇒ التعبئة 1174.6px مقاسة من اليمين (1749)، مش 883px زي الرندر
        assertEquals(1174.6f, played, 1.5f)
        // ومركز المقبض عند 1749 − 1174.6 = 574.4، مش 866 زي الرندر
        assertEquals(574.4f, knob, 1.5f)
    }

    @Test
    fun timecodesAgreeWithTheFraction() {
        assertEquals("2:37:30", PlayerProgress.elapsed(position))
        assertEquals("46:43", PlayerProgress.remaining(position, duration))
        assertEquals("3:24:13", PlayerProgress.timecode(duration))
        // المجموع لازم يرجع للكلي بالظبط
        assertEquals(duration, position + (duration - position))
    }

    @Test
    fun latinByDefaultEasternOnRequest() {
        assertEquals("2:37:30", PlayerProgress.timecode(position, Numerals.Latin))
        assertEquals("٢:٣٧:٣٠", PlayerProgress.timecode(position, Numerals.Eastern))
        assertEquals("19+", Digits.of("19+", Numerals.Latin))
        assertEquals("١٩+", Digits.of("19+", Numerals.Eastern))
        assertEquals("0:05", PlayerProgress.timecode(5000, Numerals.Latin))
        assertEquals("١١٤", Digits.of(114, Numerals.Eastern))
    }

    @Test
    fun knobStaysInsideTheTrack() {
        val left = 100f
        val width = 1523f
        assertEquals(left + width, PlayerProgress.knobCenterX(left, width, 0f), 0.01f)
        assertEquals(left, PlayerProgress.knobCenterX(left, width, 1f), 0.01f)
        assertEquals(left + width, PlayerProgress.knobCenterX(left, width, -3f), 0.01f)
        assertEquals(left, PlayerProgress.knobCenterX(left, width, 9f), 0.01f)
    }
}
