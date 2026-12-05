package com.uobidah.madridtv.browserplayer

import java.util.Locale

enum class StreamKind { HLS, DASH, MP4 }

/** What a page or the user handed over: the stream address and where it came from. */
data class StreamRequest(val url: String, val kind: StreamKind, val pageUrl: String?, val userAgent: String?)

/** Pure URL classification and the rule for what may leave a web view. No Android types. */
object StreamUrl {
    private val SCHEME_ONLY = Regex("^[A-Za-z][A-Za-z0-9+.-]*:(?![0-9])")

    /** HLS, DASH or MP4 by the path (then a few query-wrapped forms). Null when the url says nothing. */
    fun kind(url: String?): StreamKind? {
        if (url.isNullOrBlank()) return null
        val lower = url.trim().lowercase(Locale.ROOT)
        if (!isWebUrl(lower)) return null
        val noFragment = lower.substringBefore('#')
        val path = noFragment.substringBefore('?')
        val query = noFragment.substringAfter('?', "")
        return when {
            path.endsWith(".m3u8") || path.contains(".m3u8/") -> StreamKind.HLS
            path.endsWith(".mpd") || path.contains(".mpd/") -> StreamKind.DASH
            path.endsWith(".mp4") -> StreamKind.MP4
            query.contains(".m3u8") -> StreamKind.HLS
            query.contains(".mpd") -> StreamKind.DASH
            else -> null
        }
    }

    fun isStream(url: String?): Boolean = kind(url) != null

    fun isWebUrl(url: String?): Boolean {
        val l = url?.trim()?.lowercase(Locale.ROOT) ?: return false
        return l.startsWith("http://") || l.startsWith("https://")
    }

    /** Typed text to a loadable address. A bare host gets https. Any other scheme is returned unchanged, then refused. */
    fun normalize(input: String): String {
        val t = input.trim()
        if (t.isEmpty() || isWebUrl(t) || t.contains("://")) return t
        // "javascript:x", "intent:x", "vnd.youtube:x": a scheme with no slashes is still a scheme. "host:8080" is a port.
        if (SCHEME_ONLY.containsMatchIn(t)) return t
        return "https://$t"
    }

    /**
     * The only addresses a pane may open: http and https. intent:, market:, vnd.youtube:, file:, content: and
     * javascript: never leave the view, so no external browser or app can start from here.
     */
    fun allowedToLoad(url: String?): Boolean = isWebUrl(url)
}
