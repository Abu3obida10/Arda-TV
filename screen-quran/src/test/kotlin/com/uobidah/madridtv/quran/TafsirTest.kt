package com.uobidah.madridtv.quran

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * The tafsir is opened by byte offset, so these tests prove the two things that can go wrong silently: a verse opening
 * the wrong record, and a verse the data does not have opening something that reads as text.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class TafsirTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    /**
     * Reading the three source files (15, 9.7 and 2.4 MB) through Robolectric's shadow AssetManager kills the test JVM:
     * exit 137, out of memory, with the module's 700m heap. The disk source reads the same bytes in one seek and one
     * small read, which is what the app does on the device through AssetManager. The bytes are the same files.
     */
    class DiskSource(private val root: File) : TafsirSource {
        override fun open(path: String): InputStream = FileInputStream(File(root, path))
    }
    companion object {
        fun assetsRootForTest(): File = File("screen-quran/src/main/assets").takeIf { File(it, "tafsir/tafsir-index.json").isFile }
            ?: File("src/main/assets")
    }

    private fun assetsRoot(): File {
        val cands = listOf("screen-quran/src/main/assets", "src/main/assets", "../screen-quran/src/main/assets")
        return cands.map(::File).firstOrNull { File(it, "tafsir/tafsir-index.json").isFile }
            ?: error("asset directory not found from " + File(".").absolutePath)
    }
    private val index by lazy { TafsirIndex(DiskSource(assetsRoot())) }
    private val data by lazy { QuranEntry.loadData(ctx) }

    @Test fun aKnownVerseReturnsItsKnownTafsir() {
        val v0 = index.verse(1, 1); assertNotNull("1:1 missing", v0); val v = v0!!
        assertEquals(1, v.surah); assertEquals(1, v.ayah)
        assertTrue("ayah text: ${v.ayahText.take(20)}", v.ayahText.startsWith("بِسۡمِ"))
        assertTrue("tafsir starts: ${v.tafsirText.take(20)}", v.tafsirText.startsWith("١ - ﴿"))
        // the verse is quoted inside the tafsir in the ornate pair the data uses, and the quote is the verse itself
        assertTrue("the ayah is quoted in ﴿﴾", v.tafsirText.contains("﴿" + v.ayahText + "﴾"))
    }

    @Test fun anUnknownVerseReturnsNothingNotTheNearestMatch() {
        assertNull("الفاتحة has 7 ayahs", index.verse(1, 8))
        assertNull("البقرة has 286 ayahs", index.verse(2, 287))
        assertNull("no surah 0", index.verse(0, 1))
        assertNull("no surah 115", index.verse(115, 1))
        assertNull("الإخلاص has 4 ayahs", index.verse(112, 5))
    }

    @Test fun theIndexCoversEveryAyahOfTheQuran() {
        assertEquals(6236, index.count)
    }

    /** Every offset in the index opens a record that says it is that surah and that ayah. */
    @Test fun everySampledOffsetOpensItsOwnRecord() {
        var opened = 0
        for (s in 1..114) {
            val last = index.lastAyah(s)
            var a = 1
            while (a <= last) {
                val v0 = index.verse(s, a); assertNotNull("$s:$a did not open", v0); val v = v0!!
                assertEquals("$s:$a says surah ${v.surah}", s, v.surah)
                assertEquals("$s:$a says ayah ${v.ayah}", a, v.ayah)
                assertTrue("$s:$a has no text", v.ayahText.isNotEmpty() && v.tafsirText.isNotEmpty())
                opened++
                a += 37
            }
        }
        assertTrue("opened $opened records", opened > 100)
        println("TAFSIR-OPEN sampled=$opened")
    }

    /** Every surah in the asset has its ayah count in the data, and no ayah of a surah runs past that surah's last. */
    @Test fun everySurahInTheAssetHasItsAyahCountAndNoAyahRunsPastItsLast() {
        val uloom = JSONArray(ctx.assets.open("tafsir/surah_uloom_db.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
        val count = HashMap<Int, Int>()
        for (i in 0 until uloom.length()) {
            val o = uloom.getJSONObject(i)
            count[o.getInt("number")] = o.getInt("ayah_count")
        }
        assertEquals("114 surahs in the asset", 114, data.surahs.size)
        for (s in data.surahs) {
            val n0 = count[s.id]; assertNotNull("surah ${s.id} has no ayah count in the data", n0); val n = n0!!
            assertEquals("surah ${s.id} ayah count in the tafsir data", n, index.ayahCount(s.id))
            assertEquals("surah ${s.id} highest ayah", n, index.lastAyah(s.id))
            assertTrue("surah ${s.id} has $n", index.has(s.id, n))
            assertFalse("surah ${s.id} runs past $n", index.has(s.id, n + 1))
        }
        assertEquals("every ayah of the Quran", 6236, count.values.sum())
    }

    @Test fun theAttributionComesFromTheMetaFile() {
        val m = index.meta()
        assertEquals("v1.0", m.version)
        assertEquals("CC BY-ND 4.0", m.license)
        assertTrue(m.creditLine().contains("الجامع الوجيز"))
        assertTrue(m.creditLine().contains("v1.0"))
        assertTrue(m.licenseLine().contains("creativecommons.org/licenses/by-nd/4.0"))
    }
}
