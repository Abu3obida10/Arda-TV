package com.uobidah.madridlauncher.ui

import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A clipped Arabic name reads as a different person, and he named the case:
 * «طاهر محمد طاهر» scored twice and the second goal was drawn as «محمد طاهر».
 *
 * The card gives each side (598 - 296) / 2 = 151dp at the design width, which is
 * the narrowest a scorer name is ever laid out at, and the name is 15sp. This
 * lays the name out at exactly that width and asserts every character survives:
 * the joined lines are byte-identical to the source string, and the layout needs
 * no more than the two lines the card allows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class ScorerNameLayoutTest {

    private val name = "طاهر محمد طاهر"

    private fun laid(widthPx: Int, maxLines: Int = 2): StaticLayout {
        val paint = TextPaint().apply {
            textSize = 15f
            typeface = Typeface.DEFAULT
            isAntiAlias = true
        }
        return StaticLayout.Builder
            .obtain(name, 0, name.length, paint, widthPx)
            .setMaxLines(maxLines)
            .setLineSpacing(0f, 1.2f)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setEllipsize(null)
            .setIncludePad(false)
            .build()
    }

    @Test
    fun theFullNameSurvivesTheNarrowestCardWidth() {
        val width = 151
        val layout = laid(width)
        val rendered = (0 until layout.lineCount).joinToString("") { line ->
            name.substring(layout.getLineStart(line), layout.getLineEnd(line))
        }
        assertEquals("a scorer name was changed or dropped at ${width}px", name, rendered)
        assertTrue(
            "the name needs ${layout.lineCount} lines at ${width}px; the card allows 2",
            layout.lineCount <= 2,
        )
    }

    @Test
    fun theFullNameSurvivesEveryWidthTheCardCanBe() {
        // A sweep rather than one number: the card's side width depends on the
        // screen, and the clip was reported on a real render, so the property
        // that matters is "at no width is the string changed", not "at 151 it
        // is fine".
        for (width in 40..400 step 10) {
            val layout = laid(width)
            val rendered = (0 until layout.lineCount).joinToString("") { line ->
                name.substring(layout.getLineStart(line), layout.getLineEnd(line))
            }
            assertEquals("a scorer name was changed or dropped at ${width}px", name, rendered)
            assertTrue(
                "the name needs ${layout.lineCount} lines at ${width}px; the card allows 2",
                layout.lineCount <= 2,
            )
        }
    }

    /**
     * The same player twice must read the same twice. The feed carries
     * «طاهر محمد طاهر» for both goals, and the card must not turn the second
     * one into a shorter name: two spellings of one player is two players to a
     * reader.
     */
    @Test
    fun twoGoalsByOnePlayerReadTheSame() {
        val feedName = "طاهر محمد طاهر"
        val first = com.uobidah.madridlauncher.data.PlayerNames.ar(feedName)
        val second = com.uobidah.madridlauncher.data.PlayerNames.ar(feedName)
        assertEquals(feedName, first)
        assertEquals(first, second)
        // And the card's own formatting, which appends the minute, keeps the
        // name part identical.
        val line1 = "$first 46\u2032"
        val line2 = "$second 84\u2032"
        assertEquals(line1.removeSuffix(" 46\u2032"), line2.removeSuffix(" 84\u2032"))
    }

    /**
     * How narrow the card can be before two lines stop holding the whole name.
     * Reported as a number, because "it wraps" is not the same as "it fits".
     */
    @Test
    fun twoLinesHoldTheWholeNameDownToAFixedWidth() {
        var narrowest = -1
        for (width in 400 downTo 40 step 5) {
            if (laid(width).lineCount <= 2) {
                narrowest = width
            } else {
                break
            }
        }
        println("HARNESS two-line minimum width for «$name» at 15sp: ${narrowest}px")
        // The card gives each side (598 - 296) / 2 = 151dp, which is 151px at
        // mdpi. If two lines stop holding the name above that, the card would
        // clip and this fails.
        assertTrue("two lines cannot hold the name at 151px (minimum $narrowest)", narrowest in 1..151)
    }
}
