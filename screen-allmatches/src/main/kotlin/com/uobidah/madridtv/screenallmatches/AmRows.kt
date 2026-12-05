package com.uobidah.madridtv.screenallmatches

import com.uobidah.madridtv.contracts.ChannelPair
import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.contracts.Side
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AmPhase { NOT_STARTED, LIVE, FINISHED, UNKNOWN }

enum class AmNote { NONE, NOT_ANNOUNCED, NO_BROADCAST_INFO }

/**
 * One goal as a row draws it. [own] and [penalty] are the feed's own kind for the goal, drawn as a mark after the name
 * because an own goal in the scorers' line would otherwise read as a goal for the side that conceded it.
 */
data class AmScorer(val name: String, val minute: String, val own: Boolean = false, val penalty: Boolean = false)

/**
 * The goals a side scored that the feed named nobody for. One source can carry the goals and another the events
 * without names, so a side can score and still have no named scorer. [count] is the score, which is what says how many
 * there were; [minutes] holds the ones the feed did publish, earliest first and never more than the count.
 */
data class AmUnnamed(val count: Int, val minutes: List<String>)

/**
 * One match, prepared for drawing. A null field is an absent value and is drawn as absent.
 * Nothing here names the source a value came from.
 */
data class AmRow(
    val matchKey: String,
    /** The feed's day for this match, yyyy-MM-dd. */
    val date: String,
    /** HH:mm in the caller's zone, null when the kickoff is not known. */
    val timeText: String?,
    val phase: AmPhase,
    /** The live minute as published, only while live and only when the source's clock is not stale. */
    val minuteText: String?,
    val homeName: String?,
    val awayName: String?,
    val homeSlug: String?,
    val awaySlug: String?,
    val homeFavourite: Boolean,
    val awayFavourite: Boolean,
    /** Both scores or neither: a match that has not started has no score, it is not 0-0. */
    val scoreHome: Int?,
    val scoreAway: Int?,
    val competition: String?,
    val round: String?,
    /** "channel - commentator" lines, identical lines merged. */
    val broadcastLines: List<String>,
    val note: AmNote,
    /** True when the publisher says one source or a conflict stands behind the broadcast lines. */
    val broadcastUncertain: Boolean,
    /**
     * The goals each side scored, as the feed publishes them. Both empty for a match with no goals, and then the row
     * draws no scorer line at all: an empty list is never a reason to write a word of our own.
     */
    val homeScorers: List<AmScorer> = emptyList(),
    val awayScorers: List<AmScorer> = emptyList(),
    /**
     * Set only when a side scored and the feed named nobody: the count stands in for the names, so the card never shows
     * an empty slot beside a score and never reads as if that club had scored nothing.
     */
    val homeUnnamed: AmUnnamed? = null,
    val awayUnnamed: AmUnnamed? = null
) {
    /** A kickoff time with no team is not a match: with neither team name known the row is not drawn. */
    val isEmpty: Boolean get() = homeName == null && awayName == null
}

object AmRows {
    private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    fun build(card: MatchCard, favourites: Set<String>, zone: ZoneId, nowMs: Long, date: String = ""): AmRow {
        val live = card.live
        val phase = when (live?.status) {
            LiveStatus.LIVE -> AmPhase.LIVE
            LiveStatus.FINISHED -> AmPhase.FINISHED
            LiveStatus.NOT_STARTED -> AmPhase.NOT_STARTED
            // Deliberate gap for 26: a delayed match has not started, so it takes the not-started phase rather than
            // the no-data one. This list still prints its kickoff time; a delayed phase of its own is 27 work.
            LiveStatus.DELAYED -> AmPhase.NOT_STARTED
            LiveStatus.UNKNOWN, null -> AmPhase.UNKNOWN
        }
        val scoreShown = (phase == AmPhase.LIVE || phase == AmPhase.FINISHED) &&
            live?.scoreHome != null && live.scoreAway != null
        val lines = card.pairs.mapNotNull { pairLine(it) }.distinct()
        val state = card.commentatorState.shownAt(card.kickoffUtcMs, nowMs)
        val note = if (lines.isNotEmpty()) AmNote.NONE else when (state) {
            CommentatorState.NOT_ANNOUNCED_YET -> AmNote.NOT_ANNOUNCED
            CommentatorState.NO_BROADCAST_INFO -> AmNote.NO_BROADCAST_INFO
            CommentatorState.ANNOUNCED, CommentatorState.UNKNOWN -> AmNote.NONE
        }
        return AmRow(
            matchKey = card.matchKey,
            date = date,
            timeText = if (card.kickoffUtcMs > 0) timeFmt.format(Instant.ofEpochMilli(card.kickoffUtcMs).atZone(zone)) else null,
            phase = phase,
            minuteText = if (phase == AmPhase.LIVE && live?.minuteStale == false) live.minute?.takeIf { it.isNotBlank() } else null,
            homeName = card.homeNameAr?.takeIf { it.isNotBlank() },
            awayName = card.awayNameAr?.takeIf { it.isNotBlank() },
            homeSlug = card.homeSlug?.takeIf { it.isNotBlank() },
            awaySlug = card.awaySlug?.takeIf { it.isNotBlank() },
            homeFavourite = card.homeSlug != null && card.homeSlug in favourites,
            awayFavourite = card.awaySlug != null && card.awaySlug in favourites,
            scoreHome = if (scoreShown) live?.scoreHome else null,
            scoreAway = if (scoreShown) live?.scoreAway else null,
            competition = card.competitionAr?.takeIf { it.isNotBlank() },
            round = card.roundAr?.takeIf { it.isNotBlank() },
            broadcastLines = lines,
            note = note,
            broadcastUncertain = lines.isNotEmpty() && (card.sourceStatus == "single-source" || card.sourceStatus == "conflict"),
            homeScorers = scorers(card.goals, Side.HOME, if (scoreShown) live?.scoreHome else null),
            awayScorers = scorers(card.goals, Side.AWAY, if (scoreShown) live?.scoreAway else null),
            homeUnnamed = unnamed(card.goals, Side.HOME, if (scoreShown) live?.scoreHome else null),
            awayUnnamed = unnamed(card.goals, Side.AWAY, if (scoreShown) live?.scoreAway else null)
        )
    }

    /** The day's rows in kickoff order; with [favouritesOnly] only matches that include a favourite slug. */
    fun rowsFor(day: MatchDay?, favourites: Set<String>, favouritesOnly: Boolean, zone: ZoneId, nowMs: Long): List<AmRow> {
        if (day == null) return emptyList()
        return day.cards
            .sortedWith(compareBy<MatchCard> { it.kickoffUtcMs }.thenBy { it.matchKey })
            .map { build(it, favourites, zone, nowMs, day.date) }
            .filter { !it.isEmpty }
            .filter { !favouritesOnly || it.homeFavourite || it.awayFavourite }
    }

    /** The rows a tab shows: one day, or for the schedule every listed day in date order. */
    fun rowsForTab(state: AmState, favourites: Set<String>, zone: ZoneId, nowMs: Long): List<AmRow> {
        val date = AmController.dateFor(state.tab, state.today)
        val days = if (state.tab == AmTab.SCHEDULE) state.days.sortedBy { it.date } else state.days.filter { it.date == date }
        val rows = days.flatMap { rowsFor(it, favourites, state.favouritesOnly, zone, nowMs) }
        // What is happening now comes first on today. A live match at its kickoff position can sit below the fold
        // behind three finished ones, which is the screen hiding the only thing that is happening. This is display
        // order only: the publisher's order is untouched inside each group, because sortedWith is stable.
        return if (state.tab == AmTab.TODAY) rows.sortedWith(compareByDescending { it.phase == AmPhase.LIVE }) else rows
    }

    /**
     * One side's goals from the card's own goal rows. The side is the row's own side and nothing else: the match's
     * home side is the home side here whatever club the viewer follows, so a goal cannot be moved to the other name.
     *
     * A goal the feed marked disallowed is not a goal and is not drawn. A goal whose side is unknown is never placed on
     * a side, because a name under the wrong club is worse than a missing name. A row the feed repeated shows once:
     * (name, minute) identifies a goal. The minute is the published one, with the added time when the feed gives it.
     *
     * The score is what says how many goals a side scored; the feed only says who and when. So [cap] holds the side at
     * its own score, earliest minute first, and the surplus rows a dirty feed repeats are not drawn: two names under a
     * 0-1 score would read as our mistake. A side with fewer names than goals is left short, never padded.
     */
    private fun scorers(goals: List<Goal>, side: Side, cap: Int?): List<AmScorer> {
        val kept = goals
            .filter { it.side == side && it.state != GoalState.CANCELLED && it.playerNameAr.isNotBlank() }
            .distinctBy { it.playerNameAr to it.minute }
            .sortedBy { it.minute }
            .let { if (cap == null) it else it.take(cap.coerceAtLeast(0)) }
        return kept.map { g ->
            AmScorer(g.playerNameAr, minuteText(g), own = g.type == "own" || g.type == "own_goal", penalty = g.type == "penalty")
        }
    }

    /**
     * A side that scored with no name to put on it. The score is the count: a feed that published three rows for a side
     * that scored two does not get to say three, and a feed that published no rows at all still leaves the goals the
     * club did score. The minutes are the ones it published for those unnamed goals, capped at the count.
     *
     * The count is what the score says beyond the names that side already carries: a side whose goals are all named has
     * nothing left to count, so it draws its names and no count at all. Only the goals the names do not cover are
     * counted, which is the same arithmetic the names line uses from the other end.
     */
    private fun unnamed(goals: List<Goal>, side: Side, score: Int?): AmUnnamed? {
        if (score == null || score <= 0) return null
        val named = goals
            .filter { it.side == side && it.state != GoalState.CANCELLED && it.playerNameAr.isNotBlank() }
            .distinctBy { it.playerNameAr to it.minute }
            .count()
        val rest = score - named
        if (rest <= 0) return null
        val minutes = goals
            .filter { it.side == side && it.state != GoalState.CANCELLED && it.playerNameAr.isBlank() }
            .sortedBy { it.minute }
            .map { minuteText(it) }
            .distinct()
            .take(rest)
        return AmUnnamed(rest, minutes)
    }

    private fun minuteText(g: Goal): String =
        g.added?.takeIf { it > 0 }?.let { "${g.minute}+$it" } ?: "${g.minute}"

    private fun pairLine(p: ChannelPair): String? {
        val ch = p.channel.trim()
        if (ch.isEmpty()) return null
        val c = p.commentator?.trim().orEmpty()
        return if (c.isEmpty()) ch else "$ch - $c"
    }
}
