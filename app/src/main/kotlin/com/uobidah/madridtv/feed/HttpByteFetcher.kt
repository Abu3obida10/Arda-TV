package com.uobidah.madridtv.feed

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Where image bytes come from. A test supplies its own so the crest path can be exercised without a network. */
fun interface ByteFetcher {
    fun get(url: String): ByteArray?
}

/**
 * Images over HTTP. Same shape as [HttpFetcher], but for bytes, and bounded: a crest is a small PNG, so an answer
 * larger than [maxBytes] is refused instead of read into the heap of a 1 GB device. Never throws, never returns a
 * partial image: null means no bytes, and the caller draws nothing rather than a broken picture.
 */
class HttpByteFetcher(
    private val connectMs: Int = 4000,
    private val readMs: Int = 6000,
    private val maxBytes: Int = 512 * 1024
) : ByteFetcher {
    override fun get(url: String): ByteArray? {
        var c: HttpURLConnection? = null
        return try {
            c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectMs
                readTimeout = readMs
                instanceFollowRedirects = true
                setRequestProperty("Accept", "image/*")
                setRequestProperty("User-Agent", "ArdaTV/3")
            }
            if (c.responseCode !in 200..299) return null
            c.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val chunk = ByteArray(8 * 1024)
                while (true) {
                    val n = input.read(chunk)
                    if (n <= 0) break
                    if (out.size() + n > maxBytes) return null
                    out.write(chunk, 0, n)
                }
                out.toByteArray()
            }
        } catch (ignored: IOException) {
            null
        } catch (ignored: Exception) {
            null
        } finally {
            try { c?.disconnect() } catch (ignored: Exception) { }
        }
    }
}
