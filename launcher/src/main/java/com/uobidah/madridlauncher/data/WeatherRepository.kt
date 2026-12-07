package com.uobidah.madridlauncher.data

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Current conditions plus a five-day outlook, all in Cairo time. */
data class WeatherNow(
    val tempC: Int,
    val humidity: Int,
    val windKmh: Int,
    /** Sunrise and sunset as HH:mm, Cairo time, or null when the feed's value is malformed. */
    val sunrise: String?,
    val sunset: String?,
    /** (Arabic weekday label, daily min °C, daily max °C) */
    val days: List<Triple<String, Int, Int>>,
)

/**
 * Open-Meteo (no key, no account) for Saqula, Beni Mazar.
 * Coordinates were supplied by the owner: 28.570406, 30.68793.
 * Everything here is best-effort: any failure returns null and the screen
 * keeps showing the last good values (or the em-dash placeholders).
 */
object WeatherRepository {
    /**
     * The place comes from [PrayerLocation.current], the one place the launcher writes it
     * down: a place that lives in two files is a place that will disagree with itself.
     * `weather_code` and `is_day` are in `current=` because the card's sky drawing needs
     * them: without them the drawing cannot tell rain from clear, or day from night.
     */
    private val url: String
        get() {
            val place = com.uobidah.madridlauncher.feature.prayer.PrayerLocation.current
            val zone = place.zoneId.replace("/", "%2F")
            return "https://api.open-meteo.com/v1/forecast" +
                "?latitude=${place.latitude}&longitude=${place.longitude}" +
                "&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code,is_day" +
                "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset" +
                "&forecast_days=5&timezone=$zone"
        }

    // java.time DayOfWeek: Monday = 1 .. Sunday = 7
    private val weekdays = arrayOf(
        "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد",
    )

    /** True when the values on screen came off disk rather than off the wire. */
    @Volatile
    var staleSeconds: Long? = null
        private set

    /**
     * suspend and off the main thread, for the same reason as NewsRepository.
     * A failed fetch does not return null while a cached payload exists: it returns
     * the last good values and says how old they are.
     */
    suspend fun fetch(): WeatherNow? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            return@withContext cachedOrNull()
        } else {
            val text = BufferedReader(
                InputStreamReader(conn.inputStream, Charsets.UTF_8),
            ).use { it.readText() }
            conn.disconnect()
            FeedCache.write("weather", text)
            staleSeconds = null
            parse(text).also {
                Diagnostics.success(Diagnostics.WEATHER, version = "days " + it.days.size)
            }
        }
        } catch (t: Throwable) {
            Diagnostics.failure(Diagnostics.WEATHER, t.javaClass.simpleName + ": " + (t.message ?: ""))
            cachedOrNull()
        }
    }

    /**
     * The last good payload from disk, with its age kept so the card can say it is
     * old. This is the rule he set: a failed fetch renders the last good values and
     * marks them, it does not vanish.
     */
    internal fun cachedOrNull(): WeatherNow? {
        val entry = FeedCache.read("weather") ?: return null
        return runCatching { parse(entry.text) }.onSuccess {
            staleSeconds = entry.ageSeconds()
            Diagnostics.success(Diagnostics.WEATHER, version = "cache " + entry.ageSeconds() + "s")
        }.getOrNull()
    }

    /** Open-Meteo returns 2026-12-06T06:25; the panel shows 06:25. */
    private fun hhmm(iso: String): String? =
        if (iso.length >= 16 && iso[10] == 'T') iso.substring(11, 16) else null

    private fun parse(text: String): WeatherNow {
        val root = JSONObject(text)
        val cur = root.getJSONObject("current")
        val daily = root.getJSONObject("daily")
        val dates = daily.getJSONArray("time")
        val maxima = daily.getJSONArray("temperature_2m_max")
        val minima = daily.getJSONArray("temperature_2m_min")
        val rises = daily.getJSONArray("sunrise")
        val sets = daily.getJSONArray("sunset")
        val n = minOf(dates.length(), maxima.length(), minima.length())
        val days = (0 until n).map { i ->
            val date = LocalDate.parse(dates.getString(i), DateTimeFormatter.ISO_LOCAL_DATE)
            Triple(
                weekdays[date.dayOfWeek.value - 1],
                Math.round(minima.getDouble(i)).toInt(),
                Math.round(maxima.getDouble(i)).toInt(),
            )
        }
        return WeatherNow(
            tempC = Math.round(cur.getDouble("temperature_2m")).toInt(),
            humidity = cur.getInt("relative_humidity_2m"),
            windKmh = Math.round(cur.getDouble("wind_speed_10m")).toInt(),
            sunrise = hhmm(rises.optString(0)),
            sunset = hhmm(sets.optString(0)),
            days = days,
        )
    }
}
