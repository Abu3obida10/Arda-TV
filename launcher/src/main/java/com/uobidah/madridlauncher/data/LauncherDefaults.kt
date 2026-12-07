package com.uobidah.madridlauncher.data

/**
 * Values the shell needs before any data source is wired. Everything here is
 * meant to be replaced by a device value at runtime; the constants are the
 * fallback, not the source of truth.
 */
object LauncherDefaults {

    /** Where the TV actually sits (from the owner). Used when no fix is available. */
    const val FALLBACK_LATITUDE: Double = 28.570406
    const val FALLBACK_LONGITUDE: Double = 30.687930

    const val TIME_ZONE: String = "Africa/Cairo"

    /**
     * The owner's teams. They sort first in the match carousel and in the match
     * screen; everyone else follows.
     */
    val FAVOURITE_TEAMS: List<String> = listOf("Al Ahly", "Real Madrid", "Manchester United")

    fun favouriteRank(teamName: String): Int {
        val index = FAVOURITE_TEAMS.indexOfFirst { it.equals(teamName, ignoreCase = true) }
        return if (index >= 0) index else FAVOURITE_TEAMS.size
    }
}
