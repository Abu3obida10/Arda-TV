package com.uobidah.madridlauncher.iptv

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.GZIPInputStream

/**
 * Gets the playlist and parses it while it arrives.
 *
 * The stream is read line by line by [M3uParser.parse], so the playlist text is
 * never held in memory: a provider list of any size opens on a 1 GB box as long
 * as the channels themselves fit. There is a hard ceiling far above any real
 * list only to stop a runaway response, not to police normal sizes.
 *
 * Every message this returns is Arabic and meant for the owner's screen. No
 * exception text, no English, no byte counts.
 */
object PlaylistFetcher {

    private const val TAG = "ArdaIptvFetch"

    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 20_000

    /** A runaway guard, not a limit on real playlists. */
    private const val RUNAWAY_BYTES = 1_024L * 1024L * 1024L

    /** How much is sniffed to tell UTF-8 from a Windows Arabic file. */
    private const val SNIFF_BYTES = 64 * 1024

    /** Some providers refuse the default JVM agent; this one reads as a player. */
    private const val USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"

    sealed interface Loaded {
        data class Parsed(val result: ParseResult) : Loaded
        /** Something stopped the list before parsing; [message] is the screen's line. */
        data class Failed(val message: String) : Loaded
    }

    class TooLarge : IOException("runaway stream")

    // ------------------------------------------------------------------- URL

    fun loadUrl(url: String): Loaded {
        val trimmed = url.trim()
        val parsed = try {
            URL(trimmed)
        } catch (e: Exception) {
            return Loaded.Failed("الرابط مش صح — اتأكد إنه كامل")
        }
        if (parsed.protocol !in setOf("http", "https")) {
            return Loaded.Failed("الرابط لازم يبدأ بـ http أو https")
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
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                Log.w(TAG, "playlist http=$code location=$location url=$trimmed")
                return Loaded.Failed(httpMessage(code))
            }
            val gz = conn.contentEncoding?.contains("gzip", ignoreCase = true) == true
            val raw: InputStream = conn.inputStream.let { if (gz) GZIPInputStream(it) else it }
            val result = raw.use { parseStream(it, conn.url?.toString() ?: trimmed) }
            if (result is ParseResult.Failure && result.failure.kind == ParseErrorKind.EMPTY) {
                return Loaded.Failed("الرد فاضي — الرابط مش بيرجّع قائمة")
            }
            Loaded.Parsed(result)
        } catch (e: UnknownHostException) {
            Loaded.Failed("مش لاقي السيرفر — اتأكد من الرابط والشبكة")
        } catch (e: SocketTimeoutException) {
            Loaded.Failed("السيرفر مش بيرد — جرّب تاني بعد شوية")
        } catch (e: TooLarge) {
            Loaded.Failed("الملف أكبر من أي حد معقول — اتأكد إنه قائمة قنوات")
        } catch (e: IOException) {
            Log.e(TAG, "playlist io ${e.javaClass.simpleName}: ${e.message} url=$trimmed")
            Loaded.Failed("الاتصال اتقطع قبل ما القائمة توصل")
        } catch (e: Exception) {
            Log.e(TAG, "playlist failed ${e.javaClass.simpleName}: ${e.message} url=$trimmed")
            Loaded.Failed("مش قادر أجيب القائمة")
        } finally {
            conn?.disconnect()
        }
    }

    private fun httpMessage(code: Int): String = when (code) {
        401, 403 -> "السيرفر رفض الرابط — القائمة دي محتاجة صلاحية من مزودك"
        404 -> "مفيش قائمة على الرابط ده — اتأكد إنه صح"
        in 500..599 -> "السيرفر عليه مشكلة دلوقتي — جرّب تاني بعد شوية"
        else -> "السيرفر رفض الطلب — جرّب تاني بعد شوية"
    }

    // ------------------------------------------------------------------ file

    fun loadFile(context: Context, uri: Uri): Loaded {
        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return Loaded.Failed("مش قادر أفتح الملف — اختاره تاني")
            val result = stream.use { parseStream(it, null) }
            if (result is ParseResult.Failure && result.failure.kind == ParseErrorKind.EMPTY) {
                return Loaded.Failed("الملف فاضي")
            }
            Loaded.Parsed(result)
        } catch (e: SecurityException) {
            Loaded.Failed("مفيش صلاحية لقراءة الملف — اختاره تاني")
        } catch (e: TooLarge) {
            Loaded.Failed("الملف أكبر من أي حد معقول — اتأكد إنه قائمة قنوات")
        } catch (e: Exception) {
            Loaded.Failed("مش قادر أقرأ الملف")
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

    // --------------------------------------------------------------- parsing

    private fun parseStream(stream: InputStream, sourceUrl: String?): ParseResult {
        val guarded = Guarded(stream)
        val buffered = BufferedInputStream(guarded, 64 * 1024)
        val charset = sniffCharset(buffered)
        val reader = BufferedReader(InputStreamReader(buffered, charset), 64 * 1024)
        return M3uParser.parse(reader, sourceUrl)
    }

    /**
     * Playlists are usually UTF-8, but Windows-made ones are sometimes
     * windows-1256 and would turn every Arabic channel name into noise. The
     * first block is sniffed, then pushed back, so the reader still streams.
     */
    private fun sniffCharset(buffered: BufferedInputStream): Charset {
        buffered.mark(SNIFF_BYTES + 1)
        val sniff = ByteArray(SNIFF_BYTES)
        var read = 0
        while (read < sniff.size) {
            val n = buffered.read(sniff, read, sniff.size - read)
            if (n <= 0) break
            read += n
        }
        buffered.reset()
        if (read == 0) return Charsets.UTF_8
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(java.nio.ByteBuffer.wrap(sniff, 0, read))
            Charsets.UTF_8
        } catch (e: Exception) {
            runCatching { charset("windows-1256") }.getOrDefault(Charsets.UTF_8)
        }
    }

    /** Stops a response that never ends, without capping real playlists. */
    private class Guarded(inp: InputStream) : FilterInputStream(inp) {
        private var total = 0L
        override fun read(): Int {
            val b = super.read()
            if (b >= 0 && ++total > RUNAWAY_BYTES) throw TooLarge()
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                total += n
                if (total > RUNAWAY_BYTES) throw TooLarge()
            }
            return n
        }
    }
}
