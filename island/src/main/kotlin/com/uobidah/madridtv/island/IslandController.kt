package com.uobidah.madridtv.island

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.LiveEvent
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.Side
import java.time.ZoneId

/**
 * Pure reducer over the island's inputs. It never fetches and never schedules: the host feeds it and asks [state].
 * Priority: goal > live score > audio > prayer. Nothing to show is null, and the host hides the island.
 */
class IslandController(private val clock: () -> Long, private val zone: ZoneId) {
    var favourites: Set<String> = emptySet()
    var matches: DataResult<List<MatchCard>>? = null
    var prayer: com.uobidah.madridtv.contracts.PrayerTimes? = null
    var playback: PlaybackSnapshot? = null

    /** True while the launcher itself is in front: audio is then background-only and is not shown. */
    var launcherInFront: Boolean = false

    private var goal: IslandState.Goal? = null
    private var moment: IslandState.Moment? = null

    /**
     * A score change from the live diff. Only a goal by one of his teams, with a score that went up, makes an alert.
     * The scorer is the latest confirmed goal of that side in [card]; an unconfirmed or cancelled goal gives no alert.
     */
    fun onEvent(e: LiveEvent, card: MatchCard?) {
        if (e is LiveEvent.StatusChanged && card != null && ScoreLane.isFavourite(card, favourites)) {
            val kind = when {
                e.to == LiveStatus.LIVE && e.from == LiveStatus.NOT_STARTED -> IslandState.Moment.Kind.KICKOFF
                e.to == LiveStatus.FINISHED && e.from == LiveStatus.LIVE -> IslandState.Moment.Kind.FULL_TIME
                else -> return
            }
            val l = card.live
            moment = IslandState.Moment(
                kind, card.matchKey,
                card.homeNameAr ?: l?.homeAr ?: return, card.awayNameAr ?: l?.awayAr ?: return,
                l?.scoreHome, l?.scoreAway, clock() + GOAL_ALERT_MS
            )
            return
        }
        if (e !is LiveEvent.ScoreChanged || card == null || !ScoreLane.isFavourite(card, favourites)) return
        val toH = e.toHome ?: return
        val toA = e.toAway ?: return
        val side = when {
            e.fromHome != null && toH > e.fromHome!! -> Side.HOME
            e.fromAway != null && toA > e.fromAway!! -> Side.AWAY
            else -> return
        }
        val g = card.goals.filter { it.side == side }.lastOrNull()
        if (g != null && g.state != GoalState.CONFIRMED) return
        val now = clock()
        goal = IslandState.Goal(
            matchKey = card.matchKey,
            homeName = card.homeNameAr ?: card.live?.homeAr ?: return,
            awayName = card.awayNameAr ?: card.live?.awayAr ?: return,
            scoreHome = toH, scoreAway = toA,
            scoringTeamName = (if (side == Side.HOME) card.homeNameAr ?: card.live?.homeAr else card.awayNameAr ?: card.live?.awayAr) ?: return,
            scorer = g?.playerNameAr?.takeIf { it.isNotBlank() },
            minute = g?.let { val add = it.added; if (add != null && add > 0) "${it.minute}+$add" else "${it.minute}" },
            untilMs = now + GOAL_ALERT_MS
        )
    }

    fun state(): IslandState? {
        val now = clock()
        goal?.let { if (now < it.untilMs) return it else goal = null }
        moment?.let { if (now < it.untilMs) return it else moment = null }
        ScoreLane.state(matches, favourites, now, zone)?.let { return it }
        playback?.takeIf { !launcherInFront }?.let { return IslandState.Audio(it.title, it.subtitle, it.elapsedMs, it.totalMs, it.playing, it.sourcePackage, it.live) }
        return PrayerLane.state(prayer, now, zone)
    }

    companion object {
        /** How long a goal, kickoff or full-time moment stays. */
        const val GOAL_ALERT_MS = 8_000L
    }
}
