package com.uobidah.madridlauncher.data

import android.content.Context
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * What each feed did last, kept so the owner can see it on screen instead of
 * guessing. Three questions, in his words: when did each feed last succeed,
 * what was the last error, and which version of each file is loaded.
 *
 * Nothing here suppresses data. It records; the screens decide what to draw.
 */
object Diagnostics {

    data class Feed(
        val name: String,
        val lastSuccessAt: Instant? = null,
        val lastError: String? = null,
        val lastErrorAt: Instant? = null,
        val version: String? = null,
        val bytes: Int? = null,
        val successes: Int = 0,
        val failures: Int = 0,
    )

    const val LIVE_TICKS = "live_ticks.json"
    const val MATCH_CENTER = "match_center.json"
    const val MATCH_STATS = "match_stats.json"
    const val TEAM_CRESTS = "team_crests.json"
    const val NEWS = "news.json"
    const val CHANNELS = "channels_frequencies.json"
    const val PLAYER_NAMES = "player_names_ar.json"
    const val WEATHER = "open-meteo (weather)"
    const val UPDATER = "update manifest"

    private val lock = Any()
    private val feeds = LinkedHashMap<String, Feed>()

    /**
     * Set once at launch, so a record reaches diagnostics.json without waiting
     * for a screen to be opened. Debounced: a burst of feed results writes once
     * every few seconds, not once per feed.
     */
    @Volatile private var appContext: Context? = null
    @Volatile private var lastWriteAt: Long = 0L
    /** A write is already booked for the end of the current window. */
    @Volatile private var trailingWriteBooked = false
    private const val WRITE_EVERY_MS = 3_000L
    private val writer: java.util.concurrent.ExecutorService =
        java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "arda-diagnostics-writer").apply { isDaemon = true }
        }

    fun attach(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * Leading edge with a trailing write: a burst writes once at the start and
     * once at the end of the window, so nothing recorded inside the window is
     * dropped. A failure two seconds after launch still reaches the file.
     */
    private fun writeIfDue() {
        val c = appContext ?: return
        val now = System.currentTimeMillis()
        val due = lastWriteAt + WRITE_EVERY_MS
        if (now >= due) {
            lastWriteAt = now
            write(c)
            return
        }
        if (trailingWriteBooked) return
        trailingWriteBooked = true
        val wait = due - now
        runCatching {
            writer.execute {
                runCatching { Thread.sleep(wait) }
                lastWriteAt = System.currentTimeMillis()
                trailingWriteBooked = false
                write(c)
            }
        }.onFailure { trailingWriteBooked = false }
    }

    fun success(name: String, version: String? = null, bytes: Int? = null) {
        synchronized(lock) {
            val f = feeds[name] ?: Feed(name)
            feeds[name] = f.copy(
                lastSuccessAt = Instant.now(),
                version = version ?: f.version,
                bytes = bytes ?: f.bytes,
                successes = f.successes + 1,
            )
        }
        writeIfDue()
    }

    fun failure(name: String, error: String) {
        synchronized(lock) {
            val f = feeds[name] ?: Feed(name)
            feeds[name] = f.copy(
                lastError = error.take(180),
                lastErrorAt = Instant.now(),
                failures = f.failures + 1,
            )
        }
        writeIfDue()
    }

    fun snapshot(): List<Feed> = synchronized(lock) { feeds.values.sortedBy { it.name } }

    /** A version string for a feed body: its own schema when it has one, plus size. */
    fun versionOf(raw: String, bytes: Int): String {
        val schema = runCatching { JSONObject(raw).optString("schema") }.getOrNull()
        return (if (!schema.isNullOrBlank()) schema + " · " else "") + bytes + " B"
    }

    private val stamp: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US).withZone(ZoneId.systemDefault())

    fun clock(i: Instant?): String = i?.let { stamp.format(it) } ?: "—"

    /** The file carries the same clock as the screen: local time with its offset. */
    private fun local(i: Instant?): String? =
        i?.let { java.time.OffsetDateTime.ofInstant(it, ZoneId.systemDefault()).toString() }

    /** Written to app storage after every refresh so it can be read from outside. */
    fun write(context: Context): File? = runCatching {
        val out = JSONArray()
        snapshot().forEach { f ->
            out.put(
                JSONObject()
                    .put("feed", f.name)
                    .put("last_success", local(f.lastSuccessAt) ?: JSONObject.NULL)
                    .put("last_error", f.lastError ?: JSONObject.NULL)
                    .put("last_error_at", local(f.lastErrorAt) ?: JSONObject.NULL)
                    .put("version", f.version ?: JSONObject.NULL)
                    .put("bytes", f.bytes ?: JSONObject.NULL)
                    .put("successes", f.successes)
                    .put("failures", f.failures),
            )
        }
        val root = JSONObject()
            .put("schema", "arda-diagnostics/1")
            .put("written_at", local(Instant.now()))
            .put("app_version_code", Updater.currentVersionCode(context))
            .put("app_version_name", Updater.currentVersionName(context))
            .put("feeds", out)
        val file = File(context.filesDir, "diagnostics.json")
        file.writeText(root.toString(2))
        file
    }.getOrNull()

    /** One logcat line, so a stuck box can be read without the screen. */
    fun logLine(): String = snapshot().joinToString(" | ") { f ->
        f.name + " ok=" + (f.lastSuccessAt?.toString() ?: "never") +
            " v=" + (f.version ?: "-") + " err=" + (f.lastError ?: "-")
    }
}
