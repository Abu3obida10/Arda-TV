package com.uobidah.madridtv.iptvsubscription

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One box, four shapes: what the user pasted decides what the screen does next. */
class SourceDetectTest {

    @Test fun aPlaylistLinkIsAPlaylist() {
        val d = SourceDetect.of("http://cdn.example.net/lists/family.m3u")
        assertTrue(d is Detected.Playlist)
        assertEquals("http://cdn.example.net/lists/family.m3u", (d as Detected.Playlist).url)
    }

    @Test fun aGetPhpLinkWithLoginIsAnXtreamLogin() {
        val d = SourceDetect.of("http://panel.example.net:8080/get.php?username=ahmed&password=123456&type=m3u_plus")
        assertTrue(d is Detected.Xtream)
        d as Detected.Xtream
        assertEquals("http://panel.example.net:8080", d.host)
        assertEquals("ahmed", d.user)
        assertEquals("123456", d.pass)
    }

    @Test fun aPlayerApiLinkWithLoginIsAnXtreamLogin() {
        val d = SourceDetect.of("http://panel.example.net/player_api.php?username=u&password=p")
        assertTrue(d is Detected.Xtream)
        assertEquals("u", (d as Detected.Xtream).user)
    }

    @Test fun aBareHostIsAnXtreamServerWithTheLoginStillToCome() {
        val d = SourceDetect.of("panel.example.net:8080")
        assertTrue(d is Detected.Xtream)
        d as Detected.Xtream
        assertEquals("http://panel.example.net:8080", d.host)
        assertEquals(null, d.user)
    }

    @Test fun aPanelAddressWithNoPathIsAPanelNotAPlaylist() {
        assertTrue(SourceDetect.of("http://panel.example.net:8080") is Detected.Xtream)
        assertTrue(SourceDetect.of("http://panel.example.net:8080/") is Detected.Xtream)
    }

    @Test fun aGetPhpLinkWithoutLoginIsStillAPlaylist() {
        val d = SourceDetect.of("http://panel.example.net/get.php?type=m3u_plus")
        assertTrue(d is Detected.Playlist)
    }

    @Test fun anEmptyPasteIsUnknownAndSaysSo() {
        val d = SourceDetect.of("   ")
        assertEquals("empty", (d as Detected.Unknown).why)
    }

    @Test fun textThatIsNotAnAddressIsUnknown() {
        assertTrue(SourceDetect.of("مرحبا") is Detected.Unknown)
        assertTrue(SourceDetect.of("1234") is Detected.Unknown)
    }

    @Test fun anAddressWithSpacesIsUnknownWithTheReason() {
        val d = SourceDetect.of("http://panel.example.net/a b.m3u")
        assertTrue((d as Detected.Unknown).why.contains("spaces"))
    }

    @Test fun quotesAroundThePasteDoNotChangeTheShape() {
        assertTrue(SourceDetect.of("\"http://cdn.example.net/a.m3u\"") is Detected.Playlist)
    }
}
