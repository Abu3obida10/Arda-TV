package com.uobidah.madridtv

import com.uobidah.madridtv.dataprayerweather.PinnedPoint
import java.time.ZoneId

/**
 * The one zone every time on screen is drawn in: the header clock, the date block, the match cards, the day tabs,
 * the all-matches list and the details kickoff.
 *
 * It is the prayer path's own zone rather than the device's, because the two must never disagree. A cheap Android TV
 * box ships on UTC far more often than not, and on such a box a device zone reads every kickoff two hours early while
 * the prayer times, pinned to [PinnedPoint.SAQULA], stay right: the same screen would then hold two different clocks.
 * Taking the zone from the pinned point means the two cannot drift apart.
 *
 * A user who is not in Cairo will want this to be a setting rather than a constant; until that setting exists, the
 * app is a Cairo user's app and Cairo is the reference.
 */
object DisplayZone {
    val Zone: ZoneId = PinnedPoint.SAQULA.zone
}
