package com.uobidah.madridtv.screensettings.pages

import android.graphics.Bitmap

/**
 * Everything these three pages show, handed in by the host. The module fetches nothing and invents nothing:
 * a null field is drawn as "غير متاح", never as a blank, a dash or a zero.
 */

data class TeamRef(val id: String, val nameAr: String)

data class Scorer(val playerId: String, val nameAr: String, val minute: Int, val forHome: Boolean)

enum class FixtureState { FINISHED, LIVE, UPCOMING }

data class Fixture(
    val id: String,
    val opponentId: String,
    val opponentAr: String,
    val competitionAr: String,
    val kickoffEpochMs: Long,
    val isHome: Boolean,
    val state: FixtureState,
    val homeGoals: Int?,
    val awayGoals: Int?,
    val liveMinute: Int?,
    val scorers: List<Scorer>,
    val channelAr: String?
)

data class TeamPage(val team: TeamRef, val last: Fixture?, val current: Fixture?, val next: Fixture?)

/** Team crests and player photos. A null answer draws the kit placeholder with the initials. */
interface Photos {
    fun team(id: String): Bitmap?
    fun player(id: String): Bitmap?
}

enum class SourceState { LIVE, STALE, DOWN, NEVER }

data class SourceRow(
    val id: String,
    val nameAr: String,
    val kind: String,
    val state: SourceState,
    val lastOkEpochMs: Long?,
    val lastLatencyMs: Long?,
    val answersToday: Int,
    val misses: Int
)

data class DeviceFacts(
    val model: String?,
    val manufacturer: String?,
    val androidRelease: String?,
    val sdkInt: Int?,
    val ramMb: Int?,
    val storageFreeMb: Int?,
    val screen: String?,
    val appVersion: String?,
    val versionCode: Int?,
    val uptimeHours: Long?
)

data class Fault(val atEpochMs: Long, val tag: String, val message: String)

data class NetworkFacts(
    val connected: Boolean,
    val type: String?,
    val localIp: String?,
    val latencyMs: Long?,
    val checkedAtEpochMs: Long
)

/** One published data feed the app reads: did it parse, when was it generated, how many rows, and why it failed. */
data class FeedRow(
    val id: String,
    val nameAr: String,
    val parsed: Boolean,
    val generatedAtEpochMs: Long?,
    val rows: Int?,
    val lastFaultAr: String?
)
