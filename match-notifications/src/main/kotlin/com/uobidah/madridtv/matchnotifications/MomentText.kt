package com.uobidah.madridtv.matchnotifications

/** The words of a moment, shared by the on-screen banner and the system notification so the two never disagree. */
object MomentText {
    fun title(m: Moment): String = when (m.kind) {
        MomentKind.START -> if (m.lateByMinutes != null) "بدأت المباراة" else "بدأت المباراة الآن"
        MomentKind.END -> "انتهت المباراة"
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
        m.kind == MomentKind.END -> score(m) ?: "${m.homeAr} - ${m.awayAr}"
        m.lateByMinutes != null -> "${m.homeAr} - ${m.awayAr}\n" + lateLine(m.lateByMinutes)
        else -> "${m.homeAr} - ${m.awayAr}"
    }
}
