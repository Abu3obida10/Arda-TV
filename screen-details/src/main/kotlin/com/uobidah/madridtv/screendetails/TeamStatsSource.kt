package com.uobidah.madridtv.screendetails

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Where the team block gets team_stats.json. The answer arrives on the main thread; null means there is no data for
 * that fixture, and the block is then not drawn at all.
 */
interface TeamStatsSource {
    fun load(matchKey: String?, ysMatchId: String?, onDone: (TeamStatsMatch?) -> Unit)

    object None : TeamStatsSource {
        override fun load(matchKey: String?, ysMatchId: String?, onDone: (TeamStatsMatch?) -> Unit) { onDone(null) }
    }
}

/**
 * The published team_stats.json, read whole and kept in memory.
 *
 * Bounded: connect and read timeouts, a hard byte cap, one request at a time however many screens ask.
 * Cached: the file text is kept for [ttlMs] and parsed per screen; a fetch that fails still serves the last copy while
 * it is younger than [staleMaxMs], so a flaky network does not blank a block that was drawn a minute ago. The text is
 * held rather than the parsed tree: the file is 348 KB, its object graph is many times that, and his TV has 1 GB.
 * Tolerant: any failure ends in a null answer for the callers waiting on it, never in an exception on the caller's thread.
 */
class HttpTeamStatsSource(
    private val url: String = DEFAULT_URL,
    private val connectMs: Int = 4_000,
    private val readMs: Int = 6_000,
    private val maxBytes: Int = 2_000_000,
    private val ttlMs: Long = 10 * 60_000L,
    private val staleMaxMs: Long = 6 * 3_600_000L,
    /** The file's text behind [url]. A test supplies its own, so the cache and the delivery run with no network. */
    private val fetchText: ((String) -> String?)? = null,
    /** The row for one screen out of the parsed file. A test supplies one that throws, to prove the delivery survives it. */
    private val reader: (JSONObject?, String?, String?) -> TeamStatsMatch? = TeamStatsReader::find
) : TeamStatsSource {
    private class Pending(val matchKey: String?, val ysMatchId: String?, val done: (TeamStatsMatch?) -> Unit)

    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "team-stats").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val waiting = ArrayList<Pending>()
    private var body: String? = null
    private var bodyAt = 0L
    private var inflight = false

    override fun load(matchKey: String?, ysMatchId: String?, onDone: (TeamStatsMatch?) -> Unit) {
        val fresh = synchronized(lock) { body?.takeIf { System.currentTimeMillis() - bodyAt <= ttlMs } }
        if (fresh != null) {
            // The cached path runs on the caller's own thread, which is the main one: a reader that throws there is the
            // screen dying over a team block, so it answers null instead.
            onDone(runCatching { reader(parse(fresh), matchKey, ysMatchId) }.getOrNull())
            return
        }
        synchronized(lock) {
            waiting += Pending(matchKey, ysMatchId, onDone)
            if (inflight) return
            inflight = true
        }
        exec.execute { fetch() }
    }

    private fun fetch() {
        val parsed = try { (fetchText ?: ::download)(url) } catch (t: Throwable) { null }
        val now = System.currentTimeMillis()
        val (use, out) = synchronized(lock) {
            if (parsed != null) { body = parsed; bodyAt = now }
            val source = parsed ?: body?.takeIf { now - bodyAt <= staleMaxMs }
            val callers = ArrayList(waiting)
            waiting.clear()
            inflight = false
            source to callers
        }
        if (out.isEmpty()) return
        val root = parse(use)
        main.post {
            for (p in out) {
                // One caller's answer, and one screen drawing it, are each allowed to fail: a reader that throws is a
                // block that does not appear, not the main thread going down with it, and not the callers queued behind
                // it left waiting for an answer that never comes.
                val found = runCatching { reader(root, p.matchKey, p.ysMatchId) }.getOrNull()
                runCatching { p.done(found) }
            }
        }
    }

    /** The file text as a tree, or null when it is not the JSON we expect. Parsed once per delivery, not kept. */
    private fun parse(text: String?): JSONObject? {
        if (text.isNullOrBlank()) return null
        return try { JSONObject(text) } catch (t: Throwable) { null }
    }

    private fun download(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = connectMs
            c.readTimeout = readMs
            c.requestMethod = "GET"
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode != HttpURLConnection.HTTP_OK) return null
            val buf = ByteArray(16 * 1024)
            val out = ByteArrayOutputStream(256 * 1024)
            c.inputStream.use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) return null
                }
            }
            val text = out.toString("UTF-8")
            return text.takeIf { it.isNotBlank() }
        } finally {
            try { c.disconnect() } catch (_: Throwable) { }
        }
    }

    private companion object {
        const val DEFAULT_URL = "https://raw.githubusercontent.com/Abu3obida10/Madrid-Releases/main/team_stats.json"
    }
}
