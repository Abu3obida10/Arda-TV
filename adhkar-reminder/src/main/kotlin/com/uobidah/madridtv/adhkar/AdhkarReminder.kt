package com.uobidah.madridtv.adhkar

import com.uobidah.madridtv.contracts.PrayerTimes
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class AdhkarKind { MORNING, EVENING }

/**
 * Both reminder times are minutes away from a prayer the launcher already computes, so they move with the year.
 * Morning: [morningAfterFajrMin] minutes AFTER Fajr (default 60). Evening: [eveningBeforeMaghribMin] minutes BEFORE
 * Maghrib (default 20). The evening reminder lands before the prayer on purpose; it is not "after Asr".
 */
data class AdhkarSettings(
    val enabled: Boolean = true,
    val morningAfterFajrMin: Int = DEFAULT_MORNING_AFTER_FAJR,
    val eveningBeforeMaghribMin: Int = DEFAULT_EVENING_BEFORE_MAGHRIB,
) {
    /** Values a stored or edited setting may hold; anything outside is pulled back so the window can never invert. */
    fun clamped() = copy(
        morningAfterFajrMin = morningAfterFajrMin.coerceIn(0, MAX_MINUTES),
        eveningBeforeMaghribMin = eveningBeforeMaghribMin.coerceIn(1, MAX_MINUTES),
    )

    companion object {
        const val DEFAULT_MORNING_AFTER_FAJR = 60
        const val DEFAULT_EVENING_BEFORE_MAGHRIB = 20
        const val MAX_MINUTES = 180
    }
}

/** One reminder to show: [key] is unique per (date, kind), so a dismissed or opened one never comes back. */
data class AdhkarWindow(val kind: AdhkarKind, val date: LocalDate, val start: Instant, val end: Instant) {
    val key: String get() = "$date|${kind.name}"
}

interface AdhkarShownLog {
    /** Opened or dismissed: never shown again. */
    fun done(key: String): Boolean
    fun mark(key: String)
    /** Put on screen at least once, whether or not it was acted on. A window that was never on screen is a missed one. */
    fun seen(key: String): Boolean
    fun markSeen(key: String)
}

/**
 * Pure: the clock, the published times and the log are handed in. Keeps no timer, so a TV that was off and wakes up
 * answers from the clock alone.
 *
 * Morning window: from Fajr + N min until Dhuhr, capped at [MAX_VISIBLE] so it never sits on screen half the day.
 * Evening window: from Maghrib - M min until Maghrib. After the prayer time has come the reminder is gone.
 * Windows are built as instants in the zone, for yesterday, today and tomorrow, so one that crosses midnight is found
 * from either side of it and a window keeps its own date key.
 */
object AdhkarReminder {
    val MAX_VISIBLE: Duration = Duration.ofMinutes(45)

    fun windows(day: LocalDate, t: PrayerTimes, zone: ZoneId, s: AdhkarSettings): List<AdhkarWindow> {
        val c = s.clamped()
        val out = ArrayList<AdhkarWindow>(2)
        fun at(hhmm: String): Instant? = runCatching { day.atTime(LocalTime.parse(hhmm.trim())).atZone(zone).toInstant() }.getOrNull()
        val fajr = at(t.fajr); val dhuhr = at(t.dhuhr); val maghrib = at(t.maghrib)
        if (fajr != null && dhuhr != null) {
            val start = fajr.plus(Duration.ofMinutes(c.morningAfterFajrMin.toLong()))
            val end = minOf(dhuhr, start.plus(MAX_VISIBLE))
            if (start < end) out += AdhkarWindow(AdhkarKind.MORNING, day, start, end)
        }
        if (maghrib != null) {
            val start = maghrib.minus(Duration.ofMinutes(c.eveningBeforeMaghribMin.toLong()))
            if (start < maghrib) out += AdhkarWindow(AdhkarKind.EVENING, day, start, maghrib)
        }
        return out
    }

    /** The reminder due at [now], or null. A window already done (opened or dismissed) is skipped. */
    fun due(
        now: Instant,
        zone: ZoneId,
        days: Map<LocalDate, PrayerTimes>,
        settings: AdhkarSettings,
        log: AdhkarShownLog,
    ): AdhkarWindow? {
        if (!settings.enabled) return null
        val today = now.atZone(zone).toLocalDate()
        return listOf(today.minusDays(1), today, today.plusDays(1))
            .flatMap { d -> days[d]?.let { windows(d, it, zone, settings) } ?: emptyList() }
            .filter { now >= it.start && now < it.end && !log.done(it.key) }
            .minByOrNull { it.end }
    }

    /**
     * Reminders that ended while the launcher was not showing them (another app, the player, the TV off): ended no more
     * than [MISSED_LOOKBACK] ago, never on screen, not acted on. A launcher reminder only fires while the launcher is the
     * thing on screen; this is how the gap is made visible on the next launch instead of passing silently.
     */
    fun missed(
        now: Instant,
        zone: ZoneId,
        days: Map<LocalDate, PrayerTimes>,
        settings: AdhkarSettings,
        log: AdhkarShownLog,
    ): List<AdhkarWindow> {
        if (!settings.enabled) return emptyList()
        val today = now.atZone(zone).toLocalDate()
        return listOf(today.minusDays(1), today)
            .flatMap { d -> days[d]?.let { windows(d, it, zone, settings) } ?: emptyList() }
            .filter { it.end <= now && now.isBefore(it.end.plus(MISSED_LOOKBACK)) && !log.done(it.key) && !log.seen(it.key) }
            .sortedBy { it.start }
    }

    val MISSED_LOOKBACK: Duration = Duration.ofHours(6)
}
