package com.uobidah.madridtv.iptvsubscription

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Addresses as providers actually send them, and the ways a paste goes wrong. */
class SourceUrlTest {

    private fun ok(r: UrlResult<String>): String = (r as UrlResult.Ok).value
    private fun why(r: UrlResult<*>): String = (r as UrlResult.Bad).why
    private fun panel(r: UrlResult<SourceUrl.Panel>): SourceUrl.Panel = (r as UrlResult.Ok).value

    @Test fun aPlainPlaylistAddressIsKeptExactly() {
        val u = "http://cdn.example.net/lists/family.m3u"
        assertEquals(u, ok(SourceUrl.playlist(u)))
    }

    @Test fun aPlaylistAddressWithATokenKeepsItsQuery() {
        val u = "https://lists.example.net/get.php?username=ahmed&password=123456&type=m3u_plus&output=ts"
        assertEquals(u, ok(SourceUrl.playlist(u)))
    }

    @Test fun quotesAndAngleBracketsAroundAPasteAreDropped() {
        assertEquals("http://cdn.example.net/a.m3u", ok(SourceUrl.playlist("  \"http://cdn.example.net/a.m3u\"  ")))
        assertEquals("http://cdn.example.net/a.m3u", ok(SourceUrl.playlist("<http://cdn.example.net/a.m3u>")))
    }

    @Test fun aFragmentIsDroppedBecauseItNeverReachesTheServer() {
        assertEquals("http://cdn.example.net/a.m3u", ok(SourceUrl.playlist("http://cdn.example.net/a.m3u#player")))
    }

    @Test fun anAddressWithSpacesIsRejected() {
        assertTrue(why(SourceUrl.playlist("http://cdn.example.net/a b.m3u")).contains("spaces"))
    }

    @Test fun aMissingSchemeIsRejectedForAPlaylist() {
        assertEquals("no http:// or https://", why(SourceUrl.playlist("cdn.example.net/a.m3u")))
    }

    @Test fun aSchemeOtherThanHttpIsRejected() {
        assertTrue(why(SourceUrl.playlist("ftp://cdn.example.net/a.m3u")).startsWith("scheme"))
    }

    @Test fun anOverlongAddressIsRejected() {
        val long = "http://cdn.example.net/" + "a".repeat(SourceUrl.MAX_LENGTH)
        assertTrue(why(SourceUrl.playlist(long)).contains("longer than"))
    }

    @Test fun aBareHostIsAPanelAndGetsAScheme() {
        val p = panel(SourceUrl.panel("panel.example.net:8080"))
        assertEquals("http://panel.example.net:8080", p.baseUrl)
        assertEquals(null, p.username)
    }

    @Test fun aFullPanelLinkYieldsBaseAddressAndLogin() {
        val p = panel(SourceUrl.panel("http://panel.example.net:8080/get.php?username=ahmed&password=123456&type=m3u_plus"))
        assertEquals("http://panel.example.net:8080", p.baseUrl)
        assertEquals("ahmed", p.username)
        assertEquals("123456", p.password)
    }

    @Test fun aPanelLinkWithAPathKeepsThePath() {
        val p = panel(SourceUrl.panel("https://host.example.net/live/player_api.php?username=u&password=p"))
        assertEquals("https://host.example.net/live", p.baseUrl)
    }

    @Test fun anEncodedLoginIsDecoded() {
        val p = panel(SourceUrl.panel("http://h.example.net/get.php?username=ah%40med&password=p%20w"))
        assertEquals("ah@med", p.username)
        assertEquals("p w", p.password)
    }

    @Test fun credentialsInTheQueryAreRecognised() {
        assertTrue(SourceUrl.hasCredentials("http://h.example.net/get.php?username=a&password=b"))
        assertTrue(SourceUrl.hasCredentials("http://h.example.net/player_api.php?USERNAME=a"))
        assertFalse(SourceUrl.hasCredentials("http://h.example.net/lists/family.m3u"))
    }

    @Test fun aBarePanelHasNoFileInItsPath() {
        assertTrue(SourceUrl.isBarePanel("http://h.example.net:8080"))
        assertTrue(SourceUrl.isBarePanel("http://h.example.net:8080/"))
        assertFalse(SourceUrl.isBarePanel("http://h.example.net/lists/family.m3u"))
    }

    @Test fun theLabelIsTheFileName() {
        assertEquals("family", SourceUrl.label("http://cdn.example.net/lists/family.m3u"))
        assertEquals("panel.example.net", SourceUrl.label("http://panel.example.net:8080/get.php?username=a&password=b"))
    }

    @Test fun theIdIsStableAndTheSameLinkTwiceReplacesItself() {
        val a = SourceUrl.idOf("http://cdn.example.net/a.m3u")
        assertEquals(a, SourceUrl.idOf("  http://cdn.example.net/a.m3u  "))
        assertNotEquals(a, SourceUrl.idOf("http://cdn.example.net/b.m3u"))
        assertTrue(a.startsWith("m3u-"))
        assertEquals(12, a.length)
    }

    @Test fun apiCallsCarryTheLoginAndTheAction() {
        val p = SourceUrl.Panel("http://h.example.net:8080", null, null)
        assertEquals(
            "http://h.example.net:8080/player_api.php?username=ahmed&password=123456",
            SourceUrl.api(p, "ahmed", "123456")
        )
        assertEquals(
            "http://h.example.net:8080/player_api.php?username=ahmed&password=123456&action=get_live_streams&category_id=7",
            SourceUrl.api(p, "ahmed", "123456", "get_live_streams", "&category_id=7")
        )
    }

    @Test fun aLoginWithSpacesOrAmpersandsIsEncoded() {
        val p = SourceUrl.Panel("http://h.example.net", null, null)
        val url = SourceUrl.api(p, "ah med", "p&w")
        assertTrue(url.contains("username=ah%20med"))
        assertTrue(url.contains("password=p%26w"))
    }

    @Test fun streamAddressesUseTheRightFolder() {
        val p = SourceUrl.Panel("http://h.example.net:8080", null, null)
        assertEquals("http://h.example.net:8080/live/u/p/101.m3u8", SourceUrl.stream(p, "u", "p", "live", "101", "m3u8"))
        assertEquals("http://h.example.net:8080/movie/u/p/77.mp4", SourceUrl.stream(p, "u", "p", "movie", "77", "mp4"))
    }

    @Test fun playableSchemesAreRecognised() {
        assertTrue(SourceUrl.isPlayable("http://a/b.m3u8"))
        assertTrue(SourceUrl.isPlayable("rtmp://a/b"))
        assertFalse(SourceUrl.isPlayable("#EXTINF:-1,name"))
        assertFalse(SourceUrl.isPlayable("not a url"))
    }
}
