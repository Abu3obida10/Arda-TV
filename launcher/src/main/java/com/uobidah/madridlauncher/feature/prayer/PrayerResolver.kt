package com.uobidah.madridlauncher.feature.prayer

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Where a rendered day's numbers came from. One value per render, never per prayer. */
enum class PrayerSourceKind(val arabicLabel: String) {
    /** The published file. */
    FILE("مصدر: ملف الفيد"),
    /** The launcher's own arithmetic. It says so; it never pretends to be a source. */
    LOCAL("حساب محلي")
}

/**
 * One day's times plus the one place they came from.
 *
 * The rule this type exists to enforce: a card draws all six times from one [ResolvedDay].
 * There is no accessor that could hand back a single time from the other source, so mixing
 * a file's Maghrib with an arithmetic Fajr cannot be written by accident.
 */
data class ResolvedDay(
    val day: PrayerDay,
    val kind: PrayerSourceKind,
    val fileAge: Duration?,
    /** Why this source won. For the diagnostics line, not for the screen. */
    val reason: String
)

object PrayerResolver {

    /** A file older than this is not used, however recently it was downloaded. */
    val MAX_FILE_AGE: Duration = Duration.ofHours(36)

    /** A timestamp this far in the future means a wrong clock, not a fresh file. */
    private val MAX_SKEW: Duration = Duration.ofHours(2)

    fun resolve(
        date: LocalDate,
        file: PrayerFile?,
        now: Instant,
        place: PrayerLocation.Place = PrayerLocation.current,
        local: (LocalDate) -> PrayerDay
    ): ResolvedDay {
        if (file == null) {
            return ResolvedDay(local(date), PrayerSourceKind.LOCAL, null, "no file")
        }
        if (!file.place.sameAs(place)) {
            return ResolvedDay(
                local(date),
                PrayerSourceKind.LOCAL,
                null,
                "file is for ${file.place.label} (${file.place.latitude},${file.place.longitude}), device is ${place.label}"
            )
        }
        val age = Duration.between(file.generatedAt, now)
        if (age.isNegative && age.abs() > MAX_SKEW) {
            return ResolvedDay(local(date), PrayerSourceKind.LOCAL, null, "file is stamped in the future: ${file.generatedAt}")
        }
        if (age > MAX_FILE_AGE) {
            return ResolvedDay(
                local(date),
                PrayerSourceKind.LOCAL,
                age,
                "file is ${age.toHours()}h old, limit is ${MAX_FILE_AGE.toHours()}h"
            )
        }
        val day = file.day(date)
            ?: return ResolvedDay(local(date), PrayerSourceKind.LOCAL, age, "file has no row for $date")
        return ResolvedDay(day, PrayerSourceKind.FILE, age, "file, ${age.toHours()}h old")
    }
}
