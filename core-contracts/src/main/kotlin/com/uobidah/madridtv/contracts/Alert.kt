package com.uobidah.madridtv.contracts

/**
 * One published match alert, as `match_alerts.json` carries it.
 *
 * [kind] is the feed's own word and is never translated here: lineup, goal, card, substitution, kickoff, half_time,
 * full_time, and whatever the collector adds next. A kind the app does not know is dropped rather than shown as a
 * generic line, so a new kind can never arrive as an unexplained notification.
 *
 * Everything except [id], [kind], [matchKey] and [tsUtcMs] is optional: the file leaves a field out when the source did
 * not publish it, and an absent field is absent on screen too.
 */
data class MatchAlert(
    val id: String,
    val kind: String,
    val matchKey: String,
    val tsUtcMs: Long,
    val minute: Int? = null,
    val teamAr: String? = null,
    val playerAr: String? = null,
    val competitionAr: String? = null,
    /** The formation line the source printed for a lineup alert, home then away, e.g. "4-2-3-1". */
    val formationHome: String? = null,
    val formationAway: String? = null,
    /**
     * The published kickoff, when the file carries one. It is what tells a live alert from a line about a match that
     * ended hours ago: the collector stamps every alert with the moment it first saw it, and for a lineup that stamp is
     * the file's own build time, so the stamp alone cannot say whether the moment is still worth a notification.
     */
    val kickoffUtcMs: Long? = null,
    /** The two clubs as the file names them. Used only when the home carries no card for this match. */
    val homeNameAr: String? = null,
    val awayNameAr: String? = null
)
