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
import com.uobidah.madridtv.dataprayerweather.AlarmKind
import com.uobidah.madridtv.dataprayerweather.Prayer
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
class PrayerAlarms(private val context: Context) {
    private val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val store = PrayerAlarmStore(context)
    /**
     * The voice the prayer settings screen writes. One owner of that choice: the alarm reads the same store the panel
     * writes, and the default it decodes to is a recording the catalogue ships, so nothing here can resolve to silence.
     */
    private val voiceStore = PrefsPrayerSettingsStore(context)

    /** Plans from times the app has just read, and remembers them so a ring or a boot can re-plan without a network. */
    fun plan(days: Map<LocalDate, PrayerTimes>, zone: ZoneId) {
        if (days.isEmpty()) return
        store.saveTimes(days, zone.id)
        cancelScheduled()
        val wanted = AdhanPlanner.plan(Instant.now(), zone, days, store.settings())
        for (a in wanted) {
            val pi = intentFor(a.requestCode, a.prayer, a.kind, a.jumuah)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.at.toEpochMilli(), pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.at.toEpochMilli(), pi)
            }
        }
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
        for (rc in store.scheduled()) {
            val i = Intent(context, PrayerAlarmReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            PendingIntent.getBroadcast(context, rc, i, flags).cancel()
            am.cancel(PendingIntent.getBroadcast(context, rc, i, flags))
        }
        store.saveScheduled(emptyList())
    }

    private fun intentFor(requestCode: Int, p: Prayer, k: AlarmKind, jumuah: Boolean): PendingIntent {
        val i = Intent(context, PrayerAlarmReceiver::class.java)
            .putExtra(PrayerAlarmReceiver.EXTRA_PRAYER, p.ordinal)
            .putExtra(PrayerAlarmReceiver.EXTRA_KIND, k.ordinal)
            .putExtra(PrayerAlarmReceiver.EXTRA_JUMMAH, jumuah)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        return PendingIntent.getBroadcast(context, requestCode, i, flags)
    }

    /** Rings: the recording for the adhan, a short notification for the reminder and the iqama. */
    fun ring(p: Prayer, k: AlarmKind, jumuah: Boolean) {
        val title = titleFor(p, jumuah)
        val body = bodyFor(k)
        // The notification goes up whatever happens to the sound: a silent adhan is still a prayer time, and a missing
        // file must not turn the alarm into nothing at all.
        runCatching { notify(title, body, silent = k == AlarmKind.ADHAN) }
        // The voice is the one the prayer settings panel names, read from the same store the planner reads. An id nothing
        // ships under resolves to the default inside the catalogue, so a stale setting rings the default rather than
        // nothing.
        if (k == AlarmKind.ADHAN) runCatching { AdhanAudio.play(context, voiceStore.read().adhanVoice) }
    }

    private fun notify(title: String, body: String, silent: Boolean) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Two channels, because the channel owns the sound on Android 8 and above: the adhan's channel is silent, since the
        // recording is played by AdhanAudio and the TV's own notification tone must never stand in for it. The reminder and
        // the iqama are short notifications and keep the system tone.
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
        alarms.ring(p, k, intent.getBooleanExtra(EXTRA_JUMMAH, false))
        runCatching { alarms.replanFromCache() }
    }

    companion object {
        const val ACTION_STOP_ADHAN = "com.uobidah.madridtv.STOP_ADHAN"
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_KIND = "kind"
        const val EXTRA_JUMMAH = "jumuah"
    }
}

/** A reboot clears every alarm. This sets them again from the last times read, without touching the network. */
class PrayerBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        runCatching { PrayerAlarms(context).replanFromCache() }
    }
}
