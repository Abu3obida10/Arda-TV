package com.uobidah.madridtv.designkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM, no Android and no Robolectric. */
class GlyphFoldTest {
    private val published = listOf(
        "Jo\u00E3o Pedro" to "Joao Pedro",
        "1. FC K\u00F6ln" to "1. FC Koln",
        "Gr\u00F8nb\u00E6k" to "Gronbaek",
        "Gu\u00F0mundsson" to "Gudmundsson",
        "\u010Cerin" to "Cerin",
        "Garc\u00EDa" to "Garcia",
        "Nguy\u1EC5n Th\u1ED9" to "Nguyen Tho",
        "\u00D8degaard" to "Odegaard",
        "\u0141ukasz" to "Lukasz",
        "\u00DEorsteinn" to "Thorsteinn",
        "Wei\u00DF" to "Weiss",
        "\u0110or\u0111e" to "Dorde",
        "\u00C7alhano\u011Flu \u015Eahin \u0131" to "Calhanoglu Sahin i",
        "\u017Dabka \u00D1 \u00DA" to "Zabka N U"
    )

    @Test
    fun everyPublishedNameFoldsToSomethingSafe() {
        for ((src, want) in published) {
            assertFalse("$src should start unsafe", Glyphs.isSafe(src))
            val f = Glyphs.foldForDisplay(src)
            assertTrue("$src -> $f is not safe", Glyphs.isSafe(f))
            assertEquals(want, f)
        }
    }

    @Test
    fun theOWithDotBelowAndCircumflexFoldsToO() {
        assertEquals("o", Glyphs.foldForDisplay("\u1ED9"))
    }

    @Test
    fun plainAsciiComesBackIdentical() {
        val n = "Mohamed Salah"
        assertSame(n, Glyphs.foldForDisplay(n))
    }

    @Test
    fun availableGlyphsAreKept() {
        val ar = "\u0645\u062D\u0645\u062F \u0635\u0644\u0627\u062D"
        assertEquals(ar, Glyphs.foldForDisplay(ar))
        // mixed: the Arabic part stays, only the Latin accent folds
        assertEquals(ar + " Jose", Glyphs.foldForDisplay(ar + " Jos\u00E9"))
    }

    @Test
    fun unfoldableCharactersAreNotInvented() {
        val star = "a\u2605"
        assertEquals(star, Glyphs.foldForDisplay(star))
    }
}
