package com.uobidah.madridtv.dataprayerweather

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.contracts.WeatherDay
import com.uobidah.madridtv.contracts.WeatherForecast
import com.uobidah.madridtv.contracts.WeatherHour
import com.uobidah.madridtv.contracts.WeatherNow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

private fun <T> parseFail(detail: String): DataResult<T> = DataResult.Failure(FailureReason.PARSE_ERROR, detail)

private val CLOCK = Regex("""^\s*(\d{1,2}):(\d{2})""")

/** "05:03" or "05:03 (EET)" to "05:03". Null for anything that is not a valid clock time. */
internal fun cleanClock(raw: String?): String? {
    val m = raw?.let { CLOCK.find(it) } ?: return null
    val h = m.groupValues[1].toInt()
    val min = m.groupValues[2].toInt()
    if (h > 23 || min > 59) return null
    return String.format(Locale.ROOT, "%02d:%02d", h, min)
}

object AladhanParser {
    /** One day of Aladhan timings. Any of the six times missing or malformed is a parse failure, not a guess. */
    fun parse(body: String): DataResult<PrayerTimes> {
        try {
            val data = JSONObject(body).optJSONObject("data") ?: return parseFail("no data object")
            val t = data.optJSONObject("timings") ?: return parseFail("no timings object")
            fun clock(k: String) = cleanClock(if (t.isNull(k)) null else t.optString(k))
            val fajr = clock("Fajr")
            val sunrise = clock("Sunrise")
            val dhuhr = clock("Dhuhr")
            val asr = clock("Asr")
            val maghrib = clock("Maghrib")
            val isha = clock("Isha")
            if (fajr == null || sunrise == null || dhuhr == null || asr == null || maghrib == null || isha == null) {
                return parseFail("a prayer time is missing or malformed")
            }
            val date = data.optJSONObject("date")
            return DataResult.Ok(
                PrayerTimes(
                    fajr, sunrise, dhuhr, asr, maghrib, isha,
                    data.optJSONObject("meta")?.optString("timezone")?.takeIf { it.isNotEmpty() },
                    date?.optString("readable")?.takeIf { it.isNotEmpty() },
                    date?.optJSONObject("hijri")?.optString("date")?.takeIf { it.isNotEmpty() },
                )
            )
        } catch (e: JSONException) {
            return parseFail(e.message ?: "bad json")
        }
    }
}

object OpenMeteoParser {
    private fun JSONObject.dbl(k: String): Double? =
        if (!has(k) || isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }

    private fun JSONArray?.dblAt(i: Int): Double? =
        if (this == null || i >= length() || isNull(i)) null else optDouble(i).takeIf { !it.isNaN() }

    /**
     * Current, 7 days and hourly. A day without code, max and min is left out, an hour without a temperature
     * is left out. Nothing is filled with zero. A body with no current block and no days is a failure.
     */
    fun parse(body: String): DataResult<WeatherForecast> {
        try {
            val o = JSONObject(body)
            val c = o.optJSONObject("current")
            val now = WeatherNow(
                tempC = c?.dbl("temperature_2m"),
                code = c?.dbl("weather_code")?.toInt(),
                windKmh = c?.dbl("wind_speed_10m"),
                humidityPct = c?.dbl("relative_humidity_2m")?.toInt(),
                timeLocal = c?.optString("time")?.takeIf { it.isNotEmpty() },
            )
            val days = ArrayList<WeatherDay>()
            val d = o.optJSONObject("daily")
            val dt = d?.optJSONArray("time")
            if (d != null && dt != null) for (i in 0 until dt.length()) {
                val code = d.optJSONArray("weather_code").dblAt(i)?.toInt()
                val max = d.optJSONArray("temperature_2m_max").dblAt(i)
                val min = d.optJSONArray("temperature_2m_min").dblAt(i)
                if (code != null && max != null && min != null) {
                    days += WeatherDay(dt.getString(i), code, max, min, d.optJSONArray("precipitation_probability_max").dblAt(i)?.toInt())
                }
            }
            val hours = ArrayList<WeatherHour>()
            val h = o.optJSONObject("hourly")
            val ht = h?.optJSONArray("time")
            if (h != null && ht != null) for (i in 0 until ht.length()) {
                val temp = h.optJSONArray("temperature_2m").dblAt(i) ?: continue
                hours += WeatherHour(ht.getString(i), temp, h.optJSONArray("weather_code").dblAt(i)?.toInt(),
                    h.optJSONArray("precipitation_probability").dblAt(i)?.toInt())
            }
            val nowEmpty = now.tempC == null && now.code == null
            if (nowEmpty && days.isEmpty() && hours.isEmpty()) return parseFail("no weather values")
            return DataResult.Ok(WeatherForecast(o.optString("timezone").takeIf { it.isNotEmpty() }, now, days, hours))
        } catch (e: JSONException) {
            return parseFail(e.message ?: "bad json")
        }
    }
}

enum class WeatherKind { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM, UNKNOWN }

object WeatherCodes {
    /** WMO code to kind. Null or unlisted code gives UNKNOWN, which has no label. */
    fun kind(code: Int?): WeatherKind = when (code) {
        0 -> WeatherKind.CLEAR
        1, 2 -> WeatherKind.PARTLY_CLOUDY
        3 -> WeatherKind.CLOUDY
        45, 48 -> WeatherKind.FOG
        51, 53, 55, 56, 57 -> WeatherKind.DRIZZLE
        61, 63, 65, 66, 67, 80, 81, 82 -> WeatherKind.RAIN
        71, 73, 75, 77, 85, 86 -> WeatherKind.SNOW
        95, 96, 99 -> WeatherKind.STORM
        else -> WeatherKind.UNKNOWN
    }

    fun arabic(k: WeatherKind): String? = when (k) {
        WeatherKind.CLEAR -> "صافي"
        WeatherKind.PARTLY_CLOUDY -> "غائم جزئيا"
        WeatherKind.CLOUDY -> "غائم"
        WeatherKind.FOG -> "ضباب"
        WeatherKind.DRIZZLE -> "رذاذ"
        WeatherKind.RAIN -> "مطر"
        WeatherKind.SNOW -> "ثلج"
        WeatherKind.STORM -> "عاصفة رعدية"
        WeatherKind.UNKNOWN -> null
    }
}
