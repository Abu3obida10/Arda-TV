package com.uobidah.madridlauncher.ui.theme

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A colour token that is the colour of the surface under it paints text nobody
 * can read. That is what happened to the competition line: the token was
 * sampled from the card's background instead of from the glyphs, so every card
 * header vanished on the unfocused cards and looked half-cut on the focused one.
 *
 * This reads the shipped token file and measures contrast, so the same mistake
 * cannot come back through a re-sample.
 */
class TokensContrastTest {

    // Plain JUnit, so the token file is read as text: android.jar's org.json is a
    // stub outside a Robolectric run and returns nothing to parse.
    private val text: String by lazy { File("/downloads/madrid-launcher/design/tokens.json").readText() }

    private fun hex(name: String): Int {
        val block = Regex("\"" + Regex.escape(name) + "\"\\s*:\\s*\\{[^}]*?\"hex\"\\s*:\\s*\"(#[0-9A-Fa-f]{6})\"").find(text)
            ?: error("token $name not found in design/tokens.json")
        return block.groupValues[1].removePrefix("#").toInt(16)
    }

    /** WCAG relative luminance of an sRGB colour. */
    private fun luminance(rgb: Int): Double {
        fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        val r = channel((rgb shr 16) and 0xFF)
        val g = channel((rgb shr 8) and 0xFF)
        val b = channel(rgb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrast(fg: Int, bg: Int): Double {
        val a = luminance(fg)
        val b = luminance(bg)
        val hi = maxOf(a, b)
        val lo = minOf(a, b)
        return (hi + 0.05) / (lo + 0.05)
    }

    /**
     * The value this token carried until today, kept as a pin: it is the card's
     * own background, so it measures far under the floor. If a future re-sample
     * lands on the background again, this line says so before the render does.
     */
    @Test
    fun theBackgroundColourThisTokenUsedToCarryFailsTheSameTest() {
        val card = hex("card")
        val old = 0x070B16
        val ratio = contrast(old, card)
        println("HARNESS old competition_grey #070B16 vs card=#%06X contrast=%.2f (must be under 4.5)".format(card, ratio))
        assertTrue("the old value now passes, so this pin is stale", ratio < 4.5)
    }

    @Test
    fun everyTextTokenStandsOffItsSurface() {
        val card = hex("card")
        val cases = listOf(
            Triple("competition_grey", hex("competition_grey"), 4.5),
            Triple("text_white", hex("text_white"), 7.0),
            Triple("gold", hex("gold"), 3.0),
        )
        for ((name, value, floor) in cases) {
            val ratio = contrast(value, card)
            println("HARNESS token=$name hex=#%06X vs card=#%06X contrast=%.2f floor=%.1f".format(value, card, ratio, floor))
            assertTrue("token $name is too close to the card colour: %.2f:1, floor %.1f:1".format(ratio, floor), ratio >= floor)
        }
    }
}
