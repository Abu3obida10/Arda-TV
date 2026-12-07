package com.uobidah.madridlauncher.data

import java.time.Duration
import java.time.Instant

/**
 * What the card says about the clock, and nothing more than the feed said.
 *
 * There is no derivation here on purpose. An earlier version turned kickoff into
 * a match minute by subtracting it from the current time and taking the fifteen
 * minutes of half time back off, and it called half time itself when that
 * subtraction landed between 45 and 60. That produced a confident minute the
 * feed never published, which is the worst kind of number: it looks measured.
 * The minute now comes from the feed or the card has none.
 */
object LiveClock {

    /** A tick older than this is not live, whatever the row says. */
    val STALE_AFTER: Duration = Duration.ofMinutes(3)

    /**
     * What the card should show.
     *
     * [label] is null when the card should not print a clock at all: the feed is
     * not live, or it published no minute and no phase.
     */
    data class Shown(
        val label: String?,
        val stale: Boolean = false,
    )

    /**
     * @param status the fixture's status string
     * @param feedMinute the minute the feed reports, null when it reports none
     * @param phaseAr the phase the feed names in words, null when it names none
     * @param feedAt when the tick that carried this state was generated
     * @param now the current instant, passed in so this stays a pure function
     */
    fun shown(
        status: String,
        feedMinute: Int?,
        phaseAr: String?,
        feedAt: Instant?,
        now: Instant,
    ): Shown? {
        if (status.lowercase() != "live") return null
        val fresh = feedAt != null && Duration.between(feedAt, now) <= STALE_AFTER
        val minute = feedMinute?.let { "$it\u2032" }
        // The phase owns the slot when the feed names one; the minute is what a
        // first or second half carries.
        val core = phaseAr ?: minute
        return when {
            core == null && !fresh -> Shown("مباشر · متأخر", stale = true)
            core == null -> Shown("مباشر")
            // The word stays: a bare minute in red is a number without a claim,
            // and the card must say the match is being played.
            !fresh -> Shown("مباشر · $core · متأخر", stale = true)
            else -> Shown("مباشر · $core")
        }
    }
}
