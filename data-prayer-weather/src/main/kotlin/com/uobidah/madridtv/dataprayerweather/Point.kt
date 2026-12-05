package com.uobidah.madridtv.dataprayerweather

import java.time.ZoneId

/** The pinned point. Prayer times and weather are for this point only. */
data class PinnedPoint(val latitude: Double, val longitude: Double, val zone: ZoneId) {
    companion object {
        /** Saqula, Beni Mazar, Minya: the point pinned in the 83 app. */
        val SAQULA = PinnedPoint(28.570279, 30.687967, ZoneId.of("Africa/Cairo"))
    }
}
