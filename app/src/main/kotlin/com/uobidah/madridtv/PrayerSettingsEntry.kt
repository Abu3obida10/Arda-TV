package com.uobidah.madridtv

import android.content.Context
import android.view.View
import com.uobidah.madridtv.dataprayerweather.PrayerAlertBinder
import com.uobidah.madridtv.dataprayerweather.PrefsPrayerSettingsStore
import com.uobidah.madridtv.screenprayer.PrayerScreenInput
import com.uobidah.madridtv.screenprayer.PrayerSettingsPanel
import java.time.Instant
import java.time.ZoneId

/**
 * The prayer alert settings as the app shows them: the panel built on the module's own panel, with the one binder that
 * stores a value and re-registers the alarms in the same call.
 *
 * Everything it reads is what the alarm side itself reads: the same settings store, the same times cache, the same
 * [PrayerAlarms]. There is no second source, so a row cannot show a value that nothing schedules. The days come from the
 * cache the last read filled: a day that was not read is absent from this map and the panel prints غير متاح for it
 * rather than a time.
 */
object PrayerSettingsEntry {
    fun create(context: Context): View {
        val settings = PrefsPrayerSettingsStore(context)
        val alarms = PrayerAlarms(context)
        val cache = PrayerAlarmStore(context)
        val zone = runCatching { ZoneId.of(cache.zoneId()) }.getOrDefault(ZoneId.systemDefault())
        val now = Instant.now()
        val date = now.atZone(zone).toLocalDate()
        val days = cache.times()
        val binder = PrayerAlertBinder(settings, alarms, { Instant.now() }, zone, { cache.times() })
        val input = PrayerScreenInput(
            now = now,
            zone = zone,
            date = date,
            today = days[date],
            yesterday = days[date.minusDays(1)],
            tomorrow = days[date.plusDays(1)],
            settings = settings.read(),
            // The app has no separate iqama sound switch: every sound the catalog ships for the iqama is a sound, and a
            // stored id that names nothing falls back to the default one. So the iqama alarm will sound, and the row
            // says بصوت. A silent iqama would be a switch the app does not have, and printing it would be a claim.
            iqamaSound = true,
        )
        return PrayerSettingsPanel(context, binder, input)
    }
}
