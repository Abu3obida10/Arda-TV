package com.uobidah.madridlauncher.data

import java.time.Instant
import java.time.ZoneId

/**
 * Which fixtures the three home cards show.
 *
 * Two rules, both his, and the second one replaces "nearest match in time"
 * because that rule put three finished matches from last week under his three
 * clubs: nearest in time is not the same as next to happen.
 *
 * 1. His clubs hold the cards before any other fixture.
 * 2. A card is filled by a match still to come, in this order: in progress,
 *    then today's not-yet-started, then that club's next upcoming fixture.
 *    A finished match never holds a card, and a club with nothing ahead of it
 *    gives its slot to the next fixture in the feed rather than to an old
 *    result.
 */
object HomeCards {

    /** His day is the one the screen is in, not UTC's. */
    val ZONE: ZoneId = ZoneId.of("Africa/Cairo")

    /**
     * Ordering only. What is followed comes from the centre as a `followed`
     * flag with a reason and evidence; this file does not keep a club list and
     * does not match names, because a name is exactly what four different
     * clubs called الأهلي have in common.
     */
    fun rank(m: MatchInfo, now: Instant, zone: ZoneId = ZONE): Int? {
        // A called-off fixture is not an upcoming one: it keeps its date, and it
        // belongs in all-matches with مؤجلة, not on a home card.
        if (m.isPostponed) return null
        val today = now.atZone(zone).toLocalDate()
        val kick = m.kickoff
        val kickDay = kick?.atZone(zone)?.toLocalDate()
        val code = m.status.trim().uppercase()
        val live = code in setOf("LIVE", "HT", "1H", "2H", "ET", "P")
        val over = code in setOf("FT", "AET", "PEN", "FINISHED")
        return when {
            live -> 0
            kick != null && kickDay == today && kick.isAfter(now) -> 1
            kick != null && kick.isAfter(now) -> 2
            kick == null && !over -> 3
            else -> null
        }
    }

    fun select(
        matches: List<MatchInfo>,
        limit: Int = 3,
        now: Instant = Instant.now(),
        zone: ZoneId = ZONE,
    ): List<MatchInfo> {
        if (matches.isEmpty() || limit <= 0) return emptyList()
        // A row the centre hid stays out of the cards; a row that carries no flag
        // at all is kept, because silence is not a "no".
        val open = matches.filter { it.followed != false }
            .mapNotNull { m -> rank(m, now, zone)?.let { m to it } }
        if (open.isEmpty()) return emptyList()
        return open.sortedWith(
            compareBy(
                // His clubs take the first cards: the centre names a favourite,
                // the client does not guess which الأهلي he means.
                { if (it.first.followReason == "favourite") 0 else 1 },
                { it.second },
                { it.first.kickoff ?: Instant.MAX },
            ),
        ).map { it.first }.take(limit)
    }
}
