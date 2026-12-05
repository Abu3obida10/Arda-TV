package com.uobidah.madridtv.iptvsubscription

/**
 * The rule in [Cleartext] applied to this module's own traffic, so the rule is enforced by code instead of remembered.
 *
 * Two unencrypted addresses may travel: a host he already saved, and the host he just typed, because the screen showed
 * him the warning before the check ran. Everything else is refused before a socket is touched. [refused] keeps the last
 * address that was turned away, so a log line or the screen can name it instead of pretending the server was silent.
 *
 * The app still owns the socket: this wraps the host's [HttpPort] rather than opening one. [IptvSubscription.create]
 * wraps it for the module's own reads; an app that reaches the network itself gets the same behaviour by wrapping its
 * port the same way.
 */
class GuardedHttpPort(private val inner: HttpPort, private val savedHosts: () -> Set<String>) : HttpPort {

    private val entered = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** The last address that was refused, or null when nothing was. */
    @Volatile
    var refused: String? = null
        private set

    /**
     * Records an address he typed, so its host may be read in the clear for this session. Safe to call for any paste:
     * an encrypted address adds nothing to allow.
     */
    fun enter(address: String) {
        if (!Cleartext.isHttp(address)) return
        Cleartext.hostOf(address)?.let { entered += it.lowercase() }
    }

    /** Whether this address may be fetched at all. */
    fun allows(url: String): Boolean {
        val saved = savedHosts().mapNotNull { Cleartext.hostOf(it) ?: it.trim().ifBlank { null } }.map { it.lowercase() }
        return Cleartext.allowedForRead(url, saved.toSet() + entered)
    }

    override fun get(url: String, accept: String?, maxBytes: Long): HttpAnswer? {
        if (!allows(url)) {
            refused = url
            return null
        }
        return inner.get(url, accept, maxBytes)
    }
}
