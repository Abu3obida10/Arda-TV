package com.uobidah.madridtv

/**
 * How often the app reads the feed, decided by what the last answer actually held rather than by a fixed clock.
 *
 * A fast poll is not free: at three seconds it is about 1,200 worker requests and 1,200 Durable Object requests per hour,
 * per device, which is a real share of the free tier for a day of matches. So the fast lane exists only while a live match
 * is on a screen that draws it, and a screen that draws no live score is not read at all.
 */
object LivePoll {
    /** A live match is on screen: three seconds, because a goal should not wait a minute to be drawn. */
    const val LIVE_MS = 3_000L

    /** Nothing live: the minute the published files change on. */
    const val IDLE_MS = 60_000L

    /** Off a live-score screen: a local timer with no request behind it, so the loop resumes the moment he is back. */
    const val OFF_SCREEN_MS = 2_000L

    /** What one tick reads. [NONE] makes no request at all. */
    enum class Read { NONE, HOME, HOME_LIVE, DETAILS }

    /**
     * The read this tick makes. [onHome] and [onDetails] are the two screens that draw a live score, and [liveNow] is true
     * only when the answer already in hand holds a match in its live window. Every other screen reads nothing, so it is
     * not polled: the home is the only screen with a full pass behind it, and the details page reads the one live file.
     */
    fun read(onHome: Boolean, onDetails: Boolean, liveNow: Boolean): Read = when {
        onHome && liveNow -> Read.HOME_LIVE
        onHome -> Read.HOME
        onDetails && liveNow -> Read.DETAILS
        else -> Read.NONE
    }

    /** The delay before the next tick. Off a live-score screen this is the local timer: no request is made. */
    fun delayMs(read: Read): Long = when (read) {
        Read.NONE -> OFF_SCREEN_MS
        Read.HOME -> IDLE_MS
        Read.HOME_LIVE, Read.DETAILS -> LIVE_MS
    }
}
