package com.uobidah.madridlauncher.feature.prayer

import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** One day of times, exactly as the file states them. */
data class PrayerDay(
    val date: LocalDate,
    val fajr: LocalTime,
    val sunrise: LocalTime,
    val dhuhr: LocalTime,
    val asr: LocalTime,
    val maghrib: LocalTime,
    val isha: LocalTime
) {
    /** The five prayers in order; sunrise is not a prayer and never gets an adhan. */
    val prayers: List<Pair<String, LocalTime>>
        get() = listOf(
            "الفجر" to fajr,
            "الظهر" to dhuhr,
            "العصر" to asr,
            "المغرب" to maghrib,
            "العشاء" to isha
        )
}

/**
 * The published prayer file: `prayer-times/1`, at the Madrid-Releases repo root.
 *
 * Nothing here computes anything. The times are the source's, kept as text until they parse
 * as local times; a malformed row is dropped rather than repaired.
 */
class PrayerFile(
    val schema: String,
    val generatedAt: Instant,
    val source: String,
    val place: PrayerLocation.Place,
    val days: List<PrayerDay>
) {
    fun day(date: LocalDate): PrayerDay? = days.firstOrNull { it.date == date }

    companion object {
        const val SCHEMA = "prayer-times/1"

        private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        /** Null when the text is not a prayer file this build understands. */
        fun parse(text: String): PrayerFile? {
            val root = try {
                JSONObject(text)
            } catch (e: JSONException) {
                return null
            }
            if (root.optString("schema") != SCHEMA) return null
            val generatedAt = runCatching { Instant.parse(root.optString("generated_at")) }.getOrNull()
                ?: return null
            val location = root.optJSONObject("location") ?: return null
            val place = PrayerLocation.Place(
                label = location.optString("label"),
                latitude = location.optDouble("latitude", Double.NaN),
                longitude = location.optDouble("longitude", Double.NaN),
                zoneId = location.optString("timezone")
            )
            if (place.latitude.isNaN() || place.longitude.isNaN() || place.zoneId.isEmpty()) return null
            val array = root.optJSONArray("days") ?: return null
            val days = ArrayList<PrayerDay>(array.length())
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                val date = runCatching { LocalDate.parse(row.optString("date")) }.getOrNull() ?: continue
                val times = listOf("fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha").map { field ->
                    runCatching { LocalTime.parse(row.optString(field), CLOCK) }.getOrNull()
                }
                if (times.any { it == null }) continue
                days.add(
                    PrayerDay(
                        date = date,
                        fajr = times[0]!!,
                        sunrise = times[1]!!,
                        dhuhr = times[2]!!,
                        asr = times[3]!!,
                        maghrib = times[4]!!,
                        isha = times[5]!!
                    )
                )
            }
            if (days.isEmpty()) return null
            return PrayerFile(
                schema = SCHEMA,
                generatedAt = generatedAt,
                source = root.optString("source"),
                place = place,
                days = days
            )
        }
    }
}
