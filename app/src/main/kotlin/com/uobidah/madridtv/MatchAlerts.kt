package com.uobidah.madridtv

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchAlert
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.matchnotifications.MatchNotifier
import com.uobidah.madridtv.matchnotifications.Moment
import com.uobidah.madridtv.matchnotifications.MomentKind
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
    private val favouriteSlugs: () -> Set<String>,
    /** The bar on the home. Null when this instance posts notifications only, as a test does. */
    private val banner: MatchBannerView? = null
) {
    private val log = PrefsMomentLog(context)
    private val notifier = MatchNotifier(Switches(settings), log)

    /** Moments decided but not yet on screen, each with the time it was decided. */
    private val queue = ArrayDeque<Pair<Moment, Long>>()
    private var shownMoment: Moment? = null
    private var until = 0L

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
        for (m in moments) {
            runCatching { post(m) }
            queue.addLast(m to nowMs)
        }
        for (c in cards) runCatching { quarterHourBefore(c, nowMs) }
    }

    /** True while a match bar is on screen. The adhkar bar reads this and steps aside. */
    val showing: Boolean get() = shownMoment != null

    /**
     * The bar's own clock, once a second, on the home only. It shows what [evaluate] decided and takes nothing back: a
     * moment already posted as a notification is not repeated here, and one shown here is not posted again either.
     * A moment that waited longer than [PENDING_MS] while he was on another screen is dropped: an old alert is worse
     * than none.
     */
    fun tick(nowMs: Long, onHome: Boolean) {
        if (shownMoment != null && nowMs >= until) hide()
        if (!onHome) {
            if (shownMoment != null) hide(requeue = true, nowMs = nowMs)
            return
        }
        while (queue.isNotEmpty() && nowMs - queue.first().second > PENDING_MS) queue.removeFirst()
        val next = queue.removeFirstOrNull() ?: return
        show(next.first, nowMs)
    }

    /** True when BACK was taken by the bar. */
    fun back(): Boolean {
        if (shownMoment == null) return false
        hide()
        return true
    }

    private fun hide(requeue: Boolean = false, nowMs: Long = 0L) {
        val m = shownMoment
        if (requeue && m != null && nowMs < until) queue.addFirst(m to nowMs)
        shownMoment = null
        banner?.hide()
    }

    private fun show(m: Moment, nowMs: Long) {
        val view = banner ?: return
        view.show(MomentText.title(m), MomentText.body(m))
        shownMoment = m
        until = nowMs + SHOW_MS
    }

    /**
     * The fifteen minutes before a kickoff, said once.
     *
     * The collector publishes a `pre_15` alert for some matches and not others - three of the six matches in the window
     * of 2026-12-05 carried one - so the file alone leaves half his matches with no warning at all. This is the same
     * line, derived from the kickoff he already has. A match the file did cover is never said twice: the published
     * alert marks the same key this reads.
     */
    private fun quarterHourBefore(card: MatchCard, nowMs: Long) {
        val kickoff = card.kickoffUtcMs
        if (kickoff <= 0L) return
        val key = PRE_KEY + card.matchKey
        if (log.fired(key)) return
        val lead = kickoff - nowMs
        // Inside the quarter hour, and still before the whistle: after it, the start alert owns this match.
        if (lead < 0L || lead > PRE_LEAD_MS) return
        val status = card.live?.status
        if (status == LiveStatus.LIVE || status == LiveStatus.FINISHED) return
        if (!settings[SettingKey.ALERT_KICKOFF]) return
        if (settings[SettingKey.ALERT_FAVOURITES_ONLY]) {
            val favourites = favouriteSlugs()
            if (card.homeSlug !in favourites && card.awaySlug !in favourites) return
        }
        val teams = listOfNotNull(card.homeNameAr, card.awayNameAr).joinToString(" - ")
        val body = listOfNotNull(teams.takeIf { it.isNotBlank() }, card.competitionAr).joinToString(" · ")
        if (postLine(key, TITLE_PRE_MATCH, body, nowMs)) log.mark(key, nowMs)
    }

    /**
     * The published alert list, posted as it arrives.
     *
     * The feed writes what happened and when: a lineup, a goal, a card, a substitution, the kickoff, the half-time
     * whistle, the fifteen minutes before it and the result. The app used to derive two of those itself from the cards
     * it already had, which meant every other kind never reached him at all. Each kind has its own switch, an unknown
     * kind is dropped rather than guessed at, and an alert already posted is never posted twice - the id is the key,
     * kept across restarts.
     *
     * Three things are refused here, and each of them was a notification he should never have received:
     *
     *  - A match that is not on his home. The alert file covers every match the collector follows; his home is the list
     *    he actually has. An alert about a match he cannot see is noise, so the card is the permission to speak.
     *  - A match that has already ended. Once the result is out, a goal, a card or a substitution from that match is
     *    history: the whistle closed the subject. The result itself is the one line a finished match still gets, once.
     *  - A moment the collector saw long ago. The file keeps a day of alerts, so a first launch after an install would
     *    otherwise put the whole day on his screen at once, including matches that finished hours before.
     *
     * [cards] are the ones the home has just read: they carry his list, the kickoff, and the live state that decides
     * whether the match is still worth a word.
     */
    fun evaluateAlerts(
        alerts: List<MatchAlert>,
        cards: List<MatchCard>,
        watching: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val favouritesOnly = settings[SettingKey.ALERT_FAVOURITES_ONLY]
        val favourites = favouriteSlugs()
        val byKey = cards.associateBy { it.matchKey }
        // Oldest first, so the shade ends up reading the match in the order it happened.
        for (a in alerts.sortedBy { it.tsUtcMs }) {
            if (!allowed(a.kind, watching)) continue
            val card = byKey[a.matchKey] ?: continue
            if (favouritesOnly && card.homeSlug !in favourites && card.awaySlug !in favourites) continue
            if (notWorthShowing(a, card, nowMs)) continue
            val key = ALERT_KEY + a.id
            if (log.fired(key)) continue
            if (postAlert(a, card)) {
                log.mark(key, nowMs)
                // The published moment closes the road the app used to take by itself, so the same whistle never
                // arrives twice: one from the file, one derived from the card a moment later.
                when (a.kind) {
                    "prematch", "prematch_15", "pre_15" -> log.mark(PRE_KEY + a.matchKey, nowMs)
                    "kickoff" -> log.mark(MatchNotifier.key(a.matchKey, MomentKind.START), nowMs)
                    "full_time" -> log.mark(MatchNotifier.key(a.matchKey, MomentKind.END), nowMs)
                }
            }
        }
    }

    /**
     * True when the moment should not reach him: it belongs to a match that is over, to a time he has already left, or
     * to a line the collector wrote so long ago that the screen has moved on.
     */
    private fun notWorthShowing(a: MatchAlert, card: MatchCard, nowMs: Long): Boolean {
        val ended = MatchNotifier.key(a.matchKey, MomentKind.END)
        val finished = card.live?.status == LiveStatus.FINISHED
        // The result is the one line a finished match still gets. Everything else about it is history.
        if (a.kind != "full_time" && (finished || log.fired(ended))) return true
        // The result has already been said, by the file or by the card: never say it a second time.
        if (a.kind == "full_time" && log.fired(ended)) return true
        // The quarter hour has already been said from the kickoff, which is where half his matches get it from.
        if (a.kind == "pre_15" || a.kind == "prematch" || a.kind == "prematch_15") {
            if (log.fired(PRE_KEY + a.matchKey)) return true
        }
        val kickoff = card.kickoffUtcMs.takeIf { it > 0L } ?: a.kickoffUtcMs ?: 0L
        if (kickoff > 0L && nowMs - kickoff > MATCH_LIFETIME_MS) return true
        // A moment the collector first saw long ago is not news any more. A lineup is stamped with the file's own build
        // time, so this alone would let yesterday's lineup through: the kickoff bound above is what stops that one.
        if (nowMs - a.tsUtcMs > FRESH_MS) return true
        return false
    }

    /** True when the settings screen has this kind switched on. An unknown kind is never shown. */
    private fun allowed(kind: String, watching: Boolean): Boolean {
        val on = when (kind) {
            "lineup" -> settings[SettingKey.ALERT_LINEUPS]
            "goal" -> settings[SettingKey.ALERT_GOALS]
            "full_time" -> settings[SettingKey.ALERT_FULLTIME]
            // The feed's own words for the two minutes around the whistle. "pre_15" is what the collector actually
            // publishes; "prematch" and "prematch_15" are the names the app was written against, kept so an older file
            // still works.
            "kickoff", "prematch", "prematch_15", "pre_15" -> settings[SettingKey.ALERT_KICKOFF]
            // Cards come in two kinds, and both were dropped for a while: the switch said "card" while the file said
            // "yellow_card" and "red_card". The half's own start is the second half.
            "card", "yellow_card", "red_card", "substitution", "half_time", "second_half" -> settings[SettingKey.ALERT_EVENTS]
            else -> false
        }
        // The while-watching switch silences the match's running moments, and never its start or its end.
        return on && (!watching || settings[SettingKey.ALERT_WHILE_WATCHING] ||
            kind == "kickoff" || kind == "full_time" || kind == "pre_15" || kind == "prematch" || kind == "prematch_15")
    }

    /** One alert as a system notification: the kind as the title, the names and the minute as the body. */
    private fun postAlert(a: MatchAlert, card: MatchCard?): Boolean {
        val home = card?.homeNameAr ?: a.homeNameAr
        val away = card?.awayNameAr ?: a.awayNameAr
        val teams = listOfNotNull(home, away).joinToString(" - ")
        val minute = a.minute?.let { "د $it" }
        val formation = listOfNotNull(a.formationHome, a.formationAway).joinToString(" / ").takeIf { it.isNotBlank() }
        val body = listOfNotNull(teams.takeIf { it.isNotBlank() }, a.competitionAr, a.playerAr, a.teamAr, minute, formation)
            .joinToString(" · ")
            .ifBlank { a.competitionAr ?: "" }
        return postLine(a.id, titleOf(a.kind), body, a.tsUtcMs)
    }

    /**
     * The notification itself. [idKey] is the stable identity of the line, so the same line replaces itself instead of
     * stacking: the id of the published alert, or the match key for a line the app derived.
     */
    private fun postLine(idKey: String, title: String, body: String, tsMs: Long): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        ensureChannel(nm)
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val pi = open?.let { PendingIntent.getActivity(context, 0, it, flags) }
        val n = Notification.Builder(context, CHANNEL)
            .setContentTitle(title)
            .setContentText(body.replace('\n', ' '))
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setSmallIcon(R.drawable.notify_match)
            .setWhen(tsMs)
            .setShowWhen(true)
            .setAutoCancel(true)
        pi?.let { n.setContentIntent(it) }
        nm.notify(idKey.hashCode(), n.build())
        lastPosted = title
        return true
    }

    /**
     * The Arabic title of each published kind. A kind with no line here is never posted: an alert the app cannot name
     * would arrive as a bare word from the feed, which is worse than no alert.
     */
    private fun titleOf(kind: String): String = when (kind) {
        "lineup" -> "تشكيل المباراة"
        "goal" -> "هدف"
        "card", "yellow_card" -> "بطاقة صفراء"
        "red_card" -> "بطاقة حمراء"
        "substitution" -> "تبديل"
        "kickoff" -> "انطلقت المباراة"
        "prematch", "prematch_15", "pre_15" -> TITLE_PRE_MATCH
        "half_time" -> "نهاية الشوط الأول"
        "second_half" -> "بداية الشوط الثاني"
        "full_time" -> "انتهت المباراة"
        else -> kind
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
            .setSmallIcon(R.drawable.notify_match)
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
        // The settings screen's kickoff switch, the same one the published kickoff alert reads.
        override val onStart: Boolean get() = settings[SettingKey.ALERT_KICKOFF]
        override val onEnd: Boolean get() = settings[SettingKey.ALERT_FULLTIME]
        override val onGoal: Boolean get() = settings[SettingKey.ALERT_GOALS]
        override val favoritesOnly: Boolean get() = settings[SettingKey.ALERT_FAVOURITES_ONLY]
        override val whileWatching: Boolean get() = settings[SettingKey.ALERT_WHILE_WATCHING]
    }

    private companion object {
        const val CHANNEL = "match_alerts"
        const val CHANNEL_NAME = "إشعارات المباريات"
        /** How long a bar stays up before the next one, if any, takes the slot. */
        const val SHOW_MS = 12_000L
        /** A moment decided while he was elsewhere waits this long for the home, then goes. */
        const val PENDING_MS = 3 * 60_000L

        /** The log's prefix for a published alert, so it can never collide with a moment's own key. */
        const val ALERT_KEY = "alert:"

        /** The log's prefix for the fifteen minutes before a kickoff, whichever road said it. */
        const val PRE_KEY = "pre:"

        const val TITLE_PRE_MATCH = "المباراة بعد ربع ساعة"

        /** How long before the kickoff the warning belongs. The file's own `pre_15` says a quarter of an hour. */
        const val PRE_LEAD_MS = 15 * 60_000L

        /**
         * How long after its kickoff a match is still the subject. Extra time and a shootout fit inside it; a match
         * that started longer ago than this is a page in the archive, and the file that still carries its goals is
         * not a reason to put them on his screen.
         */
        const val MATCH_LIFETIME_MS = 210 * 60_000L

        /**
         * How old a published moment may be and still be news. The app reads the file on every home load, so a live
         * moment arrives within a minute of being written; anything older was missed while the app was closed, and
         * the score on the card has already said it.
         */
        const val FRESH_MS = 45 * 60_000L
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
