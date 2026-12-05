package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.ScorerMatch
import com.uobidah.madridtv.contracts.Side

enum class LaneStatus { FRESH, LATE, NO_SCHEDULE, NEVER_RUN }

/** [noteAr] is set only when the lane is late or never ran: the app writes it as is. */
data class LaneHealth(val lane: String, val lastRunAtUtcMs: Long?, val cadenceMin: Double?, val ageMs: Long?, val status: LaneStatus, val noteAr: String?)

data class LiveHealth(val stale: Boolean, val ageMs: Long?, val paused: Boolean?, val noteAr: String?)

object FeedHealth {
    /** A lane is late when its age is over twice its cadence. No cadence means "no schedule", never late. */
    fun lanes(stamp: CycleStamp, nowMs: Long): List<LaneHealth> = stamp.lanes.map { l ->
        val run = l.lastRunAtUtcMs; val cad = l.cadenceMin
        when {
            cad == null -> LaneHealth(l.lane, run, null, run?.let { (nowMs - it).coerceAtLeast(0) }, LaneStatus.NO_SCHEDULE, null)
            run == null -> LaneHealth(l.lane, null, cad, null, LaneStatus.NEVER_RUN, null)
            else -> {
                val age = (nowMs - run).coerceAtLeast(0)
                val late = age > 2.0 * cad * 60_000.0
                LaneHealth(l.lane, run, cad, age, if (late) LaneStatus.LATE else LaneStatus.FRESH, if (late) ArabicText.staleNote(age) else null)
            }
        }
    }

    /**
     * The live path. The worker's stale_ms is how old its own source read is. Late when over [limitMs] (default two score cycles, 15 min).
     * Between fixture windows the feed is paused and nothing is claimed.
     */
    fun live(feed: LiveTickFeed, limitMs: Long = 15 * 60_000L): LiveHealth {
        val age = feed.staleMs
        if (feed.paused == true) return LiveHealth(false, age, true, null)
        if (age == null) return LiveHealth(false, null, feed.paused, null) // unknown is not called fresh or stale
        val stale = age > limitMs
        return LiveHealth(stale, age, feed.paused, if (stale) ArabicText.staleNote(age) else null)
    }
}

/** The state of a favourite fixture, read from favorites_fixtures.json only. match_live's label is never used for favourites. */
data class FavoriteState(
    val matchKey: String, val agreement: String?, val sourceCount: Int?, val sources: List<String>,
    /** False when the sources disagree, an outlier exists, or the feed's own note says something is unresolved. The host publishes no time then. */
    val kickoffSettled: Boolean,
    val note: String?, val outlier: KickoffOutlier?,
    /** The time to print when [kickoffSettled] is false, to be shown with the marker "غير مؤكد". Null when [kickoffHeld] or when no source gave a time. See [bestKnown]. */
    val bestKnownKickoffMs: Long? = null,
    /** True while an outlier source has not been re-read since: the owner's instruction is to print NO time until that read settles it (Al Ahly 2026-12-14). */
    val kickoffHeld: Boolean = false
) {
    companion object {
        /**
         * Best-known kickoff when sources disagree. Order: (1) a time more than half of all listed sources agree on (the outlier counts as one source),
         * JUDGEMENT, not measured: counting the outlier as a vote. Dropping outliers would let one wrong source move a time with no disagreement recorded.
         * (2) else the EARLIEST listed time. There is NO FilGoal tier: the schedule lane's kickoff_map (19:35Z 2026-12-04) says FilGoal kickoffs are not
         * trusted for Iraq and La Liga, and on its 5 unconfirmed rows a FilGoal tier picked the later time 3 times (60 min, 4h45, 2h late).
         * "Earliest" is a decision, not a tidy-up: for a kickoff the two errors are not equal. A time shown an hour late makes the owner miss the start
         * of the match, a time shown an hour early only makes him wait. When we do not know we err early, and the caller marks it as unconfirmed.
         * Do not change it to "latest" or "nearest".
         */
        fun bestKnown(f: FavoriteFixture): Long? {
            val times = f.kickoffSources.mapNotNull { (k, v) -> IsoTime.parse(v)?.let { k to it } }
            val outlierMs = f.kickoffOutlier?.kickoffUtcMs
            val all = times.map { it.second } + listOfNotNull(outlierMs)
            if (all.isEmpty()) return null
            val top = all.groupingBy { it }.eachCount().maxByOrNull { it.value }!!
            if (top.value * 2 > all.size) return top.key
            return all.min()
        }
        fun of(f: FavoriteFixture): FavoriteState {
            val outlier = f.kickoffOutlier
            val settled = f.kickoffAgreement == "agree" && outlier == null && f.kickoffNote.isNullOrBlank()
            return FavoriteState(f.matchKey, f.kickoffAgreement, f.kickoffSourceCount ?: f.kickoffSources.size.takeIf { it > 0 }, f.kickoffSources.keys.toList(), settled, f.kickoffNote, outlier,
                if (outlier != null && outlier.reRead != true) null else bestKnown(f), outlier != null && outlier.reRead != true)
        }
    }
}

/** Goals against the final score. Nothing is invented: a short side is reported as missing, a long side is marked UNCONFIRMED. */
data class ScorerAudit(val matchKey: String, val scoreHome: Int, val scoreAway: Int, val countedHome: Int, val countedAway: Int) {
    val missingHome get() = (scoreHome - countedHome).coerceAtLeast(0)
    val missingAway get() = (scoreAway - countedAway).coerceAtLeast(0)
    val surplusHome get() = (countedHome - scoreHome).coerceAtLeast(0)
    val surplusAway get() = (countedAway - scoreAway).coerceAtLeast(0)
    val consistent get() = missingHome + missingAway + surplusHome + surplusAway == 0

    companion object {
        fun of(m: ScorerMatch): ScorerAudit? {
            val h = m.scoreHome ?: return null; val a = m.scoreAway ?: return null
            val live = m.goals.filter { it.state != GoalState.CANCELLED }
            return ScorerAudit(m.matchKey, h, a, live.count { it.side == Side.HOME }, live.count { it.side == Side.AWAY })
        }

        /** The match with surplus goals demoted to UNCONFIRMED on the long side (goals already unconfirmed first, then latest), so no card shows more goals than the score. */
        fun applied(m: ScorerMatch): ScorerMatch {
            val au = of(m) ?: return m
            if (au.surplusHome + au.surplusAway == 0) return m
            val demote = HashSet<Goal>()
            fun take(side: Side, n: Int) { m.goals.filter { it.side == side && it.state != GoalState.CANCELLED }.sortedWith(compareByDescending<Goal> { it.state == GoalState.UNCONFIRMED }.thenByDescending { it.minute }).take(n).forEach { demote.add(it) } }
            take(Side.HOME, au.surplusHome); take(Side.AWAY, au.surplusAway)
            return m.copy(goals = m.goals.map { if (it in demote) it.copy(state = GoalState.UNCONFIRMED) else it })
        }
    }
}

object SatelliteView {
    /** What a card writes for a satellite channel: the display spelling, or null. A present-but-empty display is empty, not the raw text. */
    fun channelText(e: SatChannelEntry): String? = e.channelDisplay?.takeIf { it.isNotBlank() }

    /** Sources named stale by the publisher. Null when the file carries no freshness block at all (the host must say "unknown", not "fresh"). */
    fun staleSources(f: SatelliteFeed): List<String>? = f.staleSources
}
