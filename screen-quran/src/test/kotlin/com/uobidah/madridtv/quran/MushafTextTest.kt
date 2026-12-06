package com.uobidah.madridtv.quran

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * The bundled text, read the way the screen reads it. These are plain JVM tests: the reader is a data path first, and a
 * file that is short, padded or missing a verse must fail here rather than draw a page that looks like the Quran.
 */
class MushafTextTest {
    private val gz = File("src/main/assets/quran/mushaf.json.gz")
    /**
     * The packaging can go either way: on this box AGP decompresses the asset (the APK entry is plain JSON), and a build
     * that copies it with the suffix dropped leaves gzip bytes named `mushaf.json`. The loader decides on the magic
     * bytes, so both bodies must read as the same text. This is the gzip-named-json case, on the real file.
     */
    @Test fun aGzipBodyNamedJsonStillReads() {
        val bytes = gz.readBytes()
        assertTrue("the fixture is not gzip", bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte())
        val t = MushafLoader.parse(MushafLoader.unpack(bytes))
        assertEquals(114, t.surahs.size)
        assertEquals(6236, t.verses)
    }

    /** The body the build actually ships: read from the merged asset, not from the source tree. */
    @Test fun theMergedAssetTheBuildShipsReads() {
        val merged = File("build/intermediates/assets/debug/mergeDebugAssets/quran/mushaf.json")
        org.junit.Assume.assumeTrue("no merged asset on this build", merged.exists())
        val t = MushafLoader.parse(MushafLoader.unpack(merged.readBytes()))
        assertEquals(114, t.surahs.size)
        assertEquals(6236, t.verses)
    }

    private val text by lazy { MushafLoader.parse(MushafLoader.unpack(gz.readBytes())) }

    @Test fun theBundledFileIsTheWholeQuran() {
        assertEquals("surahs", 114, text.surahs.size)
        assertEquals("verses", 6236, text.verses)
        text.surahs.forEachIndexed { i, s -> assertEquals("surah ${i + 1} is numbered ${s.number}", i + 1, s.number) }
        assertEquals(7, text.surah(1)!!.verses)
        assertEquals(286, text.surah(2)!!.verses)
        assertEquals(6, text.surah(114)!!.verses)
    }

    /** The basmala is 1:1 and the opening of every surah but التوبة; it is in the text, so the reader never adds one. */
    @Test fun theBasmalaIsWhereTheTextPutsIt() {
        assertTrue(text.surah(1)!!.ayahs[0].startsWith("بِسْمِ"))
        assertTrue("2:1 opens with the basmala in this edition", text.surah(2)!!.ayahs[0].startsWith("بِسْمِ"))
        assertFalse("9:1 has no basmala", text.surah(9)!!.ayahs[0].startsWith("بِسْمِ"))
    }

    @Test fun noVerseIsBlankAndNoByteOrderMarkSurvives() {
        for (s in text.surahs) for ((i, a) in s.ayahs.withIndex()) {
            assertTrue("${s.number}:${i + 1} is blank", a.isNotBlank())
            assertFalse("${s.number}:${i + 1} carries a byte-order mark", a.contains('\uFEFF'))
            assertEquals("${s.number}:${i + 1} is not trimmed", a, a.trim())
        }
    }

    /** What the reader lays out is one string per surah, and every verse is in it with its own number. */
    @Test fun theReaderTextCarriesEveryVerseAndItsNumber() {
        for (number in listOf(1, 2, 9, 112, 114)) {
            val s = text.surah(number)!!
            val body = s.oneText()
            for ((i, a) in s.ayahs.withIndex()) {
                assertTrue("surah $number: verse ${i + 1} is not in the reader's text", body.contains(a))
                assertTrue("surah $number: verse ${i + 1} has no number",
                    body.contains("\uFD3E" + (i + 1).toString() + "\uFD3F"))
            }
            assertTrue("surah $number does not end on its last verse's number",
                body.trimEnd().endsWith("\uFD3E" + s.verses.toString() + "\uFD3F"))
        }
    }

    /** The number a reader sees is Arabic-Indic, and only the number is: the text itself is never rewritten. */
    @Test fun verseNumbersAreArabicIndicDigits() {
        val body = text.surah(1)!!.oneText()
        assertTrue(body.contains("\uFD3E\u0661\uFD3F"))
        assertTrue(body.contains("\uFD3E\u0667\uFD3F"))
        assertFalse("the reader's text carries a Latin digit", body.any { it in '0'..'9' })
    }

    @Test fun aShortFileIsRejectedAndNotDrawnAsAQuran() {
        val one = """{"edition":"x","surahs":[{"id":1,"name":"س","ayahs":["بِسْمِ ٱللَّهِ"]}]}"""
        val e = assertThrows(IllegalArgumentException::class.java) { MushafLoader.parse(one) }
        assertTrue("the failure does not name the surah count: ${e.message}", e.message!!.contains("عدد السور"))
    }

    @Test fun aFileWithTheWrongVerseCountIsRejected() {
        val surahs = (1..114).joinToString(",") { """{"id":$it,"name":"س$it","ayahs":["آية"]}""" }
        val e = assertThrows(IllegalArgumentException::class.java) { MushafLoader.parse("""{"surahs":[$surahs]}""") }
        assertTrue("the failure does not name the verse count: ${e.message}", e.message!!.contains("عدد الآيات"))
    }

    @Test fun aBlankVerseIsRejected() {
        val surahs = (1..114).joinToString(",") { """{"id":$it,"name":"س$it","ayahs":["آية"]}""" }
            .replace("""{"id":1,"name":"س1","ayahs":["آية"]}""", """{"id":1,"name":"س1","ayahs":["  "]}""")
        assertThrows(IllegalArgumentException::class.java) { MushafLoader.parse("""{"surahs":[$surahs]}""") }
    }

    /** The asset is gzipped; the loader decides by the bytes, so a plain body works too and a rename cannot break it. */
    @Test fun theLoaderAcceptsAGzipBodyAndAPlainOne() {
        val plain = """{"surahs":[]}"""
        assertEquals("a plain body is passed through unchanged", plain, MushafLoader.unpack(plain.toByteArray()))
        val body = MushafLoader.unpack(gz.readBytes())
        assertTrue("the gzipped asset did not decode to JSON", body.startsWith("{\"edition\""))
        assertEquals("decoding twice gives two different texts", body, MushafLoader.unpack(gz.readBytes()))
    }
}
