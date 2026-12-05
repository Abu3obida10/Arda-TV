package com.uobidah.madridtv.matchnotifications

import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.LiveScore
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard

/**
 * Decides which start and end banners are due. Pure: the clock, the bundle, the live file and the screen state are
 * handed in, so every rule is a plain unit test. Call [evaluate] on a one-second tick; it is cheap and keeps no timer
 * per match, so a TV that was off and wakes up still says the right thing.
 *
 *  - Timing: the published kickoff in the bundle. The live status says whether it really began.
 *  - Scope: a match the bundle carries (his tournaments), and with favourites-only on, one of his teams.
 *  - Once: a decided moment is marked in [log]; it never fires again, even after a restart or while held back.
 */
class MatchNotifier(
    private val settings: NotificationSettings,
    private val log: MomentLog,
    /** Status seen on the previous evaluation, to tell a real LIVE -> FINISHED from a match first seen finished. */
    private val seen: MutableMap<String, LiveStatus> = HashMap(),
    /** Confirmed goals seen on the previous evaluation, so a goal is announced once and a first sight announces none. */
    private val seenGoals: MutableMap<String, Int> = HashMap()
) {
    fun evaluate(
        cards: List<MatchCard>,
        live: List<LiveScore>,
        favouriteSlugs: Set<String>,
        nowMs: Long,
        watching: Boolean
    ): List<Moment> {
        val liveByKey = live.associateBy { it.matchKey }
        val out = ArrayList<Moment>()
        for (card in cards.sortedBy { it.kickoffUtcMs }) {
            val row = liveByKey[card.matchKey]
            val status = row?.status ?: card.live?.status
            val before = seen[card.matchKey]
            if (status != null) seen[card.matchKey] = status
            if (!settings.enabled || !inScope(card, favouriteSlugs)) continue
            val home = card.homeNameAr ?: row?.homeAr ?: card.live?.homeAr ?: continue
            val away = card.awayNameAr ?: row?.awayAr ?: card.live?.awayAr ?: continue
            val comp = card.competitionAr ?: row?.competitionAr ?: card.live?.competitionAr

            startFor(card, status, before, nowMs)?.let { late ->
                val k = key(card.matchKey, MomentKind.START)
                log.mark(k, nowMs)
                if (speakNow(watching)) out += moment(k, MomentKind.START, card, home, away, comp,
                    lateByMinutes = late.takeIf { it > 0 }, minuteAr = minuteOf(row), goals = confirmedGoals(card))
            }
            // A goal: each new confirmed goal of a match in scope, once. The first sight of a match records its count and
            // says nothing, so opening the app on a match already at 3-0 does not announce three goals at once; after
            // that, a poll that finds two new goals is still one alert, for the latest one.
            if (settings.onGoal) {
                val confirmed = confirmedGoals(card)
                // The count is the score the lane publishes, not the goal rows: match_center is stale or empty for a live
                // match often enough that a card at 3-0 can carry no goal rows at all, and the alert would never fire.
                // The rows are the fallback for a row that has no score yet.
                val score = row ?: card.live
                val total = if (score?.scoreHome != null && score.scoreAway != null) score.scoreHome!! + score.scoreAway!! else null
                val count = total ?: confirmed.size
                val beforeCount = seenGoals.put(card.matchKey, count)
                if (beforeCount != null && count > beforeCount) {
                    val k = goalKey(card.matchKey, count)
                    if (!log.fired(k)) {
                        log.mark(k, nowMs)
                        if (speakNow(watching)) out += moment(
                            k, MomentKind.GOAL, card, home, away, comp,
                            scoreHome = score?.scoreHome,
                            scoreAway = score?.scoreAway,
                            minuteAr = minuteOf(score),
                            goals = confirmed
                        )
                    }
                }
            }
            if (endDue(card, status, before, nowMs)) {
                val k = key(card.matchKey, MomentKind.END)
                log.mark(k, nowMs)
                val r = row ?: card.live
                if (speakNow(watching)) out += moment(k, MomentKind.END, card, home, away, comp,
                    scoreHome = r?.scoreHome, scoreAway = r?.scoreAway, minuteAr = minuteOf(r), goals = confirmedGoals(card))
            }
        }
        return out
    }

    /** One alert, carrying everything the banner needs: both sides, both slugs, the kickoff, the score, the goals. */
    private fun moment(
        key: String,
        kind: MomentKind,
        card: MatchCard,
        home: String,
        away: String,
        comp: String?,
        lateByMinutes: Int? = null,
        scoreHome: Int? = null,
        scoreAway: Int? = null,
        minuteAr: String? = null,
        goals: List<Goal> = emptyList()
    ) = Moment(
        key = key,
        kind = kind,
        matchKey = card.matchKey,
        homeAr = home,
        awayAr = away,
        competitionAr = comp,
        roundAr = card.roundAr,
        homeSlug = card.homeSlug,
        awaySlug = card.awaySlug,
        kickoffUtcMs = card.kickoffUtcMs,
        lateByMinutes = lateByMinutes,
        scoreHome = scoreHome,
        scoreAway = scoreAway,
        minuteAr = minuteAr,
        goals = goals
    )

    /** The printed minute, withheld when the source still prints a period the match has already left. */
    private fun minuteOf(row: LiveScore?): String? = row?.takeIf { !it.minuteStale }?.minute

    /** Only confirmed goals are shown. A cancelled or unconfirmed goal is never presented as a fact. */
    private fun confirmedGoals(card: MatchCard): List<Goal> = card.goals.filter { it.state == GoalState.CONFIRMED }

    /** Null: no start now. Otherwise the lateness in whole minutes, 0 when on time (inside [LATE_GRACE_MS]). */
    private fun startFor(card: MatchCard, status: LiveStatus?, before: LiveStatus?, nowMs: Long): Int? {
        if (!settings.onStart || card.kickoffUtcMs <= 0L) return null
        val key = key(card.matchKey, MomentKind.START)
        if (log.fired(key)) return null
        val late = nowMs - card.kickoffUtcMs
        val early = late < 0L
        // the feed saw it begin ahead of the published time: that is a real start, announce it on time
        if (early) return if (status == LiveStatus.LIVE && before == LiveStatus.NOT_STARTED) 0 else null
        if (status == LiveStatus.FINISHED || late > START_WINDOW_MS) { log.mark(key, nowMs); return null }
        // the feed still says not started: the kickoff slipped, the clock is stale, say nothing yet
        if (status == LiveStatus.NOT_STARTED) return null
        return if (late > LATE_GRACE_MS) (late / 60_000L).toInt() else 0
    }

    /**
     * The final result is due once. Seen live a moment ago in this process is the plain case; the other is a restart
     * between the last goal and the whistle, which must not swallow the result. A match cannot have ended sooner than
     * [RECENT_END_MIN_MS] after its kickoff, and one that kicked off longer ago than [RECENT_END_MAX_MS] is history rather
     * than a result he is waiting for, so those two bounds are what "just finished" means here.
     */
    private fun endDue(card: MatchCard, status: LiveStatus?, before: LiveStatus?, nowMs: Long): Boolean {
        if (!settings.onEnd || status != LiveStatus.FINISHED) return false
        if (log.fired(key(card.matchKey, MomentKind.END))) return false
        if (before == LiveStatus.LIVE) return true
        if (card.kickoffUtcMs <= 0L) return false
        val sinceKick = nowMs - card.kickoffUtcMs
        return sinceKick >= RECENT_END_MIN_MS && sinceKick <= RECENT_END_MAX_MS
    }

    private fun inScope(card: MatchCard, fav: Set<String>): Boolean =
        !settings.favoritesOnly || card.homeSlug in fav || card.awaySlug in fav

    private fun speakNow(watching: Boolean) = settings.whileWatching || !watching

    companion object {
        /** A start is announced at most this long after the published kickoff; past it the scoreboard already says so. */
        const val START_WINDOW_MS = 20 * 60_000L
        /** Lateness still read as "now". */
        const val LATE_GRACE_MS = 2 * 60_000L

        /** No match finishes sooner than this after its kickoff, so a finished row before it is not a result. */
        const val RECENT_END_MIN_MS = 90 * 60_000L

        /** Past this, a finished match is history: the alert is for a result he is waiting on, not for the archive. */
        const val RECENT_END_MAX_MS = 165 * 60_000L

        fun key(matchKey: String, kind: MomentKind) = "$matchKey|${kind.name}"

        /** A goal's own key carries the count, so the third goal is never confused with the second. */
        fun goalKey(matchKey: String, count: Int) = "$matchKey|${MomentKind.GOAL.name}|$count"
    }
}
