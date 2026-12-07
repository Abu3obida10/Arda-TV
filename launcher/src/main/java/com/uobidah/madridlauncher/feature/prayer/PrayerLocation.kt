package com.uobidah.madridlauncher.feature.prayer

/**
 * The one place the launcher's place is written down.
 *
 * Saqula / Beni Mazar, Minya. These values used to be separate constants in the prayer
 * calculation and in the weather URL; a place that lives in two files is a place that will
 * disagree with itself the day he moves.
 *
 * TO MAKE THIS A DEVICE SETTING LATER (no UI needed now): at start-up, read a stored place
 * and assign it, `PrayerLocation.current = stored ?: PrayerLocation.defaultPlace`.
 * Everything else already reads [current], so nothing else changes. The coordinates in the
 * published prayer_times.json are compared against [current], which is what stops a file
 * built for another village from being used.
 */
object PrayerLocation {

    const val DEFAULT_LATITUDE = 28.570406
    const val DEFAULT_LONGITUDE = 30.68793
    const val TIMEZONE_ID = "Africa/Cairo"
    const val LABEL = "ساقولة - بني مزار"

    data class Place(
        val label: String,
        val latitude: Double,
        val longitude: Double,
        val zoneId: String
    ) {
        /** Two places are the same when they are the same within about 100 m. */
        fun sameAs(other: Place): Boolean =
            kotlin.math.abs(latitude - other.latitude) <= 0.001 &&
                kotlin.math.abs(longitude - other.longitude) <= 0.001 &&
                zoneId == other.zoneId
    }

    val defaultPlace: Place = Place(LABEL, DEFAULT_LATITUDE, DEFAULT_LONGITUDE, TIMEZONE_ID)

    @Volatile
    var current: Place = defaultPlace
}
