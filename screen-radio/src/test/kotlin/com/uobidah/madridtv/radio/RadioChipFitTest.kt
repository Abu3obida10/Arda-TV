package com.uobidah.madridtv.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The chip's width policy, on the two bars that matter: his TV's real layout box (1559 wide) and the design stage
 * (1280). The text widths are the ones measured from the app's own faces at the bar's sizes (see docs/CHIP-BUDGET.md).
 */
class RadioChipFitTest {
    // "الراديو" at 11sp, and the full station name at 11sp bold.
    private val word = 27.79f
    private val name = 137.46f

    /** What is left for the chip after settings, search, two HDMI chips and the prayer strip. */
    private fun budget(barWidth: Float, hdmi: Float, strip: Float) = barWidth / 2f - 240f - 8f - 30f - 98f - 2 * hdmi - strip

    @Test
    fun onHisTvTheChipCanShowTheStationNameIfTheHdmiChipsGoNarrow() {
        val left = budget(1559f, hdmi = 44f, strip = 100.1f)
        assertTrue("budget $left", left > 175f)
        val fit = RadioChipFit.choose(left, playing = true, wordWidthDp = word, nameWidthDp = name)
        assertTrue("the name chip", fit.station)
        assertEquals(38f + name, fit.widthDp, 0.01f)
        assertFalse(fit.glyphOnly)
    }

    @Test
    fun onHisTvWithFullHdmiChipsAndTheClockTimeTheChipKeepsItsWord() {
        val left = budget(1559f, hdmi = 78f, strip = 139.7f)
        val fit = RadioChipFit.choose(left, playing = true, wordWidthDp = word, nameWidthDp = name)
        assertFalse("no room for the name", fit.station)
        assertEquals(RadioChipFit.WORD, fit.label)
        assertEquals(38f + word, fit.widthDp, 0.01f)
    }

    @Test
    fun at1280TheChipIsTheWordAndNeverJustAnIconWhenTheWordFits() {
        val left = budget(1280f, hdmi = 44f, strip = 100.1f)
        val fit = RadioChipFit.choose(left, playing = true, wordWidthDp = word, nameWidthDp = name)
        assertFalse(fit.station)
        assertFalse("a word, not a bare icon", fit.glyphOnly)
        assertEquals(RadioChipFit.WORD, fit.label)
    }

    @Test
    fun withNoRoomAtAllTheChipFallsBackToTheGlyph() {
        val fit = RadioChipFit.choose(30f, playing = true, wordWidthDp = word, nameWidthDp = name)
        assertTrue(fit.glyphOnly)
        assertEquals(RadioChipFit.GLYPH, fit.widthDp, 0.01f)
    }

    @Test
    fun idleAlwaysShowsTheWordWhenThereIsRoomForIt() {
        val fit = RadioChipFit.choose(200f, playing = false, wordWidthDp = word, nameWidthDp = name)
        assertEquals(RadioChipFit.WORD, fit.label)
        assertFalse(fit.station)
    }
}
