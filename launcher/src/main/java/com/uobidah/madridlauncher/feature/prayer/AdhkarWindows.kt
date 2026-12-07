package com.uobidah.madridlauncher.feature.prayer

import java.time.Duration
import java.time.LocalDateTime

/** The two adhkar reminders the owner asked for, and the window each opens. */
enum class AdhkarWindow(val arabicLabel: String, val line: String) {
    MORNING("أذكار الصباح", "وقت أذكار الصباح"),
    EVENING("أذكار المساء", "وقت أذكار المساء")
}

data class AdhkarReminder(
    val window: AdhkarWindow,
    val at: LocalDateTime,
    val remaining: Duration
)

/**
 * Morning adhkar an hour after Fajr; evening adhkar twenty minutes before Maghrib.
 *
 * Both are derived from the same [PrayerDay] the rest of the screen draws, so a reminder can
 * never fire off a time the prayer card is not showing.
 */
object AdhkarWindows {

    val MORNING_AFTER_FAJR: Duration = Duration.ofHours(1)
    val EVENING_BEFORE_MAGHRIB: Duration = Duration.ofMinutes(20)

    fun morningAt(day: PrayerDay): LocalDateTime = day.date.atTime(day.fajr).plus(MORNING_AFTER_FAJR)

    fun eveningAt(day: PrayerDay): LocalDateTime = day.date.atTime(day.maghrib).minus(EVENING_BEFORE_MAGHRIB)

    fun next(now: LocalDateTime, today: PrayerDay, tomorrow: PrayerDay): AdhkarReminder? {
        val candidates = listOf(
            AdhkarWindow.MORNING to morningAt(today),
            AdhkarWindow.EVENING to eveningAt(today),
            AdhkarWindow.MORNING to morningAt(tomorrow),
            AdhkarWindow.EVENING to eveningAt(tomorrow)
        )
        val upcoming = candidates.filter { it.second.isAfter(now) }.minByOrNull { it.second } ?: return null
        return AdhkarReminder(upcoming.first, upcoming.second, Duration.between(now, upcoming.second))
    }

    /**
     * How long the card stays on screen after the reminder's minute.
     *
     * The trigger is one minute, but a card that vanishes in sixty seconds is a card nobody
     * sees from across the room. Thirty minutes is a choice, not a fact; it is one constant.
     */
    val VISIBLE_MINUTES: Long = 30

    /** True inside the reminder's minute: the launcher shows it once, at its minute. */
    fun isDue(now: LocalDateTime, reminder: AdhkarReminder): Boolean {
        val from = reminder.at
        return !now.isBefore(from) && now.isBefore(from.plusMinutes(1))
    }

    /** True while the card should still be on screen: its minute, then up to VISIBLE_MINUTES. */
    fun isVisible(now: LocalDateTime, reminder: AdhkarReminder): Boolean {
        val from = reminder.at
        return !now.isBefore(from) && now.isBefore(from.plusMinutes(VISIBLE_MINUTES))
    }
}
