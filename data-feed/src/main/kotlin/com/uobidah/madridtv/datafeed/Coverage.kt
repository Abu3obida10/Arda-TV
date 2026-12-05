package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.BroadcastRow

/** Matches of one date (the row's own date field) and how many carry a match-specific value. Counts only, no percentages. */
data class DayCoverage(val date: String, val matches: Int, val withChannel: Int, val withCommentator: Int, val channelConfirmed: Int)

/** A competition that had channels recently and has none now on matches that start soon. */
data class QuietCompetition(val competition: String, val baselineMatches: Int, val baselineWithChannel: Int, val upcomingMatches: Int, val upcomingWithChannel: Int)

/** A source label that named channels on earlier days and names none on the days that matter now. */
data class QuietSource(val sourceLabel: String, val baselineDays: Int, val baselineMatches: Int, val recentMatches: Int)

object Coverage {
    private fun hasChannel(r: BroadcastRow) = r.pairs.any { it.channel.isNotBlank() }

    fun perDay(rows: List<BroadcastRow>): List<DayCoverage> = rows.groupBy { it.date }.toSortedMap().map { (d, rs) ->
        DayCoverage(d, rs.size, rs.count(::hasChannel), rs.count { r -> r.pairs.any { !it.commentator.isNullOrBlank() } }, rs.count { hasChannel(it) && it.status == "confirmed" })
    }

    /**
     * Quiet competitions. Baseline = matches that started in [baselineFrom, now). Upcoming = matches starting in [now, now + horizon).
     * A competition is quiet when the baseline had at least [minBaseline] matches and more than half had a channel,
     * and at least [minUpcoming] upcoming matches have no channel at all. Competitions with a thin baseline are never called quiet.
     */
    fun quietCompetitions(rows: List<BroadcastRow>, nowMs: Long, baselineDays: Int = 3, horizonHours: Int = 48, minBaseline: Int = 3, minUpcoming: Int = 2): List<QuietCompetition> {
        val from = nowMs - baselineDays * 86_400_000L; val to = nowMs + horizonHours * 3_600_000L
        return rows.filter { it.competitionAr != null }.groupBy { it.competitionAr!! }.mapNotNull { (c, rs) ->
            val base = rs.filter { it.kickoffUtcMs in from until nowMs }; val up = rs.filter { it.kickoffUtcMs in nowMs until to }
            val bc = base.count(::hasChannel); val uc = up.count(::hasChannel)
            if (base.size >= minBaseline && bc * 2 > base.size && up.size >= minUpcoming && uc == 0) QuietCompetition(c, base.size, bc, up.size, uc) else null
        }.sortedBy { it.competition }
    }

    /**
     * Quiet sources by pair sourceLabel. Baseline days: the [baselineDays] before the last [recentDays] ending at now. A label seen on at least
     * [minBaselineMatches] matches in the baseline on at least 2 distinct dates and on none of the recent matches is quiet.
     * Only the first source of each pair is visible to the app, so this is a lower-bound signal, not an audit.
     */
    fun quietSources(rows: List<BroadcastRow>, nowMs: Long, baselineDays: Int = 3, recentDays: Int = 1, minBaselineMatches: Int = 3): List<QuietSource> {
        val recentFrom = nowMs - recentDays * 86_400_000L; val baseFrom = recentFrom - baselineDays * 86_400_000L
        fun labels(r: BroadcastRow) = r.pairs.mapNotNull { it.sourceLabel?.lowercase()?.trim()?.takeIf(String::isNotEmpty) }.toSet()
        val base = rows.filter { it.kickoffUtcMs in baseFrom until recentFrom }; val recent = rows.filter { it.kickoffUtcMs in recentFrom..nowMs }
        val seenRecent = recent.flatMap { labels(it) }.toSet()
        if (recent.isEmpty()) return emptyList()
        return base.flatMap { r -> labels(r).map { it to r } }.groupBy({ it.first }, { it.second }).mapNotNull { (l, rs) ->
            if (l !in seenRecent && rs.size >= minBaselineMatches && rs.map { it.date }.toSet().size >= 2) QuietSource(l, rs.map { it.date }.toSet().size, rs.size, 0) else null
        }.sortedBy { it.sourceLabel }
    }
}

/** The label a card may show for a channel-source status. Only one narrow rule: two MBC outlets are one broadcaster, not a conflict. Everything else stays as published. */
object ChannelStatusView {
    const val SAME_BROADCASTER = "same_broadcaster_two_outlets"
    fun label(r: BroadcastRow): String {
        if (r.status != "conflict") return r.status
        val ch = r.pairs.map { it.channel.trim() }.filter { it.isNotEmpty() }.distinct()
        return if (ch.size >= 2 && ch.all { it.startsWith("MBC", ignoreCase = true) }) SAME_BROADCASTER else r.status
    }
}
