package com.uobidah.madridtv.iptvsubscription

/**
 * The one place the unencrypted-http question is answered, because it has to be answered the same way everywhere.
 *
 * A panel on http sends his username and password in the clear on every request, and the streams travel the same way.
 * The launcher cannot allow cleartext per host at runtime, so the app's manifest permits it and this decides when it
 * is acceptable: only for a host he saved himself, and never for a host that was given as https.
 */
object Cleartext {

    fun isHttp(url: String): Boolean = url.trim().startsWith("http://", ignoreCase = true)

    fun isHttps(url: String): Boolean = url.trim().startsWith("https://", ignoreCase = true)

    /** The host of an address, or null when it has none. */
    fun hostOf(url: String): String? = runCatching { java.net.URI(url.trim()).host }.getOrNull()

    /** The line the screen shows before an unencrypted source is saved. Null when the address is encrypted. */
    fun warning(url: String): String? =
        if (isHttp(url)) "الاتصال غير مشفّر: من على نفس الشبكة يمكنه قراءة بيانات الدخول" else null

    /**
     * Whether a background read may use this address. A saved source may be http, because he chose it and was told;
     * anything else must be https, so a mistake in another part of the launcher cannot quietly fetch in the clear.
     */
    fun allowedForRead(url: String, savedHosts: Set<String>): Boolean = when {
        isHttps(url) -> true
        !isHttp(url) -> false
        else -> hostOf(url)?.let { it in savedHosts } == true
    }
}
