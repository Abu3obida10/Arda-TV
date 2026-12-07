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

    /** One satellite a channel is carried on, exactly as the feed lists it. */
    internal data class Sat(val satellite: String, val position: String, val mhz: Double, val polarity: String)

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
        val parsed = runCatching { parse(body) }.getOrDefault(emptyMap())
        byName = parsed
        if (parsed.isEmpty()) {
            Diagnostics.failure(Diagnostics.CHANNELS, "parsed 0 channels from " + body.length + " B")
            // A body that parsed to nothing is not a loaded book: leave it open so
            // the next call tries again instead of staying empty for the process.
            loaded = false
        } else {
            Diagnostics.success(
                Diagnostics.CHANNELS,
                version = Diagnostics.versionOf(body, body.length),
                bytes = body.length,
            )
        }
    }

    /**
     * The satellite a label speaks for: 26.0E when the channel carries it, else
     * the first one the feed lists.
     */
    internal fun preferred(list: List<Sat>): Sat? =
        list.firstOrNull { it.position == "26.0E" } ?: list.firstOrNull()

    /** e.g. "10810 H - 26.0E", or null when the channel has no known frequency. */
    fun frequencyLabel(channelAr: String?): String? {
        val key = channelAr?.trim().orEmpty()
        if (key.isEmpty()) return null
        val sat = preferred(byName[key] ?: return null) ?: return null
        val mhz = if (kotlin.math.abs(sat.mhz - sat.mhz.toLong()) < 0.05) sat.mhz.toLong().toString()
        else String.format(java.util.Locale.US, "%.1f", sat.mhz)
        return "$mhz ${sat.polarity} " + MIDDLE_DOT + " ${sat.position}"
    }

    /** "10810 H" for the card's 26E slot; the card prints 26E itself. */
    fun transponderLabel(channelAr: String?): String? {
        val key = channelAr?.trim().orEmpty()
        if (key.isEmpty()) return null
        val sat = preferred(byName[key] ?: return null) ?: return null
        val mhz = if (kotlin.math.abs(sat.mhz - sat.mhz.toLong()) < 0.05) sat.mhz.toLong().toString()
        else String.format(java.util.Locale.US, "%.1f", sat.mhz)
        return if (sat.polarity.isBlank()) mhz else "$mhz ${sat.polarity}"
    }

    /** The position the preferred satellite sits at, e.g. "26.0E"; null when unknown. */
    fun positionLabel(channelAr: String?): String? {
        val key = channelAr?.trim().orEmpty()
        if (key.isEmpty()) return null
        val sat = preferred(byName[key] ?: return null) ?: return null
        return sat.position.trim().takeIf { it.isNotEmpty() }
    }

    /** Every satellite this channel is carried on; null when the feed has no entry. */
    internal fun satellitesFor(channelAr: String?): List<Sat>? {
        val key = channelAr?.trim().orEmpty()
        if (key.isEmpty()) return null
        return byName[key]
    }

    /** True once the file is in memory, so a screen can tell "no entry" from "not read yet". */
    val isLoaded: Boolean get() = loaded && byName.isNotEmpty()

    private const val MIDDLE_DOT = "\u00B7"

    /** Stage the file from disk in a harness run: Robolectric has no network. */
    internal fun setForTest(text: String) {
        byName = runCatching { parse(text) }.getOrDefault(emptyMap())
        loaded = true
    }

    /** Undo [setForTest], so one test's staged book cannot leak into the next. */
    internal fun resetForTest() {
        byName = emptyMap()
        loaded = false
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
            // A channel can publish more than one transponder. The primary line
            // is the one for the default dish, so it goes first in the list and
            // is what the card prints; the others stay behind it.
            val ordered = (0 until sats.length())
                .mapNotNull { sats.optJSONObject(it) }
                .sortedByDescending { it.optBoolean("primary_line", false) }
            val list = ArrayList<Sat>(ordered.size)
            for (s in ordered) {
                // The live feed writes `frequency`; an older copy of the same
                // file wrote `frequency_mhz`. Both shapes are read, so the book
                // does not go empty when the feed changes its key.
                // The tune value is the number a viewer types into a receiver;
                // the registry's exact centre frequency can differ in the last
                // digit. The card shows what he can copy, so tune wins when the
                // feed publishes it.
                val mhz = s.optDouble(
                    "frequency_tune_mhz",
                    s.optDouble("frequency_mhz", s.optDouble("frequency", 0.0)),
                )
                val pos = s.optString("position").trim()
                val pol = s.optString("polarity").trim()
                val sat = s.optString("satellite").trim()
                if (mhz <= 0.0 || pos.isEmpty()) continue
                list.add(Sat(sat, pos, mhz, pol))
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
