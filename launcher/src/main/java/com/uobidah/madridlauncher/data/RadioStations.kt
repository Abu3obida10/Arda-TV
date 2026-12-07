package com.uobidah.madridlauncher.data

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * The Quran radio stations, from the publisher's own list.
 *
 * mp3quran publishes the stations as JSON with a name and a stream URL each, so
 * the app reads that list instead of opening a web page: the drawer row used to
 * fire a browser intent, which on a TV with no browser does nothing at all.
 */
object RadioStations {

    private const val FEED = "https://mp3quran.net/api/v3/radios?language=ar"

    data class Station(val id: Int, val name: String, val url: String)

    @Volatile
    private var cache: List<Station> = emptyList()

    /** Why the list is empty, in words the screen can print. Never a silent empty. */
    @Volatile
    var lastError: String? = null
        private set

    val stations: List<Station> get() = cache

    /** Staged list for a render; the harness has no network. */
    fun setForTest(list: List<Station>) {
        cache = list
        lastError = null
    }

    fun load(): List<Station> {
        if (cache.isNotEmpty()) return cache
        val body = fetch()
        if (body == null) {
            lastError = "مش قادر أوصل لقائمة الإذاعات"
            return emptyList()
        }
        val parsed = runCatching { parse(body) }.getOrNull()
        if (parsed.isNullOrEmpty()) {
            lastError = "القائمة وصلت لكن مفيش فيها محطات"
            return emptyList()
        }
        cache = parsed
        lastError = null
        return parsed
    }

    internal fun parse(text: String): List<Station> {
        val root = JSONObject(text)
        val arr = root.optJSONArray("radios") ?: return emptyList()
        val out = ArrayList<Station>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url").trim()
            val name = o.optString("name").trim()
            if (url.isEmpty() || name.isEmpty()) continue
            out.add(Station(o.optInt("id", i), name, url))
        }
        return out
    }

    private fun fetch(): String? = try {
        val conn = (URL(FEED).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = true
        }
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            null
        } else {
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                .also { conn.disconnect() }
        }
    } catch (t: Throwable) {
        null
    }
}
