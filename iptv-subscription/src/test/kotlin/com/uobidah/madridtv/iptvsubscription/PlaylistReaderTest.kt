package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The check that runs before a list is saved: what it says about a good list and about every bad one. */
class PlaylistReaderTest {

    private val list = """
        #EXTM3U
        #PLAYLIST:قنوات أبو حمزة
        #EXTINF:-1 tvg-logo="http://logo/1.png" group-title="رياضة",beIN SPORTS 1 HD
        http://cdn.example.net/live/u/p/101.m3u8
        #EXTINF:-1 group-title="رياضة",بي ان سبورت 2
        http://cdn.example.net/live/u/p/102.m3u8
        #EXTINF:-1 group-title="عربي",MBC Masr
        http://cdn.example.net/live/u/p/103.m3u8
    """.trimIndent()

    private fun reader(vararg routes: Pair<String, HttpAnswer?>) = PlaylistReader(FakeHttp(routes.toList()))
    private fun ok(r: DataResult<PlaylistSummary>) = (r as DataResult.Ok).value
    private fun fail(r: DataResult<*>) = (r as DataResult.Failure).reason

    @Test fun aGoodListIsSummarisedWithItsRealCounts() {
        val s = ok(reader("http://cdn" to page(list)).check("http://cdn.example.net/lists/family.m3u"))
        assertEquals("قنوات أبو حمزة", s.name)
        assertEquals(3, s.channels)
        assertEquals(2, s.groups)
        assertEquals(1, s.withLogo)
        assertEquals(listOf("beIN SPORTS 1 HD", "بي ان سبورت 2", "MBC Masr"), s.sample)
        assertFalse(s.truncated)
        assertEquals("http://cdn.example.net/lists/family.m3u", s.url)
    }

    @Test fun aListWithNoNameFallsBackToTheFileName() {
        val body = "#EXTM3U\n#EXTINF:-1,a\nhttp://cdn/1\n"
        assertEquals("family", ok(reader("http://cdn" to page(body)).check("http://cdn.example.net/lists/family.m3u")).name)
    }

    @Test fun aListWithNoChannelsIsNoDataNotASavedSource() {
        val body = "#EXTM3U\n"
        assertEquals(FailureReason.NO_DATA, fail(reader("http://cdn" to page(body)).check("http://cdn.example.net/a.m3u")))
    }

    @Test fun aWebPageIsNotASource() {
        val body = "<!DOCTYPE html><html><head><title>login</title></head><body>x</body></html>"
        assertEquals(FailureReason.PARSE_ERROR, fail(reader("http://cdn" to page(body)).check("http://cdn.example.net/a.m3u")))
    }

    @Test fun aRefusedAnswerSaysSoWithItsStatus() {
        val r = reader("http://cdn" to HttpAnswer(403, "")).check("http://cdn.example.net/a.m3u")
        assertEquals(FailureReason.HTTP_ERROR, fail(r))
        assertEquals(403, (r as DataResult.Failure).httpStatus)
    }

    @Test fun aMissingAnswerIsOffline() {
        assertEquals(FailureReason.OFFLINE, fail(reader().check("http://cdn.example.net/a.m3u")))
    }

    @Test fun aCutAnswerIsReportedAsTooLargeNotAsAShortList() {
        val r = reader("http://cdn" to HttpAnswer(200, list, truncated = true)).check("http://cdn.example.net/a.m3u")
        assertEquals(FailureReason.PARSE_ERROR, fail(r))
        assertTrue((r as DataResult.Failure).detail.contains("larger"))
    }

    @Test fun anAddressThatIsNotOneNeverReachesTheNetwork() {
        val http = FakeHttp(listOf("http://cdn" to page(list)))
        val r = PlaylistReader(http).check("cdn.example.net/a.m3u")
        assertEquals(FailureReason.PARSE_ERROR, fail(r))
        assertTrue(http.calls.isEmpty())
    }

    @Test fun openingASavedListReturnsEveryChannelInFileOrder() {
        val r = PlaylistReader(FakeHttp(listOf("http://cdn" to page(list)))).channels("http://cdn.example.net/a.m3u")
        val ch = (r as DataResult.Ok).value
        assertEquals(3, ch.size)
        assertEquals("beIN SPORTS 1 HD", ch[0].name)
        assertEquals("رياضة", ch[0].group)
    }

    @Test fun theAddressIsSentWithItsQueryUntouched() {
        val http = FakeHttp(listOf("http://cdn" to page(list)))
        PlaylistReader(http).check("http://cdn.example.net/get.php?username=ahmed&password=123456&type=m3u_plus")
        assertTrue(http.calls.single().contains("password=123456"))
    }
}
