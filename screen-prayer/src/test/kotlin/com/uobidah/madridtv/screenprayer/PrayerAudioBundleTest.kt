package com.uobidah.madridtv.screenprayer

import com.uobidah.madridtv.dataprayerweather.PrayerAudioCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The adhan has to be in the package before the pre-adhan alert is worth anything: a reminder that fires with no call
 * to prayer after it is a dead control. These tests read the files that ship, so a missing, substituted or truncated
 * recording fails the build instead of playing half an adhan on the TV.
 */
class PrayerAudioBundleTest {
    private fun asset(v: com.uobidah.madridtv.dataprayerweather.PrayerSound) = File("src/main/assets/" + v.asset)

    @Test fun everyCatalogRecordingIsAWholeFileInThePackage() {
        assertTrue("no recording is bundled", PrayerAudioCatalog.voices.isNotEmpty())
        PrayerAudioCatalog.voices.forEach { v ->
            val f = asset(v)
            assertTrue("${v.id}: ${v.asset} is not in the module's assets", f.isFile)
            assertEquals("${v.id}: the bundled file is not the file whose licence was checked", v.bytes, f.length())
            val head = f.inputStream().use { s -> ByteArray(4).also { s.read(it) } }
            assertEquals("${v.id}: not an Ogg stream", "OggS", String(head, Charsets.US_ASCII))
        }
    }

    @Test fun theStoredRecordingIsTheFileThePlayerWouldOpen() {
        PrayerAudioCatalog.voices.forEach { v ->
            assertEquals(v.asset, AdhanAudio.assetPath(v.id))
        }
        assertEquals("an id nothing ships under opens the bundled default, never silence",
            PrayerAudioCatalog.default.asset, AdhanAudio.assetPath("nothing-ships-here"))
        assertEquals(PrayerAudioCatalog.default.asset, AdhanAudio.assetPath(PrayerSettings.DEFAULT.adhanVoice))
    }

    /**
     * The pre-adhan alert ships enabled only because this holds: a recording is bundled, it is whole, and it is the one
     * the default settings select.
     */
    @Test fun thePreAdhanAlertShipsOnlyWithAnAdhanToFollowIt() {
        assertTrue("the reminder is on", PrayerSettings.DEFAULT.leadMinutes != null && PrayerSettings.DEFAULT.leadMinutes!! > 0)
        val bundled = PrayerAudioCatalog.byId(PrayerSettings.DEFAULT.adhanVoice)
        assertTrue("the selected recording is in the package", asset(bundled).isFile)
        assertTrue("the selected recording is whole", asset(bundled).length() == bundled.bytes)
    }
}
