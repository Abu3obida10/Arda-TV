package com.uobidah.madridlauncher.feature.prayer

import java.time.Duration
import java.time.LocalDateTime

/** One prayer's adhan, and the moment the card for it is due. */
data class AdhanEvent(
    val prayer: String,
    val at: LocalDateTime,
    val showAt: LocalDateTime,
    val remaining: Duration
)

/**
 * The adhan card: it appears [LEAD] before the prayer and leaves at the prayer itself.
 *
 * Sunrise is not a prayer and is never scheduled. The next event is searched across today and
 * tomorrow, so the card after Isha is Fajr, not nothing.
 */
object AdhanSchedule {

    val LEAD: Duration = Duration.ofMinutes(10)

    fun next(now: LocalDateTime, today: PrayerDay, tomorrow: PrayerDay): AdhanEvent? {
        val candidates = ArrayList<Pair<String, LocalDateTime>>(10)
        for ((name, time) in today.prayers) candidates.add(name to today.date.atTime(time))
        for ((name, time) in tomorrow.prayers) candidates.add(name to tomorrow.date.atTime(time))
        val upcoming = candidates.filter { it.second.isAfter(now) }.minByOrNull { it.second } ?: return null
        return AdhanEvent(
            prayer = upcoming.first,
            at = upcoming.second,
            showAt = upcoming.second.minus(LEAD),
            remaining = Duration.between(now, upcoming.second)
        )
    }

    /** True from [AdhanEvent.showAt] until the prayer time. */
    fun isDue(now: LocalDateTime, event: AdhanEvent): Boolean =
        !now.isBefore(event.showAt) && now.isBefore(event.at)
}
