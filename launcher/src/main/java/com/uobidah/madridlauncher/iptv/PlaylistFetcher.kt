package com.uobidah.madridlauncher.iptv

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.zip.GZIPInputStream

/**
 * Gets the playlist bytes, from a URL or from a file the owner picked.
 *
 * Everything here fails fast and says why: a dead provider URL has to end in a
 * named error on the screen, not a spinner that never stops.
 */
object PlaylistFetcher {

    /** Generous for a provider list, small enough to keep a 1 GB box alive. */
    const val MAX_BYTES: Int = 32 * 1024 * 1024

    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 20_000

    /** Some providers refuse the default JVM agent; this one reads as a player. */
    private const val USER_AGENT = "ArdaIPTV/1.0 (Android; libVLC/3.0 compatible)"

    sealed interface Result {
        data class Ok(val text: String, val finalUrl: String) : Result
        /** [message] is the Arabic line for the screen; [detail] the technical half. */
        data class Err(val message: String, val detail: String) : Result
    }

    fun fetch(url: String): Result {
        val trimmed = url.trim()
        val parsed = try {
            URL(trimmed)
        } catch (e: Exception) {
            return Result.Err("الرابط مش صحيح", e.message ?: trimmed)
        }
        if (parsed.protocol !in setOf("http", "https")) {
            return Result.Err("الرابط لازم يبدأ بـ http أو https", parsed.protocol)
        }

        var conn: HttpURLConnection? = null
        return try {
            conn = (parsed.openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "*/*")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val reason = conn.responseMessage?.takeIf { it.isNotBlank() } ?: ""
                return Result.Err("السيرفر رد بكود $code", "$code $reason".trim())
            }
            val gz = conn.contentEncoding?.contains("gzip", ignoreCase = true) == true
            val stream: InputStream = conn.inputStream.let { if (gz) GZIPInputStream(it) else it }
            val text = stream.use { readCapped(it) }
            if (text.isBlank()) return Result.Err("الرد فاضي", "0 bytes from $trimmed")
            Result.Ok(text, conn.url?.toString() ?: trimmed)
        } catch (e: UnknownHostException) {
            Result.Err("مش لاقي السيرفر — اتأكد من الرابط والشبكة", e.message ?: "")
        } catch (e: SocketTimeoutException) {
            Result.Err("السيرفر مش بيرد (مهلة ${READ_TIMEOUT_MS / 1000} ثانية)", e.message ?: "")
        } catch (e: IOException) {
            Result.Err("الاتصال اتقطع قبل ما القائمة توصل", e.message ?: e.javaClass.simpleName)
        } catch (e: Exception) {
            Result.Err("مش عارف أجيب القائمة", e.message ?: e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    /** Reads a picked file. The URI permission is persisted by the caller. */
    fun readFile(context: Context, uri: Uri): Result {
        return try {
            val text = context.contentResolver.openInputStream(uri)?.use { readCapped(it) }
                ?: return Result.Err("مش قادر أفتح الملف", uri.toString())
            if (text.isBlank()) return Result.Err("الملف فاضي", uri.toString())
            Result.Ok(text, uri.toString())
        } catch (e: SecurityException) {
            Result.Err("مفيش صلاحية لقراءة الملف — اختاره تاني", e.message ?: "")
        } catch (e: Exception) {
            Result.Err("مش قادر أقرا الملف", e.message ?: e.javaClass.simpleName)
        }
    }

    /** The name to show for a picked file. */
    fun displayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "ملف قنوات"
    }

    private fun readCapped(stream: InputStream): String {
        val bytes = stream.readBytesCapped(MAX_BYTES)
        return decode(bytes)
    }

    /**
     * Playlists are usually UTF-8, but Windows-made ones are sometimes
     * windows-1256 and would turn every Arabic channel name into noise.
     */
    private fun decode(bytes: ByteArray): String {
        val utf8 = String(bytes, Charsets.UTF_8)
        val replacements = utf8.count { it == '\uFFFD' }
        if (replacements == 0) return utf8
        return runCatching { String(bytes, charset("windows-1256")) }.getOrDefault(utf8)
    }

    private fun InputStream.readBytesCapped(cap: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(minOf(cap, 1 shl 20))
        val buf = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val n = read(buf)
            if (n <= 0) break
            total += n
            if (total > cap) throw IOException("playlist larger than $cap bytes")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
