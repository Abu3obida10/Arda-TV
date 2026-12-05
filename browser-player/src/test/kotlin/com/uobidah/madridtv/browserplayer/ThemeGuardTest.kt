package com.uobidah.madridtv.browserplayer

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Colours come from the design kit by slot name, and no text is set below the kit's 16sp floor. */
class ThemeGuardTest {
    private fun sources() = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.toList()

    @Test fun noHardcodedColourLiterals() {
        val bad = Regex("0x[0-9A-Fa-f]{8}|Color\\.parseColor|Color\\.(WHITE|BLACK|RED|GREEN|BLUE|YELLOW)\\b")
        val hits = sources().flatMap { f -> f.readLines().filter { bad.containsMatchIn(it) }.map { "${f.name}: ${it.trim()}" } }
        // Black is the video backdrop, not a theme colour.
        val real = hits.filter { !it.contains("Color.BLACK") }
        assertTrue("literals: $real", real.isEmpty())
    }

    @Test fun noSmallTextSizes() {
        val bad = Regex("textSize\\s*=\\s*(\\d+)f|setTextSize\\([^,]+,\\s*(\\d+)f")
        val small = sources().flatMap { f ->
            f.readLines().mapNotNull { l -> bad.find(l)?.let { m -> (m.groupValues[1].ifEmpty { m.groupValues[2] }).toInt() }?.takeIf { it < 16 }?.let { "${f.name}: $l" } }
        }
        assertTrue("small: $small", small.isEmpty())
    }
}
