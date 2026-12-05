package com.uobidah.madridtv.island

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import java.time.Instant
import java.time.ZoneId

/**
 * The live-score lane. Only his teams: a card counts when one of its slugs is in the favourites. A cached copy older
 * than [OFFLINE_AFTER_MS], or a failed refresh with a last good copy, is shown as the last score with the offline
 * marker; a failure with nothing to fall back on is absent.
 */
object ScoreLane {
    const val OFFLINE_AFTER_MS = 5L * 60_000L

    /** A match cached as live is not shown forever: past this much after kickoff the last score is no longer news. */
    const val MAX_LIVE_SPAN_MS = 3L * 3_600_000L + 30L * 60_000L

    /**
     * HH:mm written by hand. A pattern formatter takes its digits from the device locale, and on Android an Arabic
     * locale hands back Arabic-Indic digits: the lane would print Arabic-Indic where the launcher shows Latin digits
     * everywhere. The home had the same class of defect and it cost him a build.
     */
    private fun hhmm(ms: Long, zone: ZoneId): String {
        val t = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime()
        return two(t.hour) + ":" + two(t.minute)
    }

    private fun two(v: Int): String = if (v < 10) "0" + v else v.toString()

    fun isFavourite(c: MatchCard, favourites: Set<String>): Boolean =
        (c.homeSlug != null && c.homeSlug in favourites) || (c.awaySlug != null && c.awaySlug in favourites)

    fun state(result: DataResult<List<MatchCard>>?, favourites: Set<String>, nowMs: Long, zone: ZoneId): IslandState.LiveScore? {
        result ?: return null
        val (cards, offline) = when (result) {
            is DataResult.Ok -> result.value to (result.servedFromCache && result.ageMs >= OFFLINE_AFTER_MS)
            is DataResult.Failure -> (result.fallback?.value ?: return null) to true
        }
        val card = cards.firstOrNull { c ->
            val l = c.live
            isFavourite(c, favourites) && l != null && l.status == LiveStatus.LIVE && l.scoreHome != null && l.scoreAway != null &&
                nowMs - l.kickoffUtcMs <= MAX_LIVE_SPAN_MS
        } ?: return null
        val l = card.live!!
        val read = l.readAtMs.takeIf { it > 0 }
        return IslandState.LiveScore(
            matchKey = card.matchKey,
            homeName = card.homeNameAr ?: l.homeAr,
            awayName = card.awayNameAr ?: l.awayAr,
            scoreHome = l.scoreHome!!,
            scoreAway = l.scoreAway!!,
            // a minute the source prints for a period the match has left is withheld, never repaired
            minute = if (offline || l.minuteStale) null else l.minute?.takeIf { it.isNotBlank() },
            competition = card.competitionAr ?: l.competitionAr,
            offline = offline,
            lastReadText = if (offline) read?.let { hhmm(it, zone) } else null
        )
    }
}
