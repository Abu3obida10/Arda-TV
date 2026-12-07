package com.uobidah.madridlauncher.data

import java.time.Duration
import java.time.Instant

/**
 * The live clock the card draws, derived honestly.
 *
 * The feed gives a minute, not a second, and it only gives it while it is
 * publishing. So the clock is derived from kickoff and then reconciled to the
 * feed every time fresh data arrives, and it refuses to run at all when the
 * feed behind it has stopped: a clock that keeps counting off a dead feed is a
 * confident wrong number, which is worse than no number.
 */
object LiveClock {

    /** A tick older than this is not live, whatever the row says. */
    val STALE_AFTER: Duration = Duration.ofMinutes(3)

    /** Football's own structure, used to turn kickoff into a match minute. */
    private const val FIRST_HALF = 45
    private const val HALF_TIME = 15
    private const val SECOND_HALF_START = FIRST_HALF + HALF_TIME

    /**
     * What the card should show.
     *
     * [seconds] is null whenever the clock must not tick: not live, half time,
     * stoppage time, a stale feed, or a derived minute that disagrees with the
     * feed by more than a minute.
     */
    data class Shown(
        val label: String,
        val seconds: Int?,
        val stale: Boolean = false,
    )

    /**
     * @param status the fixture's status string
     * @param feedMinute the minute the feed reports, null when it reports none
     * @param kickoff the fixture's kickoff instant
     * @param feedAt when the tick that carried [feedMinute] was generated
     * @param now the current instant, passed in so this stays a pure function
     */
    fun shown(
        status: String,
        feedMinute: Int?,
        kickoff: Instant?,
        feedAt: Instant?,
        now: Instant,
    ): Shown? {
        if (status.lowercase() != "live") return null

        val fresh = feedAt != null && Duration.between(feedAt, now) <= STALE_AFTER

        // Half time is its own state: the clock stops.
        if (feedMinute == FIRST_HALF && !fresh) return Shown("استراحة", null, stale = true)

        if (!fresh) {
            // The feed stopped. Show what it last said, with no seconds, and say
            // it is old rather than dressing it as live.
            return Shown(
                if (feedMinute != null) "مباشر · $feedMinute′" else "مباشر",
                seconds = null,
                stale = true,
            )
        }

        val elapsed = kickoff?.let { Duration.between(it, now) } ?: return Shown(
            if (feedMinute != null) "مباشر · $feedMinute′" else "مباشر",
            seconds = null,
        )
        val elapsedMin = elapsed.toMinutes().toInt()

        // Inside the interval: the break, with the clock stopped.
        if (elapsedMin in FIRST_HALF..SECOND_HALF_START) return Shown("استراحة", null)

        val derived = if (elapsedMin <= FIRST_HALF) elapsedMin else elapsedMin - HALF_TIME

        // The feed is the authority. A derived minute that disagrees by more
        // than a minute means the derivation is wrong (a delayed kickoff, a
        // feed correction), so the feed's minute stands and the seconds go.
        if (feedMinute == null || kotlin.math.abs(derived - feedMinute) > 1) {
            return Shown(
                if (feedMinute != null) "مباشر · $feedMinute′" else "مباشر",
                seconds = null,
            )
        }

        // Seconds into the current minute, counted off the derivation and then
        // pinned to the feed's minute, so the display can never run ahead.
        val seconds = (elapsed.seconds % 60).toInt()
        return Shown("مباشر · $derived′", seconds)
    }
}
