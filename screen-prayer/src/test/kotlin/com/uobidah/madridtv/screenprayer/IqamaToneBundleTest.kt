package com.uobidah.madridtv.screenprayer

import com.uobidah.madridtv.dataprayerweather.IqamaToneCatalog
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The same gate the adhan has: a tone that is missing, truncated or swapped fails the build, so "the iqama has a
 * sound" is never a claim the package cannot keep.
 */
class IqamaToneBundleTest {
    @Test fun everyToneCarriesItsLicenceAndItsSource() {
        assertTrue("no tone is bundled", IqamaToneCatalog.tones.isNotEmpty())
        IqamaToneCatalog.tones.forEach { t ->
            assertTrue("${t.id}: no licence", t.licence.isNotBlank())
            assertTrue("${t.id}: no licence url", t.licenceUrl.startsWith("https://"))
            assertTrue("${t.id}: no item page", t.sourceUrl.startsWith("https://"))
            assertTrue("${t.id}: no attribution", t.attribution.isNotBlank())
            assertTrue("${t.id}: no note of what was changed", t.editNote.isNotBlank())
            assertTrue("${t.id}: longer than a marker tone", t.seconds in 1.0..5.0)
        }
    }

    @Test fun theBundledToneIsAWholeFileInThePackage() {
        IqamaToneCatalog.tones.forEach { t ->
            val f = File("src/main/assets/" + t.asset)
            assertTrue("${t.id}: ${t.asset} is not in the module's assets", f.isFile)
            assertEquals("${t.id}: the bundled file is not the file whose licence was checked", t.bytes, f.length())
            val head = f.inputStream().use { s -> ByteArray(4).also { s.read(it) } }
            assertEquals("${t.id}: not an Ogg stream", "OggS", String(head, Charsets.US_ASCII))
            assertEquals("${t.id}: the player is not pointed at the bundled file", t.asset, IqamaToneAudio.assetPath(t.id))
        }
        assertEquals(IqamaToneCatalog.default.asset, IqamaToneAudio.assetPath("nothing-ships-here"))
    }
}
