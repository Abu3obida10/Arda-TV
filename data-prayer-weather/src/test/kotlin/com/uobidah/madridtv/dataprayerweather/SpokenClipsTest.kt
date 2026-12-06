package com.uobidah.madridtv.dataprayerweather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpokenClipsTest {
    @Test fun everyPrayerHasItsOwnLineNamingIt() {
        assertEquals("اقتربت صلاة الظهر", SpokenClips.prayerNear.getValue(Prayer.DHUHR).textAr)
        assertEquals("اقتربت صلاة الفجر", SpokenClips.prayerNear.getValue(Prayer.FAJR).textAr)
        assertEquals(5, SpokenClips.prayerNear.size)
    }
    @Test fun fridayDhuhrUsesTheJumuahLineAndNoOtherDayDoes() {
        assertEquals("near_jumuah", SpokenClips.nearFor(Prayer.DHUHR, true).id)
        assertEquals("near_dhuhr", SpokenClips.nearFor(Prayer.DHUHR, false).id)
        assertEquals("near_asr", SpokenClips.nearFor(Prayer.ASR, true).id)
    }
    @Test fun idsAndAssetsAreUniqueAndOneFolder() {
        assertEquals(SpokenClips.all.size, SpokenClips.all.map { it.id }.toSet().size)
        assertTrue(SpokenClips.all.all { it.asset == "clip/${it.id}.ogg" })
        assertEquals(9, SpokenClips.all.size)
    }
    @Test fun aClipNotInTheApkIsAbsentSoTheChimeStaysNeverSilence() {
        val c = SpokenClips.prayerNear.getValue(Prayer.ASR)
        assertNull(SpokenClips.present(c, emptySet()))
        assertEquals(c, SpokenClips.present(c, setOf(c.asset)))
    }
}
