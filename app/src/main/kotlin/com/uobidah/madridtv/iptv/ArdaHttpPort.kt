package com.uobidah.madridtv.iptv

import com.uobidah.madridtv.iptvsubscription.HttpAnswer
import com.uobidah.madridtv.iptvsubscription.HttpPort
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The socket behind [HttpPort]. This is the only place in the app that opens a connection for the IPTV module, and it
 * is always wrapped by the module's GuardedHttpPort, which decides what may be fetched in the clear. The manifest flag
 * is what lets a user-supplied panel host answer at all; the guard is what keeps that from being a blanket permission.
 *
 * A request that never produced an answer returns null - offline, DNS, timeout, TLS refused. A server that answered
 * with an error status is an [HttpAnswer] carrying that status, so the screen can tell "refused" from "unreachable".
 */
class ArdaHttpPort(
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 20_000
) : HttpPort {

    override fun get(url: String, accept: String?, maxBytes: Long): HttpAnswer? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                accept?.let { setRequestProperty("Accept", it) }
                setRequestProperty("User-Agent", "ArdaTV/1.0 (+iptv)")
            }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val (body, truncated) = stream?.let { drain(it, maxBytes) } ?: ("" to false)
            HttpAnswer(status, body, truncated)
        } catch (t: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** Reads up to [maxBytes]; [truncated] says the cap was hit and the tail is missing, not that the body ended. */
    private fun drain(input: InputStream, maxBytes: Long): Pair<String, Boolean> {
        val cap = if (maxBytes <= 0) Long.MAX_VALUE else maxBytes
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        var truncated = false
        input.use { s ->
            while (true) {
                val n = s.read(buf)
                if (n <= 0) break
                val room = cap - total
                if (room <= 0) { truncated = true; break }
                val take = minOf(n.toLong(), room).toInt()
                out.write(buf, 0, take)
                total += take
                if (take < n) { truncated = true; break }
            }
        }
        return out.toByteArray().toString(Charsets.UTF_8) to truncated
    }
}
