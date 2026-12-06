package com.uobidah.madridtv

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import com.uobidah.madridtv.contracts.MatchAlert
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.matchnotifications.MatchNotifier
import com.uobidah.madridtv.matchnotifications.Moment
import com.uobidah.madridtv.matchnotifications.MomentLog
import com.uobidah.madridtv.matchnotifications.MomentText
import com.uobidah.madridtv.matchnotifications.NotificationSettings
import com.uobidah.madridtv.screensettings.SettingKey
import com.uobidah.madridtv.screensettings.Settings

/**
 * The match alerts the settings screen promises: a goal, and the final result, as system notifications.
 *
 * The decisions are the module's ([MatchNotifier]): this gives it the switches the settings screen writes, remembers what
 * has already fired across restarts, and posts the result. It reads nothing from the network itself, so the alerts ride
 * on the read the home has already made and cost no second request.
 *
 * It runs while the launcher is running. A match alert while the app is closed needs a worker of its own, which is not
 * this class: nothing here claims to fire in the background.
 */
class MatchAlerts(
    private val context: Context,
    private val settings: Settings,
    /** The clubs he follows, as slugs: the favourites-only switch is measured against these. */
    private val favouriteSlugs: () -> Set<String>
) {
    private val log = PrefsMomentLog(context)
    private val notifier = MatchNotifier(Switches(settings), log)

    /** The title of the last alert posted, for the app's own diagnostics. Null until one is posted. */
    var lastPosted: String? = null
        private set

    /**
     * One evaluation on the cards the home has just read. [watching] is true while a stream of his own is on screen,
     * which is the only thing the "while watching" switch silences.
     */
    fun evaluate(cards: List<MatchCard>, watching: Boolean, nowMs: Long = System.currentTimeMillis()) {
        val moments = try {
            notifier.evaluate(cards, cards.mapNotNull { it.live }, favouriteSlugs(), nowMs, watching)
        } catch (t: Throwable) {
            // An alert is never worth taking the launcher down: a throw here leaves the screen exactly as it was.
            return
        }
        for (m in moments) runCatching { post(m) }
    }

    /**
     * The published alert list, posted as it arrives.
     *
     * The feed writes what happened and when: a lineup, a goal, a card, a substitution, the kickoff, the half-time
     * whistle. The app used to derive two of those itself from the cards it already had, which meant every other kind
     * never reached him at all. Each kind has its own switch, an unknown kind is dropped rather than guessed at, and an
     * alert already posted is never posted twice - the id is the key, kept across restarts.
     *
     * [cards] are the ones the home has just read, used only to put the two club names in the line: an alert about a
     * match that is not on his home still posts, with the competition and whatever the alert itself names.
     */
    fun evaluateAlerts(alerts: List<MatchAlert>, cards: List<MatchCard>, watching: Boolean) {
        val favouritesOnly = settings[SettingKey.ALERT_FAVOURITES_ONLY]
        for (a in alerts) {
            if (!allowed(a.kind, watching)) continue
            val card = cards.firstOrNull { it.matchKey == a.matchKey }
            if (favouritesOnly && card == null) continue
            val key = "alert:" + a.id
            if (log.fired(key)) continue
            runCatching {
                postAlert(a, card)
                log.mark(key, System.currentTimeMillis())
            }
        }
    }

    /** True when the settings screen has this kind switched on. An unknown kind is never shown. */
    private fun allowed(kind: String, watching: Boolean): Boolean {
        val on = when (kind) {
            "lineup" -> settings[SettingKey.ALERT_LINEUPS]
            "goal" -> settings[SettingKey.ALERT_GOALS]
            "full_time" -> settings[SettingKey.ALERT_FULLTIME]
            "kickoff", "prematch", "prematch_15" -> settings[SettingKey.ALERT_KICKOFF]
            "card", "substitution", "half_time" -> settings[SettingKey.ALERT_EVENTS]
            else -> false
        }
        // The while-watching switch silences the match's running moments, and never its start or its end.
        return on && (!watching || settings[SettingKey.ALERT_WHILE_WATCHING] || kind == "kickoff" || kind == "full_time")
    }

    /** One alert as a system notification: the kind as the title, the names and the minute as the body. */
    private fun postAlert(a: MatchAlert, card: MatchCard?) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)
        val teams = listOfNotNull(card?.homeNameAr, card?.awayNameAr).joinToString(" - ")
        val minute = a.minute?.let { "د $it" }
        val formation = listOfNotNull(a.formationHome, a.formationAway).joinToString(" / ").takeIf { it.isNotBlank() }
        val title = when (a.kind) {
            "lineup" -> "تشكيل المباراة"
            "goal" -> "هدف"
            "card" -> "بطاقة"
            "substitution" -> "تبديل"
            "kickoff" -> "انطلقت المباراة"
            "prematch", "prematch_15" -> "المباراة بعد 15 دقيقة"
            "half_time" -> "نهاية الشوط الأول"
            "full_time" -> "انتهت المباراة"
            else -> a.kind
        }
        val body = listOfNotNull(teams.takeIf { it.isNotBlank() }, a.competitionAr, a.playerAr, a.teamAr, minute, formation)
            .joinToString(" · ")
            .ifBlank { a.competitionAr ?: "" }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val pi = open?.let { PendingIntent.getActivity(context, 0, it, flags) }
        val n = Notification.Builder(context, CHANNEL)
            .setContentTitle(title)
            .setContentText(body.replace('\n', ' '))
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setAutoCancel(true)
        pi?.let { n.setContentIntent(it) }
        nm.notify(a.id.hashCode(), n.build())
        lastPosted = title
    }

    private fun post(m: Moment) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pi = open?.let {
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            PendingIntent.getActivity(context, 0, it, flags)
        }
        val body = MomentText.body(m)
        val n = Notification.Builder(context, CHANNEL)
            .setContentTitle(MomentText.title(m))
            .setContentText(body.replace('\n', ' '))
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setAutoCancel(true)
        pi?.let { n.setContentIntent(it) }
        // One notification per match, replaced by the next moment of that match: a match's goal is then its final result.
        nm.notify(m.matchKey.hashCode(), n.build())
        lastPosted = MomentText.title(m)
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT))
    }

    /** The switches the settings screen writes. Every one of them is read at evaluation time, so a toggle takes effect on the next read. */
    private class Switches(private val settings: Settings) : NotificationSettings {
        // The settings screen has no master switch for match alerts: each kind is its own switch, so this one is on.
        override val enabled: Boolean get() = true
        // There is no kickoff switch on the settings screen, and an alert it never offered must not arrive anyway.
        override val onStart: Boolean get() = false
        override val onEnd: Boolean get() = settings[SettingKey.ALERT_FULLTIME]
        override val onGoal: Boolean get() = settings[SettingKey.ALERT_GOALS]
        override val favoritesOnly: Boolean get() = settings[SettingKey.ALERT_FAVOURITES_ONLY]
        override val whileWatching: Boolean get() = settings[SettingKey.ALERT_WHILE_WATCHING]
    }

    private companion object {
        const val CHANNEL = "match_alerts"
        const val CHANNEL_NAME = "إشعارات المباريات"
    }
}

/**
 * What has already fired, on disk. A restart must not repeat an alert, and a moment decided while the "while watching"
 * switch held it back stays decided instead of arriving late.
 */
private class PrefsMomentLog(context: Context) : MomentLog {
    private val prefs = context.applicationContext.getSharedPreferences("match_alerts_fired", Context.MODE_PRIVATE)
    override fun fired(key: String): Boolean = prefs.contains(key)
    override fun mark(key: String, nowMs: Long) { prefs.edit().putLong(key, nowMs).apply() }
}
