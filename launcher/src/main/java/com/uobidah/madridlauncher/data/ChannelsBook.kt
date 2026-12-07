package com.uobidah.madridlauncher.data

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Satellite frequency for a channel, read from channels_frequencies.json.
 *
 * The match row carries the channel name only; the frequency and the satellite
 * position live in this file, keyed by channel. Nothing here invents a number:
 * a channel with no entry, or one marked app_only, gets no frequency at all and
 * the row shows the channel alone.
 */
object ChannelsBook {

    private const val FEED = "https://madrid-live.mostafahassan1582000.workers.dev/channels_frequencies.json"

    internal data class Sat(val position: String, val mhz: Int, val polarity: String)

    private var byName: Map<String, List<Sat>> = emptyMap()
    private var loaded = false

    /** One read per process; a failure leaves the book empty and the rows plain. */
    fun loadOnce() {
        if (loaded) return
        loaded = true
        val body = FeedReader.stable(fetch = { fetchText() }, parse = { it })
        if (body == null) {
            loaded = false
            return
        }
        byName = runCatching { parse(body) }.getOrDefault(emptyMap())
    }

    /** e.g. "10810 H · 26.0E", or null when the channel has no known frequency. */
    fun frequencyLabel(channelAr: String?): String? {
        val key = channelAr?.trim().orEmpty()
        if (key.isEmpty()) return null
        val sat = byName[key]?.firstOrNull() ?: return null
        return "${sat.mhz} ${sat.polarity} \u00B7 ${sat.position}"
    }

    internal fun parse(text: String): Map<String, List<Sat>> {
        val root = JSONObject(text)
        val channels = root.optJSONArray("channels") ?: return emptyMap()
        val out = HashMap<String, List<Sat>>(channels.length())
        for (i in 0 until channels.length()) {
            val c = channels.optJSONObject(i) ?: continue
            if (c.optBoolean("app_only", false)) continue
            val name = c.optString("channel_ar").trim()
            if (name.isEmpty()) continue
            val sats = c.optJSONArray("satellites") ?: continue
            val list = ArrayList<Sat>(sats.length())
            for (j in 0 until sats.length()) {
                val s = sats.optJSONObject(j) ?: continue
                val mhz = s.optInt("frequency_mhz", 0)
                val pos = s.optString("position").trim()
                val pol = s.optString("polarity").trim()
                if (mhz <= 0 || pos.isEmpty()) continue
                list.add(Sat(pos, mhz, pol))
            }
            if (list.isNotEmpty()) {
                out[name] = list
                // A channel row can also answer to other spellings; the feed
                // lists them in aliases_ar and rows arrive with any of them.
                val aliases = c.optJSONArray("aliases_ar")
                if (aliases != null) {
                    for (k in 0 until aliases.length()) {
                        val alias = aliases.optString(k).trim()
                        if (alias.isNotEmpty()) out.putIfAbsent(alias, list)
                    }
                }
            }
        }
        return out
    }

    private fun fetchText(): String? = try {
        val conn = (URL(FEED).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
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
