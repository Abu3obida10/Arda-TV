package com.uobidah.madridtv.screenallmatches

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** No unicode glyph icons in this module: only ASCII and the Arabic letter block, and no Arabic-Indic digits. */
class AmGlyphGuardTest {
    private fun files(): List<File> {
        val root = File("src/main")
        return root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }.toList()
    }

    @Test fun onlyAsciiAndArabicLetters() {
        val bad = mutableListOf<String>()
        for (f in files()) f.readText().forEachIndexed { i, ch ->
            val c = ch.code
            val ok = c < 128 || c in 0x0621..0x064A || c in 0x064B..0x0652 || c == 0x061F || c == 0x060C
            if (!ok) bad += "${f.name}@$i U+%04X".format(c)
        }
        assertTrue("non-text glyphs found: $bad", bad.isEmpty())
    }

    @Test fun noArabicIndicDigits() {
        val bad = files().filter { f -> f.readText().any { it.code in 0x0660..0x0669 || it.code in 0x06F0..0x06F9 } }.map { it.name }
        assertTrue("arabic-indic digits in $bad", bad.isEmpty())
    }

    @Test fun noEllipsisCharacterOrDots() {
        val bad = files().filter { f -> f.readText().contains('\u2026') || f.readText().contains("...") && f.extension == "xml" }.map { it.name }
        assertTrue("ellipsis in $bad", bad.isEmpty())
    }
}
