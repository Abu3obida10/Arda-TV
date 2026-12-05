package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.IptvKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Panel answers as panels send them, including the ones that are wrong on purpose. */
class XtreamApiTest {

    private val auth = """
        {"user_info":{"username":"ahmed","password":"123456","message":"","auth":1,"status":"Active",
        "exp_date":"1767225600","is_trial":"0","active_cons":"1","created_at":"1700000000",
        "max_connections":"2","allowed_output_formats":["m3u8","ts"]},"server_info":{"url":"panel.example.net","port":"8080"}}
    """.trimIndent()

    private fun account(body: String = auth) = (XtreamApi.account(body) as DataResult.Ok).value
    private fun failure(r: DataResult<*>) = (r as DataResult.Failure).reason

    @Test fun theLoginAnswerGivesStatusExpiryAndLimits() {
        val a = account()
        assertEquals("Active", a.status)
        assertTrue(a.active)
        assertEquals(1767225600000L, a.expDateMs)
        assertEquals(2, a.maxConnections)
        assertEquals(1, a.activeConnections)
        assertEquals(false, a.isTrial)
        assertEquals(listOf("m3u8", "ts"), a.formats)
    }

    @Test fun anExpiredAccountIsSaidNotGuessed() {
        val a = account(auth)
        assertTrue(a.expiredAt(1767225600000L + 1))
        assertFalse(a.expiredAt(1767225600000L - 1))
    }

    @Test fun aPanelWithoutAnExpiryHasNoDateRatherThanZero() {
        val a = account("""{"user_info":{"status":"Active","exp_date":null}}""")
        assertNull(a.expDateMs)
        assertFalse(a.expiredAt(Long.MAX_VALUE))
    }

    @Test fun aZeroExpiryMeansUnknownNot1970() {
        val a = account("""{"user_info":{"status":"Active","exp_date":"0"}}""")
        assertNull(a.expDateMs)
    }

    @Test fun aRefusedLoginIsDataNotAFailure() {
        val a = account("""{"user_info":{"auth":0,"status":"Disabled"}}""")
        assertFalse(a.active)
        assertEquals("Disabled", a.status)
    }

    @Test fun anAnswerWithoutUserInfoIsAParseFailure() {
        assertEquals(FailureReason.PARSE_ERROR, failure(XtreamApi.account("""{"server_info":{}}""")))
        assertEquals(FailureReason.PARSE_ERROR, failure(XtreamApi.account("<html>login</html>")))
    }

    @Test fun categoriesReadWithTheirIds() {
        val r = XtreamApi.categories("""[{"category_id":"7","category_name":"رياضة","parent_id":0},{"category_id":"8","category_name":"عربي"}]""")
        val list = (r as DataResult.Ok).value
        assertEquals(listOf("7", "8"), list.map { it.id })
        assertEquals(listOf("رياضة", "عربي"), list.map { it.name })
    }

    @Test fun aCategoryWithNoNameIsDroppedNotInvented() {
        val r = XtreamApi.categories("""[{"category_id":"7"},{"category_id":"8","category_name":"عام"}]""")
        assertEquals(listOf("8"), (r as DataResult.Ok).value.map { it.id })
    }

    @Test fun categoriesThatAreNotAListAreAParseFailure() {
        assertEquals(FailureReason.PARSE_ERROR, failure(XtreamApi.categories("""{"category_id":"7"}""")))
    }

    @Test fun liveStreamsReadAndKeepTheirCategory() {
        val r = XtreamApi.liveStreams("""[{"num":1,"name":"beIN SPORTS 1 HD","stream_type":"live","stream_id":101,"stream_icon":"http://logo/1.png","epg_channel_id":"bein1.qa","category_id":"7"}]""")
        val e = (r as DataResult.Ok).value.single()
        assertEquals("101", e.streamId)
        assertEquals("beIN SPORTS 1 HD", e.name)
        assertEquals("7", e.categoryId)
        assertEquals("http://logo/1.png", e.logoUrl)
        assertEquals(IptvKind.LIVE, e.kind)
    }

    @Test fun aNonHttpLogoIsNotALogo() {
        val r = XtreamApi.liveStreams("""[{"stream_id":1,"name":"a","stream_icon":"logo.png"}]""")
        assertNull((r as DataResult.Ok).value.single().logoUrl)
    }

    @Test fun anEntryWithoutIdOrNameIsSkipped() {
        val r = XtreamApi.liveStreams("""[{"name":"بلا معرف"},{"stream_id":2},{"stream_id":3,"name":"لها"}]""")
        assertEquals(listOf("3"), (r as DataResult.Ok).value.map { it.streamId })
    }

    @Test fun moviesKeepTheirContainerExtension() {
        val r = XtreamApi.movies("""[{"stream_id":77,"name":"فيلم","container_extension":"mkv","category_id":"9"}]""")
        val e = (r as DataResult.Ok).value.single()
        assertEquals("mkv", e.extension)
        assertEquals(IptvKind.MOVIE, e.kind)
    }

    @Test fun seriesReadTheirOwnIdField() {
        val r = XtreamApi.series("""[{"series_id":55,"name":"مسلسل","cover":"http://logo/s.png","category_id":"3"}]""")
        val e = (r as DataResult.Ok).value.single()
        assertEquals("55", e.streamId)
        assertEquals(IptvKind.SERIES, e.kind)
    }

    @Test fun aPanelEntryBecomesAPlayableChannelOnThePanel() {
        val panel = SourceUrl.Panel("http://panel.example.net:8080", null, null)
        val entries = listOf(
            XtreamEntry("101", "beIN 1", "7", null, null, null, IptvKind.LIVE),
            XtreamEntry("77", "فيلم", "9", null, null, "mkv", IptvKind.MOVIE)
        )
        val ch = XtreamApi.toChannels(entries, panel, "u", "p", groupOf = { id -> if (id == "7") "رياضة" else null })
        assertEquals("http://panel.example.net:8080/live/u/p/101.m3u8", ch[0].streamUrl)
        assertEquals("رياضة", ch[0].group)
        assertEquals("http://panel.example.net:8080/movie/u/p/77.mkv", ch[1].streamUrl)
        assertNull(ch[1].group)
    }

    @Test fun thePanelsOwnDirectSourceWinsWhenItPrintsOne() {
        val panel = SourceUrl.Panel("http://panel.example.net", null, null)
        val e = XtreamEntry("1", "a", null, null, "http://cdn.example.net/x.m3u8", null, IptvKind.LIVE)
        assertEquals("http://cdn.example.net/x.m3u8", XtreamApi.toChannels(listOf(e), panel, "u", "p").single().streamUrl)
    }
}
