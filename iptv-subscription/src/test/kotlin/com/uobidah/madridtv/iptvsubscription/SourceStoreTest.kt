package com.uobidah.madridtv.iptvsubscription

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a saved source keeps, and what it must never keep. */
class SourceStoreTest {

    private val host = FakeHost(FakeHttp(emptyList()))
    private val store = SourceStore(host.store, host.secrets)

    @Test fun aPlaylistSourceIsSavedWithItsRealCount() {
        val r = store.savePlaylist("http://cdn.example.net/a.m3u", "قنوات أبو حمزة", 12, 1000L)
        assertEquals("قنوات أبو حمزة", r.label)
        assertEquals(SourceKind.PLAYLIST, r.kind)
        assertEquals(12, r.channels)
        assertEquals(1000L, r.lastCheckedMs)
        assertEquals(1, store.list().size)
    }

    @Test fun theSameAddressTwiceReplacesItself() {
        store.savePlaylist("http://cdn.example.net/a.m3u", "قنوات", 12, 1000L)
        store.savePlaylist("http://cdn.example.net/a.m3u", "قنوات", 13, 2000L)
        assertEquals(1, store.list().size)
        assertEquals(13, store.list().single().channels)
    }

    @Test fun anXtreamSourceKeepsItsLoginAndThePasswordIsNeverInTheClear() {
        val panel = SourceUrl.Panel("http://panel.example.net:8080", null, null)
        val r = store.saveXtream(panel, "ahmed", "sup3rsecret", "panel.example.net:8080", 40, 1000L)
        assertEquals(SourceKind.XTREAM, r.kind)
        assertEquals(40, r.channels)
        val login = store.login(r.id)
        assertEquals("ahmed", login?.username)
        assertEquals("sup3rsecret", login?.password)
        val dump = host.storage.values.joinToString("|")
        assertFalse("the password must not be stored in the clear", dump.contains("sup3rsecret"))
        assertTrue(dump.contains("sealed:"))
    }

    @Test fun aSourceWhoseBlobCannotBeOpenedHasNoLoginRatherThanAWrongOne() {
        val panel = SourceUrl.Panel("http://panel.example.net", null, null)
        val r = store.saveXtream(panel, "u", "p", "label", 1, 1L)
        host.storage["src_" + r.id + "_pass"] = "written-by-another-key"
        assertNull(store.login(r.id))
    }

    @Test fun anUncountedSourceSaysUnknownRatherThanZero() {
        val r = store.savePlaylist("http://cdn.example.net/b.m3u", "b", null, 5L)
        assertNull(r.channels)
        assertTrue(Text.sourceRow(r).contains(Text.UNKNOWN))
    }

    @Test fun removingASourceRemovesItsLoginToo() {
        val panel = SourceUrl.Panel("http://panel.example.net", null, null)
        val r = store.saveXtream(panel, "u", "p", "label", 1, 1L)
        store.remove(r.id)
        assertTrue(store.list().isEmpty())
        assertNull(store.login(r.id))
    }

    @Test fun anEmptyStoreListsNothing() {
        assertTrue(store.list().isEmpty())
    }
}
