package com.uobidah.madridlauncher.data

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * Small HTTP reader for the owner's Worker endpoints.
 *
 * No new dependency on purpose (1 GB RAM box): HttpURLConnection + gzip +
 * conditional GET. The last good body is cached on disk and written
 * atomically so a power cut cannot leave a half-written cache behind.
 */
class MatchFeed(private val cacheDir: File) {

    data class Response(
        val body: String?,
        val notModified: Boolean,
        val error: String? = null,
        val bytes: Int = 0,
    )

    fun fetch(url: String, name: String, ifNoneMatch: String?): Response {
        val dir = cacheDir.apply { mkdirs() }
        val bodyFile = File(dir, "$name.json")
        val etagFile = File(dir, "$name.etag")
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 10_000
                requestMethod = "GET"
                setRequestProperty("Accept-Encoding", "gzip")
                setRequestProperty("User-Agent", "madrid-launcher/0.1")
                if (!ifNoneMatch.isNullOrBlank()) setRequestProperty("If-None-Match", ifNoneMatch)
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return Response(null, notModified = true)
            }
            if (code !in 200..299) return Response(null, false, "HTTP $code")

            val raw = conn.inputStream
            val stream = if (conn.contentEncoding?.contains("gzip", true) == true) GZIPInputStream(raw) else raw
            val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }

            val tmp = File(dir, "$name.json.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(bodyFile)) {
                bodyFile.delete()
                tmp.renameTo(bodyFile)
            }
            conn.getHeaderField("ETag")?.let { etagFile.writeText(it) }
            return Response(text, false, null, text.length)
        } catch (e: IOException) {
            return Response(null, false, e.message ?: e.javaClass.simpleName)
        } catch (e: RuntimeException) {
            return Response(null, false, e.message ?: e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    fun cached(name: String): String? = File(cacheDir, "$name.json").takeIf { it.isFile }?.readText()

    fun etag(name: String): String? = File(cacheDir, "$name.etag").takeIf { it.isFile }?.readText()?.trim()
}
