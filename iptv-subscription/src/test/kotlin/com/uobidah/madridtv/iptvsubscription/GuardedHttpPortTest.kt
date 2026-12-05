package com.uobidah.madridtv.iptvsubscription

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The cleartext rule as the network sees it: what may be fetched, what is refused, and that a refusal never reaches
 * the server.
 */
class GuardedHttpPortTest {

    private fun inner() = FakeHttp(
        listOf(
            "http://" to HttpAnswer(200, "plain"),
            "https://" to HttpAnswer(200, "safe")
        )
    )

    @Test fun anEncryptedAddressIsAlwaysRead() {
        val inner = inner()
        val guard = GuardedHttpPort(inner) { emptySet() }
        assertEquals("safe", guard.get("https://anywhere.example/a.m3u", null, 1024)?.body)
        assertEquals(1, inner.calls.size)
    }

    @Test fun anUnencryptedHostHeSavedIsRead() {
        val inner = inner()
        val guard = GuardedHttpPort(inner) { setOf("http://cdn.example.net") }
        assertEquals("plain", guard.get("http://cdn.example.net/lists/a.m3u", null, 1024)?.body)
        assertNull(guard.refused)
    }

    @Test fun anUnencryptedHostHeNeverSavedIsRefusedAndNeverAsked() {
        val inner = inner()
        val guard = GuardedHttpPort(inner) { setOf("http://cdn.example.net") }
        assertNull(guard.get("http://elsewhere.example/a.m3u", null, 1024))
        assertTrue("the server must not be contacted", inner.calls.isEmpty())
        assertEquals("http://elsewhere.example/a.m3u", guard.refused)
    }

    @Test fun theHostHeJustTypedIsReadBecauseHeWasWarnedFirst() {
        val inner = inner()
        val guard = GuardedHttpPort(inner) { emptySet() }
        guard.enter("http://mine.example:8080/get.php?username=u&password=p")
        assertEquals("plain", guard.get("http://mine.example:8080/player_api.php", null, 1024)?.body)
    }

    @Test fun anEncryptedAddressAddsNoPermissionForAnotherHost() {
        val inner = inner()
        val guard = GuardedHttpPort(inner) { emptySet() }
        guard.enter("https://mine.example/a.m3u")
        assertNull(guard.get("http://mine.example/a.m3u", null, 1024))
    }
}
