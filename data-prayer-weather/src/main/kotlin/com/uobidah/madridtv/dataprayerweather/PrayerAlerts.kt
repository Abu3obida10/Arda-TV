package com.uobidah.madridtv.dataprayerweather

import com.uobidah.madridtv.contracts.PrayerTimes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The host's alarm clock. This module plans; the app registers, because only the app can hold an AlarmManager, a
 * receiver and the adhan audio. [PlannedAlarm.requestCode] is stable per (date, prayer, kind), so setting an alarm
 * replaces the one already there and nothing is ever duplicated.
 */
interface PrayerAlarmSink {
    fun set(alarm: PlannedAlarm)
    fun cancel(requestCode: Int)
}

object PrayerAlerts {
    /** Registers every alarm in [plan] and cancels the codes [previous] had that [plan] no longer has. */
    fun apply(previous: List<PlannedAlarm>, plan: List<PlannedAlarm>, sink: PrayerAlarmSink): Set<Int> {
        plan.forEach(sink::set)
        val stale = AdhanPlanner.staleCodes(previous, plan)
        stale.forEach(sink::cancel)
        return stale
    }
}

/**
 * The one path from a stored setting to a registered alarm: read the settings, plan from the days that were read,
 * push the plan to the host's alarm clock. The settings screen calls [change] when a control is pressed and the host
 * calls [refresh] after a fetch or a boot, so a pressed control and a scheduled alarm cannot drift apart.
 */
class PrayerAlertBinder(
    private val store: PrayerSettingsStore,
    private val sink: PrayerAlarmSink,
    private val now: () -> Instant,
    zone: ZoneId,
    private val days: () -> Map<LocalDate, PrayerTimes>,
) {
    /** The zone the alarms are planned in. It moves when the device does. */
    var zone: ZoneId = zone
        private set

    /**
     * The device changed timezone. The host calls this from its ACTION_TIMEZONE_CHANGED receiver: the same stored
     * settings are re-planned in the new zone and the alarms move with it, instead of ringing at the old wall clock
     * until something else happens to refresh.
     */
    fun onTimeZoneChanged(newZone: ZoneId): List<PlannedAlarm> {
        if (newZone == zone) return lastPlan
        zone = newZone
        return refresh()
    }
    /** What was last registered, so the next refresh knows which codes became stale. */
    var lastPlan: List<PlannedAlarm> = emptyList()
        private set

    fun settings(): PrayerSettings = store.read()

    /** What the stored settings would schedule right now. Does not touch the host. */
    fun plan(): List<PlannedAlarm> = AdhanPlanner.plan(now(), zone, days(), store.read().effective())

    /** Stores [next] and re-registers the alarms at once: a setting that is stored but not applied is the bug this exists to stop. */
    fun change(next: PrayerSettings): PrayerSettings {
        store.write(next)
        refresh()
        return store.read()
    }

    fun refresh(): List<PlannedAlarm> {
        val plan = plan()
        PrayerAlerts.apply(lastPlan, plan, sink)
        lastPlan = plan
        return plan
    }

    /** The alarm the last refresh registered for [prayer] and [kind], or null when nothing is scheduled for it. */
    fun alarmAt(prayer: Prayer, kind: AlarmKind): PlannedAlarm? =
        lastPlan.firstOrNull { it.prayer == prayer && it.kind == kind }
}
