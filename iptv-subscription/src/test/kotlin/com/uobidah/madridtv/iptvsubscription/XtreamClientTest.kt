package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.IptvKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The panel client, driven by a fake network: login, and a catalogue that keeps what it could read. */
class XtreamClientTest {

    private val panel = SourceUrl.Panel("http://panel.example.net:8080", null, null)

    private val auth = """{"user_info":{"status":"Active","exp_date":"1767225600","max_connections":"2"}}"""
    private val liveCats = """[{"category_id":"7","category_name":"رياضة"}]"""
    private val live = """[{"stream_id":101,"name":"beIN 1","category_id":"7"}]"""
    private val vodCats = """[{"category_id":"9","category_name":"أفلام"}]"""
    private val vod = """[{"stream_id":77,"name":"فيلم","container_extension":"mkv","category_id":"9"}]"""
    private val seriesCats = """[{"category_id":"3","category_name":"مسلسلات"}]"""
    private val series = """[{"series_id":55,"name":"مسلسل","category_id":"3"}]"""

    private fun full() = FakeHttp(listOf(
        "http://panel.example.net:8080/player_api.php?username=u&password=p&action=get_live_categories" to json(liveCats),
        "http://panel.example.net:8080/player_api.php?username=u&password=p&action=get_live_streams" to json(live),
        "http://panel.example.net:8080/player_api.php?username=u&password=p&action=get_vod_categories" to json(vodCats),
        "http://panel.example.net:8080/player_api.php?username=u&password=p&action=get_vod_streams" to json(vod),
        "http://panel.example.net:8080/player_api.php?username=u&password=p&action=get_series_categories" to json(seriesCats),
        "http://panel.example.net:8080/player_api.php?username=u&password=p&action=get_series" to json(series),
        "http://panel.example.net:8080/player_api.php?username=u&password=p" to json(auth)
    ))

    @Test fun loginReadsTheAccount() {
        val r = XtreamClient(full()).login(panel, "u", "p")
        val a = (r as DataResult.Ok).value
        assertTrue(a.active)
        assertEquals(1767225600000L, a.expDateMs)
    }

    @Test fun aPanelThatDoesNotAnswerIsOffline() {
        val r = XtreamClient(FakeHttp(emptyList())).login(panel, "u", "p")
        assertEquals(FailureReason.OFFLINE, (r as DataResult.Failure).reason)
    }

    @Test fun theCatalogueHasEverySectionWithThePanelsOwnGroupNames() {
        val c = (XtreamClient(full()).catalog(panel, "u", "p") as DataResult.Ok).value
        assertEquals(3, c.channels.size)
        assertTrue(c.complete)
        assertEquals(listOf("رياضة", "أفلام", "مسلسلات"), c.channels.map { it.group })
        assertEquals(IptvKind.LIVE, c.channels[0].kind)
        assertEquals(IptvKind.MOVIE, c.channels[1].kind)
        assertEquals(IptvKind.SERIES, c.channels[2].kind)
        assertEquals("http://panel.example.net:8080/movie/u/p/77.mkv", c.channels[1].streamUrl)
    }

    @Test fun oneBrokenSectionIsNamedAndTheRestIsKept() {
        val http = FakeHttp(listOf(
            "http://panel.example.net:8080/player_api.php?username=u&password=p&action=get_live_categories" to json(liveCats),
            "http://panel.example.net:8080/player_api.php?username=u&password=p&action=get_live_streams" to json(live)
        ))
        val c = (XtreamClient(http).catalog(panel, "u", "p") as DataResult.Ok).value
        assertEquals(1, c.channels.size)
        assertFalse(c.complete)
        assertEquals(listOf("movie", "series"), c.notes.map { it.section })
    }

    @Test fun aPanelThatGivesNothingIsAFailure() {
        val r = XtreamClient(FakeHttp(emptyList())).catalog(panel, "u", "p")
        assertEquals(FailureReason.OFFLINE, (r as DataResult.Failure).reason)
    }

    @Test fun aNonTwoHundredAnswerIsNotRead() {
        val http = FakeHttp(listOf("http://panel.example.net:8080/player_api.php" to HttpAnswer(500, auth)))
        assertEquals(FailureReason.OFFLINE, (XtreamClient(http).login(panel, "u", "p") as DataResult.Failure).reason)
    }
}
