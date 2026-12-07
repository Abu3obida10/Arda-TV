package com.uobidah.madridlauncher.feature.prayer

import com.uobidah.madridlauncher.data.FeedCache
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * Reads prayer_times.json from the feed repo, and keeps the last good copy on disk.
 *
 * Same shape as the other feeds in the launcher: raw text in [FeedCache], the file's own
 * `generated_at` decides its age, and a failed fetch leaves the last good copy for
 * [PrayerResolver] to judge. A fetch never returns null while a cached copy exists.
 */
object PrayerFeed {

    const val URL_STR = "https://raw.githubusercontent.com/Abu3obida10/Madrid-Releases/main/prayer_times.json"

    /** FeedCache name; the file on disk is `feeds/prayer_times.json`. */
    const val CACHE_NAME = "prayer_times"

    fun cached(): PrayerFile? = FeedCache.read(CACHE_NAME)?.text?.let { PrayerFile.parse(it) }

    /** Blocking; call off the main thread. Returns the cached copy when the fetch fails. */
    fun fetch(): PrayerFile? {
        val text = runCatching { download() }.getOrNull()
        val parsed = text?.let { PrayerFile.parse(it) }
        if (parsed != null) {
            FeedCache.write(CACHE_NAME, text)
            return parsed
        }
        return cached()
    }

    private fun download(): String {
        val connection = (URL(URL_STR).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("Accept-Encoding", "gzip")
            setRequestProperty("User-Agent", "madrid-launcher/1")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code from $URL_STR")
            val raw = connection.inputStream
            val stream = if (connection.contentEncoding?.contains("gzip") == true) GZIPInputStream(raw) else raw
            stream.use { input ->
                val out = ByteArrayOutputStream()
                input.copyTo(out)
                return out.toByteArray().toString(Charsets.UTF_8)
            }
        } finally {
            connection.disconnect()
        }
    }
}
