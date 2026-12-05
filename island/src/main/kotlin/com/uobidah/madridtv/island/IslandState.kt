package com.uobidah.madridtv.island

/**
 * What the island shows, fully resolved. A null field is absent data and the view skips it: no placeholder, no dash,
 * no source name. Lanes are listed in priority order, highest first.
 */
sealed interface IslandState {
    /** A goal by one of his teams, shown for a moment. [scorer] and [minute] are null when the feed has not said. */
    data class Goal(
        val matchKey: String,
        val homeName: String,
        val awayName: String,
        val scoreHome: Int,
        val scoreAway: Int,
        val scoringTeamName: String,
        val scorer: String?,
        val minute: String?,
        val untilMs: Long
    ) : IslandState

    /** Kickoff or full time, shown for a moment like a goal. The score is null at kickoff when the feed has none. */
    data class Moment(
        val kind: Kind,
        val matchKey: String,
        val homeName: String,
        val awayName: String,
        val scoreHome: Int?,
        val scoreAway: Int?,
        val untilMs: Long
    ) : IslandState {
        enum class Kind { KICKOFF, FULL_TIME }
    }

    /**
     * The live score of one of his teams. [offline] means these are the last numbers read and the network is gone;
     * [lastReadText] is then the local HH:mm of that read. [minute] is null when the source's minute is stale.
     */
    data class LiveScore(
        val matchKey: String,
        val homeName: String,
        val awayName: String,
        val scoreHome: Int,
        val scoreAway: Int,
        val minute: String?,
        val competition: String?,
        val offline: Boolean,
        val lastReadText: String?
    ) : IslandState

    data class Audio(
        val title: String,
        val subtitle: String?,
        val elapsedMs: Long,
        val totalMs: Long?,
        val playing: Boolean,
        /** The app the sound comes from, when the host knows it: the circle draws its icon. Null draws the glyph. */
        val sourcePackage: String? = null,
        /**
         * A live stream: it has no position and no end, so the card shows neither a clock nor a track. A station is not
         * at 00:00 of anything, and a bar that never fills would read as a player stuck at the start.
         */
        val live: Boolean = false
    ) : IslandState

    /** The time has come. [timeText] is the published HH:mm. */
    data class PrayerNow(val prayerName: String, val timeText: String) : IslandState

    /** The time is near: [remainingMs] of a [leadMs] window, for the shrinking bar. */
    data class PrayerSoon(val prayerName: String, val timeText: String, val remainingMs: Long, val leadMs: Long) : IslandState
}

/** Playback as the island needs it. The playback module's adapter implements this; the island depends on no module. */
data class PlaybackSnapshot(
    val title: String,
    val subtitle: String?,
    val elapsedMs: Long,
    val totalMs: Long?,
    val playing: Boolean,
    /** The package the sound comes from, so the island can put that app's icon in its circle. */
    val sourcePackage: String? = null,
    /** True for a live stream: no position and no total, so the card shows no clock and no track. */
    val live: Boolean = false
)
