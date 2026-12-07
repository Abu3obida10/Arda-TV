package com.uobidah.madridlauncher.data

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant

/**
 * Headlines for the news ticker.
 *
 * One source, as the owner decided: the live route /live_news.json, sport only.
 * Polled every 2 minutes by the home screen.
 *
 * Item shape: { id, channel, channel_title, post_time_utc, text, link,
 * raw_date, section ("sport"|"world"), kind }. Text is single-line plain text;
 * nothing here parses HTML or rewrites a headline.
 *
 * A failed fetch, or an item older than [ITEM_MAX_AGE], yields null and
 * the ticker disappears rather than showing a placeholder sentence or stale text.
 */
object NewsRepository {
    // Sports only, straight from the live route. The repo mirror and the
    // world section are deliberately not read: the owner wants sport only.
    // The root route is the live one; /v1/file/ is a cached copy that can sit
    // tens of minutes behind it, so the ticker reads the root.
    private const val LIVE_URL =
        "https://madrid-live.mostafahassan1582000.workers.dev/news.json"

    private const val MAX_ITEMS = 12
    private val ITEM_MAX_AGE: Duration = Duration.ofHours(24)

    internal data class Feed(val generated: Instant?, val items: List<String>)

    /** One news channel the ticker draws from, as news.json reports it this run. */
    data class Source(val name: String, val handle: String, val items: Int, val ok: Boolean)

    /** The last sources[] the feed published. Empty until a fetch succeeds. */
    @Volatile
    var sources: List<Source> = emptyList()
        private set

    /** True once news.json has been read at all, so settings can tell "none" from "not reported". */
    @Volatile
    var reported: Boolean = false
        private set

    /**
     * suspend and off the main thread: a raw HttpURLConnection on the main
     * dispatcher throws NetworkOnMainThreadException, which the catch below
     * would swallow into null and the strip would read as a quiet day.
     */
    suspend fun fetch(): List<String>? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val feed = FeedReader.stable(fetch = { fetchText(LIVE_URL) }, parse = ::parse)
        if (feed == null) {
            Diagnostics.failure(Diagnostics.NEWS, "fetch failed")
            null
        } else {
            Diagnostics.success(Diagnostics.NEWS, version = "items " + feed.items.size)
            feed.items.takeIf { it.isNotEmpty() }
        }
    }

    private fun fetchText(url: String): String? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            null
        } else {
            val text = BufferedReader(
                InputStreamReader(conn.inputStream, Charsets.UTF_8),
            ).use { it.readText() }
            conn.disconnect()
            text
        }
    } catch (t: Throwable) {
        // A dead fetch must not look like a quiet news day: the reason is kept
        // where the diagnostics screen and file can show it.
        Diagnostics.failure(Diagnostics.NEWS, t.javaClass.simpleName + ": " + (t.message ?: ""))
        null
    }

    /**
     * Current shape of /v1/file/news.json:
     * { schema, block:"news_ticker", updated_at, items:[{ id, title_ar, published_at }] }
     * 40 Arabic sport headlines from 26 Telegram channels, last 24 hours.
     */
    internal fun parse(text: String): Feed? {
        val root = JSONObject(text)
        val generated = (root.optString("updated_at").takeIf { it.isNotBlank() }
            ?: root.optString("generated_utc").takeIf { it.isNotBlank() })
            ?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val items = root.optJSONArray("items") ?: return null
        val cutoff = Instant.now().minus(ITEM_MAX_AGE)
        val lines = ArrayList<String>(MAX_ITEMS)
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val line = (item.optString("title_ar").takeIf { it.isNotBlank() }
                ?: item.optString("text"))
                .replace('\n', ' ').trim()
            if (line.isEmpty()) continue
            val posted = (item.optString("published_at").takeIf { it.isNotBlank() }
                ?: item.optString("post_time_utc").takeIf { it.isNotBlank() })
                ?.let { runCatching { Instant.parse(it) }.getOrNull() }
            if (posted != null && posted.isBefore(cutoff)) continue
            lines.add(line)
            if (lines.size == MAX_ITEMS) break
        }
        // sources[] is the ticker's own account of which channel delivered this
        // run. Absent means the feed has not reported, which settings says in
        // words rather than drawing an empty list.
        val parsedSources = ArrayList<Source>()
        root.optJSONArray("sources")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name_ar").ifBlank { o.optString("name") }
                if (name.isBlank()) continue
                parsedSources.add(
                    Source(
                        name = name,
                        handle = o.optString("handle"),
                        items = o.optInt("items"),
                        ok = o.optBoolean("ok", true),
                    ),
                )
            }
        }
        sources = parsedSources
        reported = true
        return Feed(generated, lines)
    }
}
