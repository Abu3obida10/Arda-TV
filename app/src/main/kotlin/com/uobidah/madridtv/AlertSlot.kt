package com.uobidah.madridtv

import com.uobidah.madridtv.adhkarui.AdhkarController

/**
 * The bottom slot holds one bar at a time, and a match alert wins it. The adhkar bar covers text strips with no focus stop;
 * two bars stacked would cover the dock tiles he aims at with the remote. So while a match alert shows, the adhkar bar steps
 * aside (hidden, not retired) and comes back on the first tick after the alert is gone, if its window is still open.
 * A "missed" note that was up when an alert took the slot is not brought back: it was already marked seen.
 */
class AlertSlot(
    private val match: MatchAlerts,
    private val adhkar: AdhkarController,
) {
    fun tick(nowMs: Long, onHome: Boolean) {
        match.tick(nowMs, onHome)
        if (onHome && !match.showing) adhkar.tick(nowMs) else adhkar.suspend()
    }

    /** True when BACK was taken by a bar, so the screen behind it does not move. */
    fun back(): Boolean = if (match.back()) true else adhkar.back()
}
