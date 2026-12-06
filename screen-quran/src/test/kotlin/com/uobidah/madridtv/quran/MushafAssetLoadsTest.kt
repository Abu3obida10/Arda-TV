package com.uobidah.madridtv.quran

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The mushaf reader opened `quran/mushaf.json`, a name the module does not carry: the file ships gzipped as
 * `quran/mushaf.json.gz`. Every open threw FileNotFoundException, and the screen drew its own "could not load the text"
 * line instead of the Quran.
 *
 * Written as the thing that would go red: the bundled asset loads through the reader's own path and holds the whole
 * text, 114 surahs and 6236 verses.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class MushafAssetLoadsTest {
    @Test
    fun theBundledMushafLoadsWithEverySurahAndVerse() {
        val view = MushafView(RuntimeEnvironment.getApplication())
        val surahs = view.load()
        assertEquals("the bundled text is not 114 surahs", 114, surahs.size)
        assertEquals("the bundled text is not 6236 verses", 6236, surahs.sumOf { it.ayahs.size })
        assertEquals("the first surah is not al-Fatiha's seven", 7, surahs.first().ayahs.size)
    }
}
