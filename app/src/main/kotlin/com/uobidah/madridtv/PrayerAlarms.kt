package com.uobidah.madridtv

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.AdhanPlanner
import com.uobidah.madridtv.dataprayerweather.AdhanSettings
import com.uobidah.madridtv.dataprayerweather.AlarmKind
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerMinuteSlot
import com.uobidah.madridtv.dataprayerweather.PrayerAlarmSink
import com.uobidah.madridtv.dataprayerweather.PlannedAlarm
import com.uobidah.madridtv.dataprayerweather.PrayerSoundSlot
import com.uobidah.madridtv.dataprayerweather.PrefsPrayerSettingsStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The alarm side of the prayer times. The planner decides when; this decides whether Android will let it be exact, sets
 * the alarms, and cancels the ones it set before so a re-plan never leaves a stale alarm ringing.
 *
 * Android 11 needs SCHEDULE_EXACT_ALARM for setExactAndAllowWhileIdle and can revoke it. When it is not granted the alarm
 * is still set with setAndAllowWhileIdle: it may arrive a few minutes late, and a late adhan is better than none.
 */
class PrayerAlarms(private val context: Context) : PrayerAlarmSink {
    private val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val store = PrayerAlarmStore(context)
    /**
     * The voice the prayer settings screen writes. One owner of that choice: the alarm reads the same store the panel
     * writes, and the default it decodes to is a recording the catalogue ships, so nothing here can resolve to silence.
     */
    private val voiceStore = PrefsPrayerSettingsStore(context)

    /**
     * The switches and minutes come from the alarm store; the three files come from the store the prayer settings panel
     * writes, including a prayer's own choice. Without this merge the planner would always hand out the catalogue's
     * defaults, and a sound he chose would never reach an alarm.
     */
    fun plannedSettings(): AdhanSettings {
        val base = store.settings()
        val sounds = voiceStore.read()
        return AdhanSettings(base.perPrayer.mapValues { (p, s) ->
            s.copy(
                preReminderMinutes = sounds.minutesFor(p, PrayerMinuteSlot.ALERT),
                iqamaDelayMinutes = sounds.minutesFor(p, PrayerMinuteSlot.IQAMA),
                alertSound = sounds.soundFor(p, PrayerSoundSlot.ALERT),
                adhanSound = sounds.soundFor(p, PrayerSoundSlot.ADHAN),
                iqamaSound = sounds.soundFor(p, PrayerSoundSlot.IQAMA),
            )
        })
    }

    /** Plans from times the app has just read, and remembers them so a ring or a boot can re-plan without a network. */
    fun plan(days: Map<LocalDate, PrayerTimes>, zone: ZoneId) {
        if (days.isEmpty()) return
        store.saveTimes(days, zone.id)
        cancelScheduled()
        val wanted = AdhanPlanner.plan(Instant.now(), zone, days, plannedSettings())
        for (a in wanted) register(a)
        store.saveScheduled(wanted.map { it.requestCode })
    }

    /**
     * The settings screen's adhan switch is the one source of truth for whether the adhan rings. This writes it through
     * to the store the alarm side reads, re-plans so the change is live rather than waiting for the next read, and keeps
     * following the switch while the app is up.
     *
     * The switch is global and the store is per-prayer, so it is written for all five. The minutes stay where they are:
     * a switch that says nothing about them must not clear them.
     */
    fun followSettings(settings: com.uobidah.madridtv.screensettings.Settings) {
        applyAdhan(settings[com.uobidah.madridtv.screensettings.SettingKey.PRAYER_ADHAN])
        settings.addListener { key, value ->
            if (key == com.uobidah.madridtv.screensettings.SettingKey.PRAYER_ADHAN) applyAdhan(value)
        }
    }

    private fun applyAdhan(on: Boolean) {
        store.setAdhanEnabled(on)
        runCatching { replanFromCache() }
    }

    /** Re-plans from the last times we were given. Nothing is invented when there are none. */
    fun replanFromCache() {
        val days = store.times()
        if (days.isEmpty()) return
        plan(days, runCatching { ZoneId.of(store.zoneId()) }.getOrDefault(ZoneId.systemDefault()))
    }

    private fun cancelScheduled() {
        for (rc in store.scheduled()) cancelOne(rc)
        store.saveScheduled(emptyList())
    }

    private fun cancelOne(requestCode: Int) {
        val i = Intent(context, PrayerAlarmReceiver::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        PendingIntent.getBroadcast(context, requestCode, i, flags).cancel()
        am.cancel(PendingIntent.getBroadcast(context, requestCode, i, flags))
    }

    /**
     * One alarm, the same call [plan] makes for every alarm in a plan, so a settings press and a fresh read cannot
     * register an alarm two different ways. This is the whole of [PrayerAlarmSink]: the settings panel's binder reaches
     * AlarmManager through here, and the panel itself never touches the alarm clock.
     */
    override fun set(alarm: PlannedAlarm) {
        register(alarm)
        store.saveScheduled((store.scheduled() + alarm.requestCode).distinct())
    }

    /** One code off the clock and off the stored list, so a cancel the binder asked for survives the next boot. */
    override fun cancel(requestCode: Int) {
        cancelOne(requestCode)
        store.saveScheduled(store.scheduled() - requestCode)
    }

    private fun register(a: PlannedAlarm) {
        val pi = intentFor(a.requestCode, a.prayer, a.kind, a.jumuah, a.sound)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.at.toEpochMilli(), pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.at.toEpochMilli(), pi)
        }
    }

    private fun intentFor(requestCode: Int, p: Prayer, k: AlarmKind, jumuah: Boolean, sound: String?): PendingIntent {
        val i = Intent(context, PrayerAlarmReceiver::class.java)
            .putExtra(PrayerAlarmReceiver.EXTRA_PRAYER, p.ordinal)
            .putExtra(PrayerAlarmReceiver.EXTRA_KIND, k.ordinal)
            .putExtra(PrayerAlarmReceiver.EXTRA_JUMMAH, jumuah)
            // The file this alarm plays travels with it: the ring reads the plan's own choice instead of guessing from a
            // setting that may have moved since the alarm was set.
            .putExtra(PrayerAlarmReceiver.EXTRA_SOUND, sound)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        return PendingIntent.getBroadcast(context, requestCode, i, flags)
    }

    /** The slot whose file an alarm of this kind plays. */
    private fun slotOf(k: AlarmKind): PrayerSoundSlot = when (k) {
        AlarmKind.PRE_REMINDER -> PrayerSoundSlot.ALERT
        AlarmKind.ADHAN -> PrayerSoundSlot.ADHAN
        AlarmKind.IQAMA -> PrayerSoundSlot.IQAMA
    }

    /**
     * Rings: the notification, and the file this alarm was planned with. [sound] is what the plan put in the intent; a
     * null (an alarm set by an older build) falls back to the prayer's own file in the settings store, never to silence
     * and never to the TV's tone.
     */
    fun ring(p: Prayer, k: AlarmKind, jumuah: Boolean, sound: String? = null) {
        val title = titleFor(p, jumuah)
        val body = bodyFor(k)
        // The notification goes up whatever happens to the sound: a silent adhan is still a prayer time, and a missing
        // file must not turn the alarm into nothing at all.
        // Every kind now plays a bundled file of its own, so the notification is silent for all three: a system tone
        // under the recording is a second sound he did not choose.
        runCatching { notify(title, body, silent = true) }
        // The file is the one the plan chose for this prayer and this kind, carried in the alarm's own intent. An id
        // nothing ships under resolves to the slot's default inside the catalogue, so a stale setting rings the default
        // rather than nothing.
        val file = sound ?: voiceStore.read().soundFor(p, slotOf(k))
        runCatching { AdhanAudio.play(context, file) }
    }

    private fun notify(title: String, body: String, silent: Boolean) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Two channels, because the channel owns the sound on Android 8 and above: the silent one is used for all three
        // kinds, since every one of them now plays a bundled file of its own through AdhanAudio and the TV's own tone
        // must never sound under it. The alert channel is kept for a notification that has no file of its own.
        val channel = if (silent) CHANNEL_SILENT else CHANNEL_ALERT
        if (nm.getNotificationChannel(channel) == null) {
            nm.createNotificationChannel(NotificationChannel(channel, TITLES_CHANNEL, NotificationManager.IMPORTANCE_HIGH).apply {
                if (silent) setSound(null, null)
            })
        }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pi = open?.let {
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            PendingIntent.getActivity(context, 0, it, flags)
        }
        val n = Notification.Builder(context, channel)
            .setContentTitle(title).setContentText(body)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setAutoCancel(true)
        pi?.let { n.setContentIntent(it) }
        // Dismissing the notification stops the recording. Without this the adhan plays to the end whatever he does, and
        // the one control he has over a two minute recording is the notification he can swipe away.
        n.setDeleteIntent(stopIntent())
        nm.notify(NOTIFICATION_ID, n.build())
    }

    private fun stopIntent(): PendingIntent {
        val i = Intent(context, PrayerAlarmReceiver::class.java).setAction(PrayerAlarmReceiver.ACTION_STOP_ADHAN)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        return PendingIntent.getBroadcast(context, 0, i, flags)
    }

    private fun titleFor(p: Prayer, jumuah: Boolean): String = when (p) {
        Prayer.FAJR -> "الفجر"
        Prayer.DHUHR -> if (jumuah) "الجمعة" else "الظهر"
        Prayer.ASR -> "العصر"
        Prayer.MAGHRIB -> "المغرب"
        Prayer.ISHA -> "العشاء"
    }

    private fun bodyFor(k: AlarmKind): String = when (k) {
        AlarmKind.PRE_REMINDER -> "الصلاة بعد قليل"
        AlarmKind.ADHAN -> "حان وقت الصلاة"
        AlarmKind.IQAMA -> "الإقامة"
    }

    companion object {
        private const val CHANNEL_SILENT = "prayer_alarms_silent"
        private const val CHANNEL_ALERT = "prayer_alarms_alert"
        private const val TITLES_CHANNEL = "الصلاة"
        private const val NOTIFICATION_ID = 4101
    }
}

/**
 * The one place a sound comes from. The recording is one of the two adhans bundled in the prayer module's assets, chosen
 * by the voice the settings panel names, and never the TV's own notification tone: an adhan played as a system ping is
 * not an adhan. One of the two is CC BY-SA 4.0 (Andrewler, Wikimedia Commons), so it is credited in the app's about
 * page. A test replaces [play] and nothing rings.
 */
object AdhanAudio {
    /** Replaced by a test, which is why the seam is here and the player is in the module that ships the recordings. */
    var play: (Context, String?) -> Unit = { c, voice -> com.uobidah.madridtv.screenprayer.AdhanAudio.play(c, voice) }

    /** Stops whatever is playing. Called when he dismisses the notification. */
    var stop: () -> Unit = { com.uobidah.madridtv.screenprayer.AdhanAudio.stop() }
}

/**
 * Rings one alarm, then re-plans so the next one is set from the times the app already read.
 *
 * The extras are named here, on the class that reads them, and written by [PrayerAlarms.intentFor] through this
 * companion: one name for the key on both ends, so a rename cannot leave a receiver reading a key nobody writes.
 */
class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // The one intent this receiver gets that is not an alarm: the adhan was dismissed, so the recording stops.
        if (intent.action == ACTION_STOP_ADHAN) { runCatching { AdhanAudio.stop() }; return }
        val p = Prayer.values().getOrNull(intent.getIntExtra(EXTRA_PRAYER, -1)) ?: return
        val k = AlarmKind.values().getOrNull(intent.getIntExtra(EXTRA_KIND, -1)) ?: return
        val alarms = PrayerAlarms(context)
        alarms.ring(p, k, intent.getBooleanExtra(EXTRA_JUMMAH, false), intent.getStringExtra(EXTRA_SOUND))
        runCatching { alarms.replanFromCache() }
    }

    companion object {
        const val ACTION_STOP_ADHAN = "com.uobidah.madridtv.STOP_ADHAN"
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_KIND = "kind"
        const val EXTRA_JUMMAH = "jumuah"

        /** The bundled file this alarm plays, as the plan chose it. */
        const val EXTRA_SOUND = "sound"
    }
}

/** A reboot clears every alarm. This sets them again from the last times read, without touching the network. */
class PrayerBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        runCatching { PrayerAlarms(context).replanFromCache() }
    }
}
