package com.uobidah.madridtv.iptvsubscription

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest

/** A parsed address, or the reason it is not one. Never throws: the screen shows [Bad.why] when it needs to. */
sealed interface UrlResult<out T> {
    data class Ok<out T>(val value: T) : UrlResult<T>
    data class Bad(val why: String) : UrlResult<Nothing>
}

/**
 * Everything this module knows about addresses, with no Android in it.
 *
 * Two shapes matter. A playlist address is one long link the provider sent: it is validated and trimmed but never
 * rewritten, because it is the user's list and it may carry a token in the query. A panel address is an Xtream
 * server, which arrives as a bare host, as player_api.php, or as the full get.php link carrying his login.
 */
object SourceUrl {

    /** Longest address accepted. Anything longer is a paste accident, and a request to it wastes the TV's time. */
    const val MAX_LENGTH = 2048

    private val PANEL_FILES = listOf("player_api.php", "get.php", "panel_api.php", "xmltv.php", "portal.php")
    private val CREDENTIALS = Regex("(?i)[?&](username|password)=")
    private val PLAYABLE = listOf("http://", "https://", "rtmp://", "rtsp://", "udp://")

    /** An Xtream server: the address its API calls are built on, plus the login when the paste carried one. */
    data class Panel(val baseUrl: String, val username: String?, val password: String?)

    fun playlist(input: String): UrlResult<String> {
        val raw = clean(input)
        if (raw.isEmpty()) return UrlResult.Bad("empty")
        if (raw.any { it.isWhitespace() }) return UrlResult.Bad("has spaces")
        if (raw.length > MAX_LENGTH) return UrlResult.Bad("longer than $MAX_LENGTH")
        val scheme = raw.substringBefore("://", "").lowercase()
        if (scheme.isEmpty()) return UrlResult.Bad("no http:// or https://")
        if (scheme != "http" && scheme != "https") return UrlResult.Bad("scheme $scheme")
        val uri = try { URI(raw) } catch (e: Exception) { return UrlResult.Bad("not a valid address") }
        val host = uri.host ?: return UrlResult.Bad("no host")
        if (host.isEmpty()) return UrlResult.Bad("no host")
        if (!host.contains('.') && !host.contains(':') && !host.equals("localhost", true)) return UrlResult.Bad("host looks incomplete")
        // A fragment never reaches the server, so dropping it cannot change which list is loaded.
        val kept = if (uri.rawFragment != null) raw.substringBefore('#') else raw
        return UrlResult.Ok(kept)
    }

    fun panel(input: String): UrlResult<Panel> {
        val raw = clean(input)
        if (raw.isEmpty() || raw.any { it.isWhitespace() }) return UrlResult.Bad("empty or has spaces")
        val withScheme = if (raw.contains("://")) raw else "http://$raw"
        val uri = try { URI(withScheme) } catch (e: Exception) { return UrlResult.Bad("not a valid address") }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return UrlResult.Bad("scheme must be http or https")
        val host = uri.host ?: return UrlResult.Bad("no host")
        if (host.isEmpty()) return UrlResult.Bad("no host")
        if (!host.contains('.') && !host.contains(':') && !host.equals("localhost", true)) return UrlResult.Bad("host looks incomplete")
        var path = uri.rawPath ?: ""
        val lower = path.lowercase()
        for (f in PANEL_FILES) {
            val at = lower.indexOf("/$f")
            if (at >= 0) { path = path.substring(0, at); break }
        }
        path = path.trimEnd('/')
        val base = buildString {
            append(scheme).append("://").append(host)
            if (uri.port > 0) append(':').append(uri.port)
            append(path)
        }
        var user: String? = null
        var pass: String? = null
        uri.rawQuery?.split('&')?.forEach { kv ->
            val at = kv.indexOf('=')
            if (at > 0) {
                val k = kv.substring(0, at).lowercase()
                val v = try { URLDecoder.decode(kv.substring(at + 1), "UTF-8") } catch (e: Exception) { kv.substring(at + 1) }
                if (k == "username" && v.isNotEmpty()) user = v
                if (k == "password" && v.isNotEmpty()) pass = v
            }
        }
        return UrlResult.Ok(Panel(base, user, pass))
    }

    /** True when the address carries an Xtream login in its query, so the panel can be read as well as the list. */
    fun hasCredentials(url: String): Boolean = CREDENTIALS.containsMatchIn(url)

    /** A panel address with no file in its path: an Xtream server, never a playlist. */
    fun isBarePanel(url: String): Boolean =
        runCatching { URI(url).path.orEmpty().trim('/') }.getOrDefault("").isEmpty()

    /** What to call a source on screen: the file's own name, else the host. Never an invented label. */
    fun label(url: String): String {
        val path = try { URI(url).path.orEmpty() } catch (e: Exception) { "" }
        val file = path.substringAfterLast('/', "").substringBeforeLast('.')
        if (file.isNotEmpty() && !file.equals("get", true) && !file.equals("index", true)) return file
        return try { URI(url).host ?: url } catch (e: Exception) { url }
    }

    /** Stable id of a source: "m3u-" plus 8 hex of its SHA-256, so the same link added twice replaces itself. */
    fun idOf(url: String): String {
        val h = MessageDigest.getInstance("SHA-256").digest(url.trim().toByteArray(Charsets.UTF_8))
        return "m3u-" + h.take(4).joinToString("") { "%02x".format(it) }
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** One API call on the panel. The login goes in the query because that is the only place Xtream reads it. */
    fun api(panel: Panel, username: String, password: String, action: String? = null, extra: String = ""): String =
        panel.baseUrl + "/player_api.php?username=" + enc(username) + "&password=" + enc(password) +
            (if (action != null) "&action=$action" else "") + extra

    fun xmltv(panel: Panel, username: String, password: String): String =
        panel.baseUrl + "/xmltv.php?username=" + enc(username) + "&password=" + enc(password)

    /** A playable address on the panel: live, movie or series, in the container the entry names. */
    fun stream(panel: Panel, username: String, password: String, folder: String, streamId: String, ext: String): String =
        panel.baseUrl + "/" + folder + "/" + enc(username) + "/" + enc(password) + "/" + enc(streamId) + "." + ext

    fun isPlayable(url: String): Boolean = PLAYABLE.any { url.startsWith(it, true) }

    private fun clean(input: String): String = input.trim().trim('"', '\'', '<', '>').trim()
}
