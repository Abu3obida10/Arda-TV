package com.uobidah.madridtv.matchnotifications

import com.uobidah.madridtv.contracts.Side

/** The words of a moment, shared by the on-screen banner and the system notification so the two never disagree. */
object MomentText {
    fun title(m: Moment): String = when (m.kind) {
        MomentKind.START -> if (m.lateByMinutes != null) "انطلقت المباراة" else "انطلقت المباراة الآن"
        MomentKind.END -> "انتهت المباراة"
        MomentKind.GOAL -> scoringTeam(m)?.let { "هدف لـ$it" } ?: "هدف"
    }

    /** The side the last confirmed goal belongs to, as the card prints it. Null when the feed left the side unknown. */
    fun scoringTeam(m: Moment): String? = m.goals.lastOrNull()?.let { g ->
        when (g.side) {
            Side.HOME -> m.homeAr
            Side.AWAY -> m.awayAr
            else -> null
        }
    }

    fun minutes(n: Int): String = when {
        n == 1 -> "دقيقة"
        n == 2 -> "دقيقتين"
        n in 3..10 -> "$n دقائق"
        else -> "$n دقيقة"
    }

    fun lateLine(minutes: Int): String = "متأخرة ${minutes(minutes)} عن موعدها"

    /** Score line, left to right as digits: home first. Null when the feed carries no score. */
    fun score(m: Moment): String? =
        if (m.scoreHome != null && m.scoreAway != null) "${m.homeAr} ${m.scoreHome} - ${m.scoreAway} ${m.awayAr}" else null

    fun body(m: Moment): String = when {
        // A goal carries what the feed knows and nothing else: the scorer when it named one, the minute when it printed
        // one, and the score as it stands. A line with none of them falls back to the two names, never to an empty body.
        m.kind == MomentKind.GOAL -> listOfNotNull(m.lastScorerAr, m.minuteAr, score(m)).joinToString(" · ")
            .ifBlank { "${m.homeAr} - ${m.awayAr}" }
        m.kind == MomentKind.END -> score(m) ?: "${m.homeAr} - ${m.awayAr}"
        m.lateByMinutes != null -> "${m.homeAr} - ${m.awayAr}\n" + lateLine(m.lateByMinutes)
        else -> "${m.homeAr} - ${m.awayAr}"
    }
}
