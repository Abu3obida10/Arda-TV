package com.uobidah.madridtv.iptvsubscription

/**
 * One pasted text, four shapes. The screen has a single box for "paste what the provider sent you", and this decides
 * what arrived, so the user never has to know the difference between an Xtream login and an M3U link:
 *
 * - a link that carries a username and password (get.php, player_api.php) is an Xtream login;
 * - a bare host or host:port is an Xtream server whose login is still to come;
 * - any other http(s) address is a playlist;
 * - anything else is unknown, with the reason in words.
 */
sealed interface Detected {
    data class Xtream(val host: String, val user: String?, val pass: String?) : Detected
    data class Playlist(val url: String) : Detected
    data class Unknown(val why: String) : Detected
}

object SourceDetect {

    fun of(text: String): Detected {
        val t = text.trim().trim('"', '\'', '<', '>').trim()
        if (t.isEmpty()) return Detected.Unknown("empty")
        val address = t.startsWith("http://", true) || t.startsWith("https://", true)
        if (!address) {
            // A bare host: an Xtream server with the credentials still to come.
            return when (val r = SourceUrl.panel(t)) {
                is UrlResult.Ok -> Detected.Xtream(r.value.baseUrl, r.value.username, r.value.password)
                is UrlResult.Bad -> Detected.Unknown(r.why)
            }
        }
        // A panel address with no file in its path is an Xtream server: there is no file to fetch, only the API.
        if (SourceUrl.isBarePanel(t)) {
            return when (val r = SourceUrl.panel(t)) {
                is UrlResult.Ok -> Detected.Xtream(r.value.baseUrl, r.value.username, r.value.password)
                is UrlResult.Bad -> Detected.Unknown(r.why)
            }
        }
        if (SourceUrl.hasCredentials(t)) {
            val parsed = SourceUrl.panel(t)
            if (parsed is UrlResult.Ok && parsed.value.username != null && parsed.value.password != null) {
                return Detected.Xtream(parsed.value.baseUrl, parsed.value.username, parsed.value.password)
            }
        }
        return when (val r = SourceUrl.playlist(t)) {
            is UrlResult.Ok -> Detected.Playlist(r.value)
            is UrlResult.Bad -> Detected.Unknown(r.why)
        }
    }
}
