package com.uobidah.madridtv

import android.content.Context
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.AdhanSettings
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerSetting
import java.time.LocalDate

/**
 * What the alarm side remembers between processes: the per-prayer switches, the last times the app was given, and the
 * alarms it has set. A receiver runs in a process of its own, so it cannot ask the activity anything: it reads this.
 *
 * The times are stored as the five wall-clock strings the feed published, never as an instant, so a re-plan after a ring
 * or a boot uses the same reading the app drew and invents nothing.
 */
class PrayerAlarmStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("madrid_prayer_alarms", Context.MODE_PRIVATE)

    fun settings(): AdhanSettings {
        val per = Prayer.values().associateWith { p ->
            PrayerSetting(
                adhanEnabled = prefs.getBoolean(key(p, "adhan"), true),
                preReminderMinutes = prefs.getInt(key(p, "pre"), 0).takeIf { it > 0 },
                iqamaDelayMinutes = prefs.getInt(key(p, "iqama"), 0).takeIf { it > 0 }
            )
        }
        return AdhanSettings(per)
    }

    /**
     * The settings screen's one adhan switch, written for every prayer. It touches the switch and nothing else: the
     * pre-reminder and the iqama minutes are per-prayer and are not this switch's business.
     */
    fun setAdhanEnabled(on: Boolean) {
        val e = prefs.edit()
        for (p in Prayer.values()) e.putBoolean(key(p, "adhan"), on)
        e.apply()
    }

    fun saveSetting(p: Prayer, s: PrayerSetting) {
        prefs.edit()
            .putBoolean(key(p, "adhan"), s.adhanEnabled)
            .putInt(key(p, "pre"), s.preReminderMinutes ?: 0)
            .putInt(key(p, "iqama"), s.iqamaDelayMinutes ?: 0)
            .apply()
    }

    /** The last times read, one line per day: yyyy-mm-dd|fajr|sunrise|dhuhr|asr|maghrib|isha. */
    fun saveTimes(days: Map<LocalDate, PrayerTimes>, zoneId: String) {
        val text = days.entries.joinToString("\n") { (d, t) ->
            listOf(d.toString(), t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha).joinToString("|")
        }
        prefs.edit().putString(KEY_TIMES, text).putString(KEY_ZONE, zoneId).apply()
    }

    fun times(): Map<LocalDate, PrayerTimes> {
        val text = prefs.getString(KEY_TIMES, null) ?: return emptyMap()
        val out = LinkedHashMap<LocalDate, PrayerTimes>()
        for (line in text.split('\n')) {
            val f = line.split('|')
            if (f.size < 7) continue
            val date = runCatching { LocalDate.parse(f[0]) }.getOrNull() ?: continue
            out[date] = PrayerTimes(f[1], f[2], f[3], f[4], f[5], f[6], prefs.getString(KEY_ZONE, "Africa/Cairo"), null, null)
        }
        return out
    }

    fun zoneId(): String = prefs.getString(KEY_ZONE, "Africa/Cairo") ?: "Africa/Cairo"

    fun scheduled(): List<Int> = prefs.getStringSet(KEY_SCHEDULED, null)?.mapNotNull { it.toIntOrNull() } ?: emptyList()

    fun saveScheduled(codes: List<Int>) = prefs.edit().putStringSet(KEY_SCHEDULED, codes.map { it.toString() }.toSet()).apply()

    private fun key(p: Prayer, what: String) = "prayer_" + p.name.lowercase() + "_" + what

    private companion object {
        const val KEY_TIMES = "times"
        const val KEY_ZONE = "zone"
        const val KEY_SCHEDULED = "scheduled"
    }
}
