package com.uobidah.madridlauncher.data

import android.content.Context
import java.io.File
import java.time.Duration
import java.time.Instant

/**
 * The app's offline floor.
 *
 * His rule, after his TV lost its connection and the cards went empty: the app
 * keeps a week back and a week forward on disk, serves it when a fetch fails, and
 * says how old it is instead of pretending to be live. Nothing disappears because
 * a request failed.
 *
 * A cached entry is the raw text that came off the wire plus the instant it landed,
 * so a reader parses the same shape whether the bytes are fresh or a day old, and
 * the age is a fact the screen can print rather than a guess.
 */
object FeedCache {

    private var dir: File? = null

    /** Called once at start-up with the app context; every other call is a no-op until then. */
    fun install(context: Context) {
        val root = File(context.filesDir, "feeds")
        root.mkdirs()
        dir = root
    }

    data class Entry(val text: String, val savedAt: Instant) {
        fun ageSeconds(now: Instant = Instant.now()): Long =
            Duration.between(savedAt, now).seconds.coerceAtLeast(0)
    }

    private fun bodyFile(name: String): File? = dir?.let { File(it, "$name.json") }
    private fun stampFile(name: String): File? = dir?.let { File(it, "$name.stamp") }

    /** The stored payload for [name], or null when nothing was ever stored. */
    fun read(name: String): Entry? {
        val body = bodyFile(name)?.takeIf { it.isFile } ?: return null
        val stamp = stampFile(name)?.takeIf { it.isFile }
            ?.readText()?.trim()?.let { runCatching { Instant.parse(it) }.getOrNull() }
            ?: body.lastModified().let { Instant.ofEpochMilli(it) }
        return runCatching { Entry(body.readText(), stamp) }.getOrNull()
    }

    /** Store [text] as the newest good payload for [name]. */
    fun write(name: String, text: String, at: Instant = Instant.now()) {
        val body = bodyFile(name) ?: return
        val tmp = File(body.parentFile, "${body.name}.tmp")
        runCatching {
            tmp.writeText(text)
            if (!tmp.renameTo(body)) {
                body.delete()
                tmp.renameTo(body)
            }
            stampFile(name)?.writeText(at.toString())
        }
    }

    /** How old the stored payload is, in seconds, or null when there is none. */
    fun ageSeconds(name: String): Long? = read(name)?.ageSeconds()

    /** What the sources screen and the diagnostics screen read. */
    fun summary(): List<Triple<String, Long, Long>> =
        (dir?.listFiles()?.filter { it.name.endsWith(".json") } ?: emptyList()).mapNotNull { file ->
            val name = file.name.removeSuffix(".json")
            val entry = read(name) ?: return@mapNotNull null
            Triple(name, entry.savedAt.epochSecond, entry.ageSeconds())
        }.sortedBy { it.first }
}
