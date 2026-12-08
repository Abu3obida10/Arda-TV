package com.uobidah.madridlauncher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Crests and player faces, with a tiny in-memory + disk cache.
 * No image library: the box has 1 GB of RAM and we draw at most a handful of
 * 64-128 px images, so BitmapFactory plus an LruCache is enough.
 */
object RemoteImages {

    private val memory = LruCache<String, Bitmap>(24)
    private val disk: File by lazy { File(AppContextHolder.cacheDir, "images").apply { mkdirs() } }

    fun install(context: Context) {
        AppContextHolder.cacheDir = File(context.cacheDir, "images").apply { mkdirs() }
    }

    /** Tests only: serve a bitmap for a URL without the network. */
    @Volatile
    var override: ((String) -> Bitmap?)? = null

    /** Warm the memory cache so a cached image draws on the first frame. */
    fun prime(url: String, bitmap: Bitmap) {
        memory.put(url, bitmap)
    }

    suspend fun load(url: String): Bitmap? {
        // A cache hit must not wait for a thread hop, or the first frame draws an
        // empty slot and the image only appears a frame later.
        memory.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            override?.invoke(url)?.let { return@withContext it }
            memory.get(url)?.let { return@withContext it }
            val file = File(disk, url.hashCode().toUInt().toString(16) + ".img")
            val cached = if (file.isFile) BitmapFactory.decodeFile(file.absolutePath) else null
            val bmp = cached ?: fetch(url)?.also { b ->
                runCatching {
                    val tmp = File(file.absolutePath + ".tmp")
                    tmp.outputStream().use { out -> b.compress(Bitmap.CompressFormat.PNG, 100, out) }
                    if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
                }
            }
            bmp?.let { memory.put(url, it) }
            bmp
        }
    }

    private fun fetch(url: String): Bitmap? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 8_000
                setRequestProperty("Accept-Encoding", "gzip")
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private object AppContextHolder {
        var cacheDir: File = File("/data/local/tmp")
    }
}
