package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.FailureReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The screen's logic, driven the way the remote drives it: paste, check, save. */
class SubscriptionControllerTest {

    private val list = """
        #EXTM3U
        #PLAYLIST:قنوات أبو حمزة
        #EXTINF:-1 group-title="رياضة",beIN SPORTS 1 HD
        http://cdn.example.net/live/u/p/101.m3u8
        #EXTINF:-1 group-title="عربي",MBC Masr
        http://cdn.example.net/live/u/p/102.m3u8
    """.trimIndent()

    private val auth = """{"user_info":{"status":"Active","exp_date":"1767225600","max_connections":"2"}}"""
    private val cats = """[{"category_id":"7","category_name":"رياضة"}]"""
    private val live = """[{"stream_id":101,"name":"beIN 1","category_id":"7"}]"""

    private fun host(vararg routes: Pair<String, HttpAnswer?>) = FakeHost(FakeHttp(routes.toList()))

    private fun controller(h: FakeHost, stages: MutableList<Stage>): SubscriptionController {
        val store = SourceStore(h.store, h.secrets)
        return SubscriptionController(h, store, PlaylistReader(h.http), XtreamClient(h.http)) { stages += it }
    }

    @Test fun aPlaylistPasteChecksAndIsReadyToSave() {
        val h = host("http://cdn" to page(list))
        val stages = ArrayList<Stage>()
        val c = controller(h, stages)
        c.paste("http://cdn.example.net/lists/family.m3u")
        val ready = stages.filterIsInstance<Stage.PlaylistReady>().single()
        assertEquals(2, ready.summary.channels)
        assertEquals("قنوات أبو حمزة", ready.summary.name)
        assertTrue(stages.contains(Stage.Checking))
    }

    @Test fun savingStoresExactlyWhatWasChecked() {
        val h = host("http://cdn" to page(list))
        val c = controller(h, ArrayList())
        c.paste("http://cdn.example.net/lists/family.m3u")
        c.save()
        val saved = c.sources().single()
        assertEquals(2, saved.channels)
        assertEquals("قنوات أبو حمزة", saved.label)
    }

    @Test fun savingWithNothingCheckedStoresNothing() {
        val h = host()
        val stages = ArrayList<Stage>()
        val c = controller(h, stages)
        c.save()
        assertTrue(c.sources().isEmpty())
        assertEquals(FailureReason.NO_DATA, (stages.last() as Stage.Failed).reason)
    }

    @Test fun aDeadLinkEndsInAFailureAndStoresNothing() {
        val h = host("http://cdn" to HttpAnswer(404, ""))
        val stages = ArrayList<Stage>()
        val c = controller(h, stages)
        c.paste("http://cdn.example.net/a.m3u")
        assertEquals(FailureReason.HTTP_ERROR, (stages.last() as Stage.Failed).reason)
        assertTrue(c.sources().isEmpty())
    }

    @Test fun textThatIsNotAnAddressFailsBeforeTheNetwork() {
        val http = FakeHttp(listOf("http://cdn" to page(list)))
        val h = FakeHost(http)
        val stages = ArrayList<Stage>()
        val c = controller(h, stages)
        c.paste("مرحبا")
        assertEquals(FailureReason.PARSE_ERROR, (stages.last() as Stage.Failed).reason)
        assertTrue(http.calls.isEmpty())
    }

    @Test fun aPanelLoginWithCredentialsChecksAndShowsTheAccount() {
        val h = host(
            "http://panel.example.net:8080/player_api.php?username=u&password=p&action=get_live_categories" to json(cats),
            "http://panel.example.net:8080/player_api.php?username=u&password=p&action=get_live_streams" to json(live),
            "http://panel.example.net:8080/player_api.php?username=u&password=p" to json(auth)
        )
        val stages = ArrayList<Stage>()
        val c = controller(h, stages)
        c.paste("http://panel.example.net:8080/get.php?username=u&password=p&type=m3u_plus")
        val ready = stages.filterIsInstance<Stage.PanelReady>().single()
        assertTrue(ready.account.active)
        assertEquals(1, ready.catalog.channels.size)
        c.save()
        val saved = c.sources().single()
        assertEquals(SourceKind.XTREAM, saved.kind)
        assertEquals("u", h.let { SourceStore(it.store, it.secrets).login(saved.id)?.username })
    }

    @Test fun aRefusedLoginIsSaidAsARefusal() {
        val h = host("http://panel.example.net/player_api.php?username=u&password=p" to json("""{"user_info":{"status":"Disabled"}}"""))
        val stages = ArrayList<Stage>()
        val c = controller(h, stages)
        c.paste("http://panel.example.net/player_api.php?username=u&password=p")
        assertEquals(FailureReason.NOT_FOUND, (stages.last() as Stage.Failed).reason)
    }

    @Test fun aBarePanelPasteAsksForTheLoginInsteadOfFailing() {
        val h = host()
        val stages = ArrayList<Stage>()
        val c = controller(h, stages)
        c.paste("panel.example.net:8080")
        val detected = stages.last() as Stage.Understood
        assertTrue(detected.detected is Detected.Xtream)
        assertNull((detected.detected as Detected.Xtream).user)
    }

    @Test fun theFormChecksWithoutAPaste() {
        val h = host(
            "http://panel.example.net/player_api.php?username=u&password=p&action=get_live_categories" to json(cats),
            "http://panel.example.net/player_api.php?username=u&password=p&action=get_live_streams" to json(live),
            "http://panel.example.net/player_api.php?username=u&password=p" to json(auth)
        )
        val stages = ArrayList<Stage>()
        controller(h, stages).checkPanel("panel.example.net", "u", "p")
        assertTrue(stages.filterIsInstance<Stage.PanelReady>().isNotEmpty())
    }

    @Test fun aFormWithoutAPasswordFailsBeforeTheNetwork() {
        val http = FakeHttp(emptyList())
        val stages = ArrayList<Stage>()
        controller(FakeHost(http), stages).checkPanel("panel.example.net", "u", "")
        assertEquals(FailureReason.PARSE_ERROR, (stages.last() as Stage.Failed).reason)
        assertTrue(http.calls.isEmpty())
    }

    @Test fun removingASavedSourceClearsIt() {
        val h = host("http://cdn" to page(list))
        val c = controller(h, ArrayList())
        c.paste("http://cdn.example.net/a.m3u")
        c.save()
        val id = c.sources().single().id
        c.remove(id)
        assertTrue(c.sources().isEmpty())
    }

    @Test fun channelsOfASavedPlaylistAreReadBack() {
        val h = host("http://cdn" to page(list))
        val c = controller(h, ArrayList())
        c.paste("http://cdn.example.net/a.m3u")
        c.save()
        var out: List<com.uobidah.madridtv.contracts.IptvChannel>? = null
        c.channelsOf(c.sources().single().id) { r ->
            out = (r as com.uobidah.madridtv.contracts.DataResult.Ok).value
        }
        assertEquals(2, out?.size)
        assertEquals("beIN SPORTS 1 HD", out?.first()?.name)
    }
}
