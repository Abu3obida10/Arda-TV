package com.uobidah.madridtv.browserplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The menus are pure rows: what the stream carries decides what can be pressed, and nothing else is offered. */
class TrackMenusTest {

    private val arabic = TrackOption("3:0:0", "عربي")
    private val english = TrackOption("3:0:1", "English")

    @Test fun aStreamWithNoSubtitlesSaysSoInsteadOfOfferingThem() {
        val rows = TrackMenus.subtitleRows(emptyList(), null, "بدون ترجمة", "لا ترجمة في هذا البث")
        assertEquals(1, rows.size)
        assertTrue(rows[0].note)
        assertFalse("a note is not a switch", rows[0].pickable)
    }

    @Test fun aStreamWithSubtitlesOffersThemAndAnOffSwitch() {
        val rows = TrackMenus.subtitleRows(listOf(arabic, english), null, "بدون ترجمة", "لا ترجمة في هذا البث")
        assertEquals(3, rows.size)
        assertTrue(rows[0].off)
        assertTrue("nothing selected means off is the chosen state", rows[0].selected)
        assertEquals(listOf("عربي", "English"), rows.drop(1).map { it.label })
        assertTrue(rows.drop(1).all { it.pickable && !it.selected })
    }

    @Test fun theChosenSubtitleIsTheOneMarked() {
        val rows = TrackMenus.subtitleRows(listOf(arabic, english), english.id, "بدون ترجمة", "لا ترجمة")
        assertFalse(rows[0].selected)
        assertTrue(rows[2].selected)
    }

    @Test fun oneAudioTrackIsAFactNotAMenu() {
        assertEquals("nothing to choose is a note", true, TrackMenus.audioRows(emptyList(), null, "صوت واحد فقط")[0].note)
        val rows = TrackMenus.audioRows(listOf(TrackOption("1:0:0", "عربي")), null, "صوت واحد فقط")
        assertEquals(1, rows.size)
        assertTrue(rows[0].pickable)
    }

    @Test fun qualityIsOfferedOnlyWhenTheStreamCarriesMoreThanOne() {
        assertEquals(true, TrackMenus.qualityRows(emptyList(), null, "تلقائي", "جودة واحدة")[0].note)
        assertEquals(true, TrackMenus.qualityRows(listOf(TrackOption("2:0:0", "720p")), null, "تلقائي", "جودة واحدة")[0].note)
        val rows = TrackMenus.qualityRows(listOf(TrackOption("2:0:0", "720p"), TrackOption("2:0:1", "1080p")), "2:0:1", "تلقائي", "جودة واحدة")
        assertEquals(3, rows.size)
        assertTrue(rows[0].off)
        assertTrue(rows[2].selected)
    }
}
