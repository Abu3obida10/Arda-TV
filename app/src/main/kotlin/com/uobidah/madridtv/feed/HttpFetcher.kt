package com.uobidah.madridtv.feed

import com.uobidah.madridtv.datafeed.Fetched
import com.uobidah.madridtv.datafeed.RawFetcher
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * The published files over HTTP. The data modules never touch the network themselves: they take this one method.
 * A non-2xx answer keeps its status so a 404 stays "does not exist" and a 429 stays "back off", and a dead network is
 * [Fetched.Offline] so the repository can serve its last good copy and label it old.
 */
class HttpFetcher(private val connectMs: Int = 6000, private val readMs: Int = 8000) : RawFetcher {

    override fun get(url: String): Fetched {
        var c: HttpURLConnection? = null
        return try {
            c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectMs
                readTimeout = readMs
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json, text/plain, */*")
                setRequestProperty("User-Agent", "ArdaTV/3")
            }
            val code = c.responseCode
            if (code in 200..299) {
                val text = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                Fetched.Body(text)
            } else {
                Fetched.HttpStatus(code)
            }
        } catch (e: IOException) {
            Fetched.Offline
        } catch (e: Exception) {
            Fetched.Offline
        } finally {
            try { c?.disconnect() } catch (ignored: Exception) { }
        }
    }
}
