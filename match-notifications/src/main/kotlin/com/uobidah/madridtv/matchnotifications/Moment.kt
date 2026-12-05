package com.uobidah.madridtv.matchnotifications

import com.uobidah.madridtv.contracts.Goal

enum class MomentKind { START, END, GOAL }

/**
 * One start or end alert. Everything the banner shows comes from here, so the banner and the system notification
 * never disagree and neither of them reaches into the feed itself.
 *
 * Everything that can be unknown is null and the view leaves it out: no score means no score figure, no minute
 * means no minute, no competition means no competition line. Nothing is invented, and no source is ever named.
 */
data class Moment(
    val key: String,
    val kind: MomentKind,
    val matchKey: String,
    val homeAr: String,
    val awayAr: String,
    val competitionAr: String?,
    /** The round as the bundle prints it, e.g. دور الـ16. Null when the bundle has none. */
    val roundAr: String? = null,
    /** The slug of each side. The club logo is derived from it; null only when the bundle carries no slug. */
    val homeSlug: String? = null,
    val awaySlug: String? = null,
    /** The published kickoff. A start alert shows this as its prominent figure. */
    val kickoffUtcMs: Long = 0L,
    /** Start only: whole minutes between the published kickoff and the start the feed confirmed. Null when on time. */
    val lateByMinutes: Int? = null,
    /** End only. Null when the feed carries no score. */
    val scoreHome: Int? = null,
    val scoreAway: Int? = null,
    /** The minute the feed printed when the moment was decided, null when it printed none or the print was stale. */
    val minuteAr: String? = null,
    /** Confirmed goals of the match, in the feed's order. Empty when the feed knows none. */
    val goals: List<Goal> = emptyList(),
    /**
     * Assister of the last confirmed goal. No source in the bundle publishes an assister per goal, so this is null
     * today and the view must treat it as absent rather than leave a slot waiting. It is here so the views bind it
     * once a source carries one.
     */
    val assisterNameAr: String? = null
) {
    /** Scorer of the last confirmed goal, or null when the feed knows none. A cancelled goal never shows a scorer. */
    val lastScorerAr: String? get() = goals.lastOrNull()?.playerNameAr
}

/** What the settings screen stores for these alerts. Each switch off means no alert of that kind on any surface. */
interface NotificationSettings {
    /** Master switch for match alerts. */
    val enabled: Boolean
    val onStart: Boolean
    val onEnd: Boolean
    /** A goal, once per confirmed goal. The settings screen promises this one as "إشعار عند كل هدف". */
    val onGoal: Boolean
    val favoritesOnly: Boolean
    /** Announce while a stream is full screen. Off: he is already watching, so stay quiet. */
    val whileWatching: Boolean
}

data class FixedNotificationSettings(
    override val enabled: Boolean = true,
    override val onStart: Boolean = true,
    override val onEnd: Boolean = true,
    override val onGoal: Boolean = true,
    override val favoritesOnly: Boolean = false,
    override val whileWatching: Boolean = false
) : NotificationSettings

/** Remembers which moment was decided, so a restart or a second poll never repeats one. The app persists it. */
interface MomentLog {
    fun fired(key: String): Boolean
    fun mark(key: String, nowMs: Long)
}

class MemoryMomentLog : MomentLog {
    private val m = HashMap<String, Long>()
    override fun fired(key: String) = key in m
    override fun mark(key: String, nowMs: Long) { m[key] = nowMs }
}
