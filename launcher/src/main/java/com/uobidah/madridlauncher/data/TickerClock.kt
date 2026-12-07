package com.uobidah.madridlauncher.data

import android.os.SystemClock

/**
 * The home ticker's clock.
 *
 * The owner's words: «زي نظام شغال كده في البيتحرك، كانه يتحرك كده قطر» - a train,
 * one line moving continuously across the full width - and «مش لما افتح حاجة
 * وارجع الاقيها على نفس الخبر» - leaving the home screen and coming back must not
 * park the line where he left it.
 *
 * So the line's position is a pure function of the process clock, not of how many
 * times the screen was composed or how many frames it has drawn. A return to the
 * home screen shows the line where the clock says it is.
 */
object TickerClock {

    /**
     * How fast the line travels. Readability first: at 60 dp per second a 15 sp
     * line moves about four letter-heights a second, and a headline three
     * hundred dp wide takes roughly a minute to cross a full 1920 px screen.
     * Slower would look broken; faster cannot be read at three metres.
     */
    const val SPEED_DP_PER_SEC = 60f

    /**
     * How long one headline stands at the strip's edge before the next one takes
     * its place. Long enough to read a full sentence at three metres, and the
     * strip only ever moves by whole items, so the edge never cuts a word.
     */
    const val DWELL_SECONDS = 7L

    /**
     * The clock the line reads. A lambda rather than a direct call so a test can
     * hold it still or move it and prove the line follows, which is the only way
     * to measure motion without a device.
     */
    var nowMs: () -> Long = { SystemClock.elapsedRealtime() }

    /** Process-wide start, so the line keeps its place across navigation. */
    val anchorMs: Long by lazy { nowMs() }

    /**
     * Where the line sits at [elapsedMs], given one loop of [periodPx].
     * Pure: same time in, same place out, whatever happened in between.
     */
    fun offsetPx(elapsedMs: Long, periodPx: Float, speedPxPerSec: Float): Float {
        if (periodPx <= 0f || speedPxPerSec <= 0f) return 0f
        val travelled = (elapsedMs.coerceAtLeast(0L) / 1000f) * speedPxPerSec
        return travelled % periodPx
    }

    /** Seconds for the line to travel one full loop of [periodPx]. */
    fun secondsPerLoop(periodPx: Float, speedPxPerSec: Float): Float =
        if (speedPxPerSec <= 0f) 0f else periodPx / speedPxPerSec
}
