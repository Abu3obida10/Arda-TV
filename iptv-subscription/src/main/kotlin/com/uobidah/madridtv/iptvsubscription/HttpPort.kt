package com.uobidah.madridtv.iptvsubscription

/** What one GET answered. [truncated] means the body hit the byte cap and the tail is missing, not that it ended. */
data class HttpAnswer(val status: Int, val body: String, val truncated: Boolean = false)

/**
 * The device's network as this module needs it. The app implements it, so the module never opens a socket itself and
 * every test can answer without a server. Returning null means the request never produced an answer (offline, DNS,
 * timeout); a server that answered with an error status returns an [HttpAnswer] with that status.
 */
interface HttpPort {
    fun get(url: String, accept: String?, maxBytes: Long): HttpAnswer?
}
