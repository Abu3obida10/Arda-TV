package com.uobidah.madridtv.screenallmatches

import com.uobidah.madridtv.contracts.ChannelPair
import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AmPhase { NOT_STARTED, LIVE, FINISHED, UNKNOWN }

enum class AmNote { NONE, NOT_ANNOUNCED, NO_BROADCAST_INFO }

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
    val broadcastUncertain: Boolean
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
            broadcastUncertain = lines.isNotEmpty() && (card.sourceStatus == "single-source" || card.sourceStatus == "conflict")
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
        return days.flatMap { rowsFor(it, favourites, state.favouritesOnly, zone, nowMs) }
    }

    private fun pairLine(p: ChannelPair): String? {
        val ch = p.channel.trim()
        if (ch.isEmpty()) return null
        val c = p.commentator?.trim().orEmpty()
        return if (c.isEmpty()) ch else "$ch - $c"
    }
}
