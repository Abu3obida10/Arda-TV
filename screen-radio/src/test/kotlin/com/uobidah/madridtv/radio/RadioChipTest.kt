package com.uobidah.madridtv.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bar's chip, tested where the meaning lives. The home draws the chip; what a press does is decided here, and
 * these tests press it and check the stream, not a callback.
 */
class RadioChipTest {

    private fun twoStations() = listOf(
        RadioStations.CAIRO_QURAN,
        Station("second", "إذاعة تجريبية", "بث مباشر", listOf("https://example.invalid/second"))
    )

    @Test
    fun pressingTheChipStartsTheSelectedStationOnItsRealUrl() {
        val engine = FakeEngine()
        val c = RadioController(twoStations(), engine)
        assertTrue(RadioChip.press(c))
        assertEquals(RadioStatus.LOADING, c.status)
        assertEquals(RadioStations.CAIRO_QURAN.urls.first(), engine.played.single())
        assertEquals(RadioStations.CAIRO_QURAN.name, RadioChip.label(c))
    }

    @Test
    fun pressingTheChipStartsTheStationTheUserChoseNotTheFirstInTheList() {
        val engine = FakeEngine()
        val c = RadioController(twoStations(), engine)
        c.select(1)
        c.stop()
        engine.played.clear()
        assertTrue(RadioChip.press(c))
        assertEquals(listOf("https://example.invalid/second"), engine.played)
    }

    @Test
    fun theChipPausesResumesAndCancelsTheSameStation() {
        val engine = FakeEngine()
        val c = RadioController(twoStations(), engine)
        RadioChip.press(c)
        engine.playing()
        assertTrue(RadioChip.isPlaying(c))
        assertTrue(RadioChip.press(c))
        assertEquals(RadioStatus.PAUSED, c.status)
        assertFalse(RadioChip.isPlaying(c))
        assertTrue(RadioChip.press(c))
        assertEquals(RadioStatus.PLAYING, c.status)
        assertEquals(1, engine.played.size)
    }

    @Test
    fun theChipAfterAFailureStartsTheStationAgainInsteadOfDoingNothing() {
        val engine = FakeEngine()
        val c = RadioController(twoStations(), engine)
        RadioChip.press(c)
        engine.failed("A")
        engine.failed("B")
        assertEquals(RadioStatus.ERROR, c.status)
        assertTrue(RadioChip.press(c))
        assertEquals(RadioStatus.LOADING, c.status)
        assertEquals(RadioStations.CAIRO_QURAN.urls.first(), engine.played.last())
    }

    @Test
    fun theChipLabelFallsBackToTheWordWhenNothingIsPlaying() {
        val c = RadioController(twoStations(), FakeEngine())
        assertEquals("الراديو", RadioChip.label(c))
    }
}
