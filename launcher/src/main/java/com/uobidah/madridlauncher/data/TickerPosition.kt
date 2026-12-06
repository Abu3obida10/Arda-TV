package com.uobidah.madridlauncher.data

import android.os.SystemClock

/**
 * Where the home ticker stands.
 *
 * The owner's rule: the ticker keeps moving on its own clock. Coming back to
 * the home screen must show the headline whose time it is now, a step or more
 * ahead of the one last seen, never the same one frozen and never back at the
 * first. So the position is a pure function of elapsed time, not of how many
 * times the screen was rebuilt.
 */
class TickerPosition(
    private val anchorMs: Long,
    private val stepMs: Long = STEP_MS,
) {

    /** Index to show at [elapsedMs] for a list of [count] headlines. */
    fun indexAt(elapsedMs: Long, count: Int): Int {
        if (count <= 0) return 0
        val steps = (elapsedMs - anchorMs).coerceAtLeast(0) / stepMs
        return (steps % count).toInt()
    }

    companion object {
        const val STEP_MS = 10_000L

        /** Process-wide position: one clock for the whole launcher session. */
        val shared: TickerPosition by lazy { TickerPosition(SystemClock.elapsedRealtime()) }
    }
}
