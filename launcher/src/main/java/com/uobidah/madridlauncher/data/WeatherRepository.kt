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
    /** (Arabic weekday label, daily max °C) */
    val days: List<Pair<String, Int>>,
)

/**
 * Open-Meteo (no key, no account) for Saqula, Beni Mazar.
 * Coordinates were supplied by the owner: 28.570406, 30.68793.
 * Everything here is best-effort: any failure returns null and the screen
 * keeps showing the last good values (or the em-dash placeholders).
 */
object WeatherRepository {
    private const val LAT = 28.570406
    private const val LON = 30.68793
    private const val URL_STR =
        "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$LAT&longitude=$LON" +
            "&current=temperature_2m,relative_humidity_2m,wind_speed_10m" +
            "&daily=temperature_2m_max&forecast_days=5&timezone=Africa%2FCairo"

    // java.time DayOfWeek: Monday = 1 .. Sunday = 7
    private val weekdays = arrayOf(
        "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد",
    )

    fun fetch(): WeatherNow? = try {
        val conn = (URL(URL_STR).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            null
        } else {
            val text = BufferedReader(
                InputStreamReader(conn.inputStream, Charsets.UTF_8),
            ).use { it.readText() }
            conn.disconnect()
            parse(text)
        }
    } catch (t: Throwable) {
        null
    }

    private fun parse(text: String): WeatherNow {
        val root = JSONObject(text)
        val cur = root.getJSONObject("current")
        val daily = root.getJSONObject("daily")
        val dates = daily.getJSONArray("time")
        val maxima = daily.getJSONArray("temperature_2m_max")
        val days = (0 until minOf(dates.length(), maxima.length())).map { i ->
            val date = LocalDate.parse(dates.getString(i), DateTimeFormatter.ISO_LOCAL_DATE)
            weekdays[date.dayOfWeek.value - 1] to Math.round(maxima.getDouble(i)).toInt()
        }
        return WeatherNow(
            tempC = Math.round(cur.getDouble("temperature_2m")).toInt(),
            humidity = cur.getInt("relative_humidity_2m"),
            windKmh = Math.round(cur.getDouble("wind_speed_10m")).toInt(),
            days = days,
        )
    }
}
