package com.uobidah.madridtv.screendetails

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.FormEntry
import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.H2hMeeting
import com.uobidah.madridtv.contracts.LineupPlayer
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDetails
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.contracts.StatRow
import com.uobidah.madridtv.contracts.StatsState
import com.uobidah.madridtv.contracts.TeamLineup
import com.uobidah.madridtv.contracts.TeamInfoPair
import com.uobidah.madridtv.contracts.TeamSideInfo
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/** What the details page shows. Built by [DetailsModel.build]; the view only draws it. No field here is a guess. */
data class DetailsUi(
    /** Set when the data shown is a cached copy older than allowed. */
    val banner: String?,
    val header: HeaderUi,
    val sections: List<SectionUi>,
    /** Set instead of sections when there is nothing at all to show. */
    val emptyState: String?,
    /** True until the first result lands: the view draws the header and placeholder cards that read as loading, not as absent. */
    val loading: Boolean = false
)

/** A side whose score is null is absent: [homeScore] and [awayScore] are then both null and nothing is drawn as 0. */
data class HeaderUi(
    val homeName: String,
    val awayName: String,
    val competition: String?,
    val homeScore: String?,
    val awayScore: String?,
    val status: String?,
    val kickoff: String?,
    /** Club keys for the crest lookup. Any of them can be null; the view draws a crest only when the image source has one. */
    val homeSlug: String?,
    val awaySlug: String?,
    val homeFotmobId: String?,
    val awayFotmobId: String?,
    /** Venue, referee and studio facts, one "label: value" string each. Only what the source published. */
    val infoLines: List<String>,
    /**
     * The ysscores team ids. This is the one key team_crests.json names a single club by, so it is the one the crest is
     * joined on; a club with no id draws no crest rather than a crest guessed from its name.
     */
    val homeYsId: String? = null,
    val awayYsId: String? = null,
    /** The crest URL published on the fixture's own row: drawn before the id join, null when the row has none. */
    val homeCrest: String? = null,
    val awayCrest: String? = null,
    /**
     * "channel - commentator" as the feed published it, one line each, repeats merged. Empty when the feed published
     * nothing: the block is then absent, not blank, and no word of ours stands in for a channel.
     */
    val broadcast: List<String> = emptyList()
)

/** [playerId] is the FilGoal player id when the feed has one: the key for the scorer's photo. */
data class GoalRowUi(val minute: String, val player: String, val playerId: String?, val photoUrl: String?, val side: Side, val note: String?, val struck: Boolean)

data class LineupUi(
    val teamName: String,
    /** Set when the source has no lineup for this side; the lists are then empty. */
    val absentNote: String?,
    val formation: String?,
    val coach: String?,
    val starters: List<String>,
    val bench: List<String>,
    val out: List<String>
)

/** [homeFrac]/[awayFrac] are bar lengths in 0..1, null when either side's value is absent (nothing to compare). */
data class StatUi(
    val label: String,
    val homeText: String?,
    val awayText: String?,
    val homeFrac: Float?,
    val awayFrac: Float?,
    /** Which side leads the row: 0 home, 1 away, null when the two are level or one side holds no value. */
    val lead: Int? = null
)

data class H2hRowUi(val date: String?, val competition: String?, val home: String?, val away: String?, val score: String?)

/** One row of the team table. A side with no value is null: the view prints the absent word, nothing is invented. */
data class TeamRowUi(val label: String, val home: String?, val away: String?)

/**
 * One block of the team card. A block with nothing to draw is never built, so the card has no empty sections and no
 * frame with a single row: the section itself is dropped when its blocks total fewer than three rows.
 */
sealed interface TeamBlockUi {
    val title: String
    val rowCount: Int

    /** Numeric comparison rows, drawn by the page's existing stat row (value, label, value and the comparison bar). */
    data class Compare(override val title: String, val rows: List<StatUi>, val note: String? = null) : TeamBlockUi {
        override val rowCount: Int get() = rows.size
    }

    /** One label and the two sides' text, drawn on the same grid the team table uses. */
    data class Text(override val title: String, val rows: List<TeamRowUi>) : TeamBlockUi {
        override val rowCount: Int get() = rows.size
    }

    /** The last results of each side, as one strip per side. */
    data class Form(override val title: String, val home: List<FormPillUi>, val away: List<FormPillUi>) : TeamBlockUi {
        override val rowCount: Int get() = if (home.isEmpty() && away.isEmpty()) 0 else 1
    }

    /** Scorer or assist lines of each side, one line per player. */
    /**
     * A block the feed cannot fill yet: the title of what it will hold and one line saying when it arrives. Never a
     * blank panel and never an invented value, so an empty panel does not read to him as a bug.
     */
    data class Note(override val title: String, val line: String) : TeamBlockUi {
        /** No data row: it carries no value, so it never counts toward whether the card has enough rows to draw. */
        override val rowCount: Int get() = 0
    }

    /** The match's cards, one line per event, drawn even when the player behind it is still pending. */
    data class Cards(override val title: String, val home: List<CardEvent>, val away: List<CardEvent>) : TeamBlockUi {
        override val rowCount: Int get() = maxOf(home.size, away.size)
    }

    /** The match's substitutions: who came on and who went off, by minute. */
    data class Subs(override val title: String, val home: List<SubEvent>, val away: List<SubEvent>) : TeamBlockUi {
        override val rowCount: Int get() = maxOf(home.size, away.size)
    }

    data class Players(override val title: String, val home: List<PlayerLineUi>, val away: List<PlayerLineUi>) : TeamBlockUi {
        override val rowCount: Int get() = maxOf(home.size, away.size)
    }
}

/** [result] is W, D or L as the file prints it; [opponent] is read off the two names in that form line, null when they do not say. */
data class FormPillUi(val result: String, val score: String?, val opponent: String?)

/**
 * [photoUrl] is the published face for this player, or null when the source has none: the row then draws his initial.
 * [playerId] is the id the face was published under, kept so the image cache is keyed by id and never by a name.
 */
data class PlayerLineUi(val name: String, val value: String?, val rank: String?, val photoUrl: String? = null, val playerId: String? = null)

sealed interface SectionUi {
    val title: String

    data class Goals(override val title: String, val rows: List<GoalRowUi>, val absentNote: String?) : SectionUi
    /** الكروت: one line per card event, drawn even when the player behind it is still pending. */
    data class Cards(override val title: String, val rows: List<CardEvent>, val note: String? = null) : SectionUi
    /** التبديلات: who came on and who went off, by minute. */
    data class Subs(override val title: String, val rows: List<SubEvent>, val note: String? = null) : SectionUi
    data class Lineups(override val title: String, val home: LineupUi, val away: LineupUi) : SectionUi
    /** A block the design requires that the feed has not published yet: drawn with its own empty state. */
    data class Awaiting(override val title: String, val note: String) : SectionUi
    /**
     * التشكيل المتوقع: exactly one of a projection, a confirmed sheet or an empty state, in the same block and the same
     * place, so the swap an hour before kickoff changes the words and the names and moves nothing else on the page.
     */
    data class Lineup(
        override val title: String,
        val homeName: String,
        val awayName: String,
        val home: XiSide,
        val away: XiSide,
        val probable: Boolean
    ) : SectionUi
    data class Stats(override val title: String, val rows: List<StatUi>, val absentNote: String?, val behindNote: String? = null) : SectionUi
    data class H2h(override val title: String, val rows: List<H2hRowUi>, val absentNote: String?) : SectionUi
    /** The team card: team_stats.json's season view of both sides, block by block. Replaces [Teams] when the file has this fixture. */
    data class TeamStats(override val title: String, val homeName: String, val awayName: String, val blocks: List<TeamBlockUi>) : SectionUi

    data class Teams(override val title: String, val homeName: String, val awayName: String, val rows: List<TeamRowUi>,
        /** Set once, when that side has nothing at all for this block. Its cells are then left empty instead of repeating the same words per row. */
        val homeNote: String? = null, val awayNote: String? = null) : SectionUi
}

object DetailsModel {
    /** No match runs this long after kickoff, so a LIVE row older than that is a frozen copy. */
    const val LIVE_MAX_MS = 3 * 3600_000L

    private fun staleLive(card: MatchCard, d: MatchDetails?, now: Long): MatchCard {
        val live = card.live ?: return card
        val ko = (d?.kickoffUtcMs ?: card.kickoffUtcMs).takeIf { it > 0 } ?: return card
        if (live.status != LiveStatus.LIVE || now - ko <= LIVE_MAX_MS) return card
        return card.copy(live = live.copy(status = LiveStatus.UNKNOWN, minute = null, minuteStale = false))
    }

    private const val BEHIND_MS = 5 * 60_000L

    /** Below this the team card is not drawn: a frame holding one or two rows is not worth the space it takes. */
    private const val MIN_TEAM_ROWS = 3
    private val PERCENT_KEYS = setOf("possession", "pass_accuracy")

    /**
     * @param card the match card the user opened (names, competition, live score).
     * @param details what the repository returned for that match. A failure with a fallback shows the old copy under a banner.
     */
    fun build(
        cardIn: MatchCard,
        details: DataResult<MatchDetails>,
        zone: TimeZone = TimeZone.getTimeZone("Africa/Cairo"),
        /** state_as_of of the stats file (when the stats were read). Null when the host does not know it. */
        statsAsOfMs: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
        /** team_stats.json for this fixture, or null when the file has no entry or the fetch failed: the page then draws what it drew before. */
        teamStats: TeamStatsMatch? = null,
        /** The detail payload's cards[] and subs[]. Empty means the payload had none, and no block is drawn for it. */
        cards: List<CardEvent> = emptyList(),
        subs: List<SubEvent> = emptyList(),
        /** This fixture's lineup, or null when the feed has published none: the block then says what it is waiting for. */
        lineup: LineupXi? = null
    ): DetailsUi {
        val ok: DataResult.Ok<MatchDetails>?
        var banner: String? = null
        var error: String? = null
        when (details) {
            is DataResult.Ok -> {
                ok = details
            }
            is DataResult.Failure -> {
                ok = details.fallback
                if (ok != null) banner = Ar.OLD_COPY else error = failureText(details.reason)
            }
        }
        val d = ok?.value
        // A live state with a kickoff more than LIVE_MAX_MS ago is stale, not live: draw no live badge and no minute.
        val card = staleLive(cardIn, d, nowMs)
        val header = header(card, d, zone)
        if (d == null) return DetailsUi(banner, header, emptyList(), error)

        val homeName = card.homeNameAr ?: Ar.HOME_FALLBACK
        val awayName = card.awayNameAr ?: Ar.AWAY_FALLBACK
        val live = card.live
        val sections = ArrayList<SectionUi>()

        // One column, one fixed order: a block with nothing to say keeps its place and says so rather than moving. The
        // order is the design's - goals, the lineup (a projection, then the sheet), cards, substitutions, the stats, the
        // team card, and the head-to-head last - and it is the same order whether the feed is thin or full.
        // Every named block keeps its place, so the page has one shape whether the feed is thin or full. A block with
        // nothing to draw is one quiet line: never a zero scoreline, never an empty table, and never a block that
        // vanishes and takes the shape of the page with it.
        val g = if (live?.status != LiveStatus.NOT_STARTED) goals(d, card) else SectionUi.Goals(Ar.SEC_GOALS, emptyList(), null)
        val goalsBlock = if (g.rows.isEmpty() && g.absentNote == null)
            g.copy(absentNote = if (started(card, d, nowMs)) Ar.GOALS_ABSENT else Ar.GOALS_WAITING) else g
        val st = stats(d.stats, behindNote(card, d, statsAsOfMs, nowMs, zone))
        // The stats collector can be a day behind. A match that has finished then still carries the snapshot the file took
        // before kickoff, and those rows are not this match's numbers: drawing them would be a block of zeros that reads
        // as a real answer. The source's own state says when that has happened, so the block keeps its place and says it
        // has nothing, and the "behind" line goes with the numbers it described. When the stats row itself says finished,
        // it is drawn whatever the live feed says.
        val preKickoffStats = card.live?.status == LiveStatus.FINISHED && d.statsState == StatsState.NOT_STARTED
        // Before kickoff the file may already carry a snapshot, and it is still not drawn: no numbers, no zeros, no
        // dashes, just the line that says when they come. After kickoff a block with no usable rows says it is absent.
        val statsBlock = when {
            preKickoffStats -> st.copy(rows = emptyList(), absentNote = Ar.STATS_ABSENT, behindNote = null)
            !started(card, d, nowMs) -> st.copy(rows = emptyList(), absentNote = Ar.STATS_WAITING, behindNote = null)
            st.rows.isNotEmpty() -> st
            else -> st.copy(absentNote = Ar.STATS_ABSENT)
        }
        // team_stats.json replaces the teamInfo table, and carries the four teamInfo facts team_stats does not hold
        // (rating, rating rank, goals per match, goals conceded per match) in its own block, so the page loses nothing.
        val teamBlock = teamStats?.let { teamStatsSection(homeName, awayName, it, d.teamInfo, cards, subs) }
        val teamsBlock = if (teamBlock != null) null else d.teamInfo?.let { t ->
            val rows = teamRows(t.home, t.away)
            if (rows.isEmpty()) null else SectionUi.Teams(Ar.SEC_TEAMS, homeName, awayName, rows,
                homeNote = if (sideLines(t.home).isEmpty()) Ar.ABSENT else null, awayNote = if (sideLines(t.away).isEmpty()) Ar.ABSENT else null)
        }
        // A finished match with no lineup row says the lineup is not available for this match. "Not yet" belongs to a
        // match that has not started; on a match that ended it is a claim he can see is false.
        val over = card.live?.status == LiveStatus.FINISHED || (!started(card, d, nowMs) && card.kickoffUtcMs + 3 * 3_600_000L < nowMs)
        val xi = lineup
        val probable = xi?.isProbable == true

        sections += goalsBlock
        // التشكيل المتوقع and التشكيل are one block in one place: the swap an hour before kickoff changes the words and
        // the names and moves nothing else on the page.
        sections += SectionUi.Lineup(
            title = if (probable) Ar.SEC_EXPECTED else Ar.SEC_SHEET,
            homeName = homeName,
            awayName = awayName,
            home = xi?.home ?: XiSide(null, SheetState.NOT_YET, emptyList()),
            away = xi?.away ?: XiSide(null, SheetState.NOT_YET, emptyList()),
            probable = probable
        )
        sections += SectionUi.Lineups(Ar.SEC_LINEUPS, lineup(homeName, d.home, over), lineup(awayName, d.away, over))
        // Cards and substitutions: the team card already holds both when it is drawn, so they are drawn once, there.
        // When it is not, they are their own blocks, and when neither has a row the two become one line saying what is
        // not published yet rather than two empty tables under two headings.
        if (teamBlock == null) {
            if (cards.isNotEmpty()) sections += SectionUi.Cards(Ar.SEC_CARDS, cards)
            if (subs.isNotEmpty()) sections += SectionUi.Subs(Ar.SEC_SUBS, subs)
            if (cards.isEmpty() && subs.isEmpty()) sections += SectionUi.Awaiting(Ar.UNPUBLISHED, Ar.UNPUBLISHED_NOTE)
        }
        sections += statsBlock
        teamBlock?.let { sections += it }
        if (teamsBlock != null) sections += teamsBlock
        else if (teamBlock == null) sections += SectionUi.Awaiting(Ar.SEC_TEAMS, Ar.TEAMS_ABSENT)
        sections += h2h(d.h2h, card.competitionAr)
        return DetailsUi(banner, header, sections, null)
    }

    /** The state to show the moment a card is opened, before any result: header from the card, placeholders for the rest. */
    fun loading(card: MatchCard, zone: TimeZone = TimeZone.getTimeZone("Africa/Cairo")): DetailsUi =
        DetailsUi(null, header(card, null, zone), emptyList(), null, loading = true)

    /** Wraps a number-and-punctuation run in left-to-right marks so it keeps its reading order inside Arabic text. */
    fun iso(s: String): String = "\u200E$s\u200E"

    private const val Ar_SEP = "، "
    /** Competition then round: a middle dot, not a comma, because the two are labels rather than a list. */
    private const val COMP_SEP = " \u00B7 "

    private fun failureText(r: FailureReason) = when (r) {
        FailureReason.OFFLINE -> Ar.ERR_OFFLINE
        FailureReason.NOT_FOUND -> Ar.ERR_NOT_FOUND
        FailureReason.HTTP_ERROR, FailureReason.STALE_CACHE -> Ar.ERR_HTTP
        FailureReason.RATE_LIMITED -> Ar.ERR_RATE
        FailureReason.PARSE_ERROR -> Ar.ERR_PARSE
        FailureReason.NO_DATA -> Ar.ERR_NO_DATA
    }

    private fun header(card: MatchCard, d: MatchDetails?, zone: TimeZone): HeaderUi {
        val live = card.live
        val useLive = live != null && live.status == LiveStatus.LIVE
        var h: Int? = null
        var a: Int? = null
        if (useLive) { h = live!!.scoreHome; a = live.scoreAway }
        if (h == null || a == null) { h = d?.scoreHome; a = d?.scoreAway }
        if (h == null || a == null) { h = live?.scoreHome; a = live?.scoreAway }
        val scored = h != null && a != null
        val status = when (live?.status) {
            LiveStatus.NOT_STARTED -> Ar.NOT_STARTED
            LiveStatus.LIVE -> if (live.minuteStale) "${Ar.LIVE} ${Ar.MINUTE_STALE}" else live.minute?.takeIf { it.isNotBlank() }?.let { "${Ar.LIVE} $it" } ?: Ar.LIVE
            LiveStatus.FINISHED -> Ar.FINISHED
            // No live row for this fixture, which is most of the schedule: the publisher's own default state and its
            // own sentence about the row are what the header has. A row that carries neither still prints nothing.
            else -> when {
                card.stateDefault == "not_started" -> Ar.NOT_STARTED
                else -> card.statusAr?.trim()?.takeIf { it.isNotEmpty() }
            }
        }
        val kickoff = (d?.kickoffUtcMs ?: card.kickoffUtcMs).takeIf { it > 0 }?.let { fmtTime(it, zone) }
        return HeaderUi(
            homeName = card.homeNameAr ?: Ar.HOME_FALLBACK,
            awayName = card.awayNameAr ?: Ar.AWAY_FALLBACK,
            // A competition and its round are two labels, not a list: a comma between them reads as one run of text, and
            // an Arabic comma next to Latin digits is the wrong mark anyway. A middle dot separates them at a glance.
            competition = listOfNotNull(card.competitionAr ?: matchCompetition(d), card.roundAr).filter { it.isNotBlank() }.joinToString(COMP_SEP).ifEmpty { null },
            homeScore = if (scored) h.toString() else null,
            awayScore = if (scored) a.toString() else null,
            status = status,
            kickoff = kickoff,
            homeSlug = card.homeSlug, awaySlug = card.awaySlug,
            homeFotmobId = card.homeFotmobId, awayFotmobId = card.awayFotmobId,
            infoLines = infoLines(d, card),
            homeYsId = card.homeYsId, awayYsId = card.awayYsId,
            homeCrest = card.homeCrest, awayCrest = card.awayCrest,
            broadcast = card.pairs.mapNotNull { p ->
                val ch = p.channel.trim()
                if (ch.isEmpty()) null else p.commentator?.trim()?.takeIf { it.isNotEmpty() }?.let { "$ch - $it" } ?: ch
            }.distinct()
        )
    }

    /**
     * A kickoff as the cards print it: weekday, day, month, then the 12-hour time with its marker, in Latin digits and
     * with a colon. It used to be an ISO timestamp, which is a machine's way of writing a date in an Arabic page.
     */
    private fun fmtTime(ms: Long, zone: TimeZone): String {
        val t = java.time.Instant.ofEpochMilli(ms).atZone(zone.toZoneId())
        val h = if (t.hour % 12 == 0) 12 else t.hour % 12
        val mm = if (t.minute < 10) "0" + t.minute else t.minute.toString()
        return Ar.WEEKDAYS[t.dayOfWeek.value - 1] + " " + t.dayOfMonth + " " + Ar.MONTHS[t.monthValue - 1] +
            " " + h + ":" + mm + " " + (if (t.hour < 12) Ar.AM else Ar.PM)
    }

    /**
     * A past meeting's date the way this page writes every other date: weekday, day, month, in Latin digits. The row used
     * to print the first ten characters of an ISO timestamp, which is the same mistake the kickoff line had - a machine's
     * date in an Arabic page. A date that cannot be read is left out rather than printed raw.
     */
    private fun fmtDay(iso: String): String? = try {
        val d = java.time.LocalDate.parse(iso.take(10))
        Ar.WEEKDAYS[d.dayOfWeek.value - 1] + " " + d.dayOfMonth + " " + Ar.MONTHS[d.monthValue - 1]
    } catch (e: Exception) {
        null
    }

    private fun goals(d: MatchDetails, card: MatchCard): SectionUi.Goals {
        val src = d.goals.ifEmpty { card.goals }
        // No goals[] means unknown, not 0:0, so nothing is drawn: no empty state that could read as "nobody scored".
        if (src.isEmpty()) return SectionUi.Goals(Ar.SEC_GOALS, emptyList(), null)

        val rows = src.sortedBy { it.minute * 100 + (it.added ?: 0) }.map { g -> goalRow(g) }
        // A list that does not add up to the score says so, instead of leaving the gap to look like a complete list.
        val h = d.scoreHome ?: card.live?.scoreHome
        val a = d.scoreAway ?: card.live?.scoreAway
        val counted = src.count { it.state != GoalState.CANCELLED }
        val partial = h != null && a != null && counted < h + a
        return SectionUi.Goals(Ar.SEC_GOALS, rows, Ar.GOALS_PARTIAL.takeIf { partial })
    }

    /** An unknown scorer on a cancelled goal reads "هدف ملغي" and stops there; no filler word, no invented name. */
    private fun scorerName(g: Goal): String {
        val n = g.playerNameAr.trim()
        val placeholder = n.isEmpty() || (n.startsWith("هدف ملغ") && n.endsWith("للاعب")) || n == "هدف ملغى" || n == Ar.CANCELLED_GOAL
        return when {
            !placeholder -> n
            g.state == GoalState.CANCELLED -> Ar.CANCELLED_GOAL
            else -> Ar.ABSENT
        }
    }

    private fun goalRow(g: Goal): GoalRowUi {
        val minute = "${g.minute}" + (g.added?.let { "+$it" } ?: "")
        val notes = ArrayList<String>()
        when (g.state) {
            GoalState.CANCELLED -> (g.stateAr?.takeIf { it.isNotBlank() } ?: Ar.CANCELLED.takeIf { scorerName(g) != Ar.CANCELLED_GOAL })?.let { notes += it }   // the words "annulled goal" are said once: in the name slot when there is no scorer
            GoalState.UNCONFIRMED -> notes += g.stateAr?.takeIf { it.isNotBlank() } ?: Ar.UNCONFIRMED
            GoalState.CONFIRMED -> Unit
        }
        when (g.type.lowercase(Locale.ROOT)) {
            "penalty", "penalty_goal" -> notes += Ar.PENALTY
            "own_goal", "own-goal", "og" -> notes += Ar.OWN_GOAL
        }
        g.assistAr?.takeIf { it.isNotBlank() }?.let { notes += "${Ar.ASSIST}: $it" }
        return GoalRowUi(minute, scorerName(g), g.playerIdFilgoal, g.scorerImage?.takeIf { it.isNotBlank() }, g.side, notes.joinToString(Ar_SEP).ifEmpty { null }, g.state == GoalState.CANCELLED)
    }

    private fun infoLines(d: MatchDetails?, card: MatchCard): List<String> {
        val out = ArrayList<String>()
        // Every match carries these, so every one of them keeps its line. A field the source lacks says so in place
        // once the details have loaded: a gap he can see is a question he can ask, and a gap he cannot see is a bug he
        // finds on his TV. Before the details land nothing is claimed either way - a loading page that says غير متاح
        // would be asserting an absence it has not checked yet.
        val loaded = d != null
        fun fact(label: String, value: String?) {
            val v = value?.takeIf { it.isNotBlank() }
            if (v != null) out += "$label: $v" else if (loaded) out += "$label: ${Ar.ABSENT}"
        }
        fact(Ar.VENUE, d?.venueAr ?: card.live?.stadiumAr)
        fact(Ar.REFEREE, d?.refereeAr ?: card.live?.refereeAr)
        fact(Ar.CHANNEL, card.live?.channelAr)
        fact(Ar.COMMENTATOR, card.live?.commentatorAr)
        // The studio is not drawn on this page: the header keeps the pitch facts, the referee, the channel and the
        // commentator. The model still carries presenter and analysts; nothing here reads them.
        return out
    }

    private fun lineup(teamName: String, t: TeamLineup?, over: Boolean): LineupUi {
        if (t == null) return LineupUi(teamName, if (over) Ar.LINEUP_UNAVAILABLE else Ar.LINEUP_ABSENT, null, null, emptyList(), emptyList(), emptyList())
        return LineupUi(
            teamName, null,
            t.formation?.takeIf { it.isNotBlank() }?.let(::iso), t.coach?.takeIf { it.isNotBlank() },
            t.starters.map(::player), t.bench.map(::player),
            t.absent.map { p -> player(p) + (p.reason?.takeIf { it.isNotBlank() }?.let { "\n$it" } ?: "") }   // reason on its own line, shown under the name
        )
    }

    private fun player(p: LineupPlayer): String = (p.number?.let { "$it " } ?: "") + p.name

    /** Started when the live row says so; with no live row, when the kickoff time has passed. */
    private fun started(card: MatchCard, d: MatchDetails, nowMs: Long): Boolean = when (card.live?.status) {
        LiveStatus.NOT_STARTED -> false
        LiveStatus.LIVE, LiveStatus.FINISHED -> true
        else -> d.kickoffUtcMs <= nowMs
    }

    /**
     * Says the stats are behind when they were read more than [BEHIND_MS] before the match clock: now for a live match,
     * the full-time mark (kickoff + 115 min, never later than now) for a finished one. Unknown read time on a live match is
     * said too, so stats are never presented as current without evidence.
     */
    private fun behindNote(card: MatchCard, d: MatchDetails, asOf: Long?, now: Long, zone: TimeZone): String? {
        val clock = when (card.live?.status) {
            LiveStatus.LIVE -> now
            LiveStatus.FINISHED -> minOf(now, d.kickoffUtcMs + 115 * 60_000L)
            else -> return null
        }
        if (asOf == null) return if (card.live?.status == LiveStatus.LIVE) Ar.STATS_BEHIND else null
        return if (asOf < clock - BEHIND_MS) "${Ar.STATS_BEHIND}: ${Ar.STATS_AS_OF} ${fmtTime(asOf, zone)}" else null
    }

    fun stats(rows: List<StatRow>, behindNote: String? = null): SectionUi.Stats {
        val out = rows.mapNotNull { r ->
            val ht = r.homeText?.takeIf { it.isNotBlank() }
            val at = r.awayText?.takeIf { it.isNotBlank() }
            // Both sides unknown (no number and no text): no row. A 0 | 0 pair is data and keeps its row.
            if (r.home == null && r.away == null && ht == null && at == null) return@mapNotNull null
            val label = r.labelAr?.takeIf { it.isNotBlank() } ?: Ar.STAT_LABELS[r.key] ?: return@mapNotNull null
            val pct = r.key in PERCENT_KEYS
            // The printed text is the label when the source gives one; the number only draws the bar.
            val h = ht ?: r.home?.let { fmtNum(it, pct) }
            val a = at ?: r.away?.let { fmtNum(it, pct) }
            var hf: Float? = null
            var af: Float? = null
            val rh = r.home
            val ra = r.away
            if (rh != null && ra != null) {
                val top = max(max(rh, ra), 0.0)
                hf = if (top > 0) (max(rh, 0.0) / top).toFloat() else 0f
                af = if (top > 0) (max(ra, 0.0) / top).toFloat() else 0f
            }
            StatUi(label, h, a, hf, af)
        }
        return SectionUi.Stats(Ar.SEC_STATS, out, if (out.isEmpty()) Ar.STATS_ABSENT else null, behindNote)
    }

    /** Whole numbers print without a fraction, others with at most two decimals. Latin digits always. */
    fun fmtNum(v: Double, percent: Boolean = false): String {
        val s = if (abs(v - floor(v)) < 1e-9 && abs(v) < 1e12) v.toLong().toString()
        else String.format(Locale.ROOT, "%.2f", v).trimEnd('0').trimEnd('.')
        return if (percent) "$s%" else s
    }

    private fun h2h(ms: List<H2hMeeting>, matchCompetition: String?): SectionUi.H2h {
        val rows = ms.map { m ->
            val score = if (m.homeGoals != null && m.awayGoals != null) "${m.homeGoals} - ${m.awayGoals}" else null
            H2hRowUi(fmtDay(m.dateUtc), m.competition?.takeIf { it != matchCompetition }, m.home, m.away, score)
        }
        return SectionUi.H2h(Ar.SEC_H2H, rows, if (rows.isEmpty()) Ar.H2H_ABSENT else null)
    }

    private fun sideLines(t: TeamSideInfo?): Map<String, String> {
        if (t == null) return emptyMap()
        val l = LinkedHashMap<String, String>()
        t.topScorer?.let { s -> if (s.player != null && s.value != null) l[Ar.TOP_SCORER] = "${s.player} (${s.value})" }
        t.assistsLeader?.let { s -> if (s.player != null && s.value != null) l[Ar.ASSISTS] = "${s.player} (${s.value})" }
        t.table?.let { tb ->
            // The league is a fact about the match, not about one team: it is not a per-team row (see matchCompetition).
            if (tb.position != null) {
                l[Ar.TABLE] = listOfNotNull("${Ar.POSITION} ${tb.position}", tb.points?.let { "${Ar.POINTS} $it" }, tb.played?.let { "${Ar.PLAYED} $it" }).joinToString(Ar_SEP)
            }
        }
        if (t.form.isNotEmpty()) l[Ar.FORM] = t.form.joinToString(Ar_SEP) { formText(it) }
        t.rating?.value?.let { l[Ar.RATING] = fmtNum(it) }
        t.rating?.rank?.let { l[Ar.RATING_RANK] = it.toString() }
        t.goalsPerMatch?.let { l[Ar.GPM] = fmtNum(it) }
        t.goalsConcededPerMatch?.let { l[Ar.GCPM] = fmtNum(it) }
        return l
    }

    /** The league both sides' table rows agree on, used only when the card itself carries none. One league for the match, printed once in the header. */
    private fun matchCompetition(d: MatchDetails?): String? =
        listOfNotNull(d?.teamInfo?.home?.table?.competition, d?.teamInfo?.away?.table?.competition).map { it.trim() }.filter { it.isNotEmpty() }.distinct().singleOrNull()

    private fun teamRows(home: TeamSideInfo?, away: TeamSideInfo?): List<TeamRowUi> {
        val h = sideLines(home)
        val a = sideLines(away)
        val order = listOf(Ar.TOP_SCORER, Ar.ASSISTS, Ar.TABLE, Ar.FORM, Ar.RATING, Ar.RATING_RANK, Ar.GPM, Ar.GCPM)
        return order.filter { it in h || it in a }.map { TeamRowUi(it, h[it], a[it]) }
    }

    // ---- team block (team_stats.json)

    /**
     * The team card. Every row is drawn only when at least one side has the value; a block with no rows is dropped,
     * and the card itself is dropped when it would total fewer than three rows, so a one-row frame cannot happen.
     */
    fun teamStatsSection(
        homeName: String,
        awayName: String,
        t: TeamStatsMatch,
        info: TeamInfoPair?,
        cards: List<CardEvent> = emptyList(),
        subs: List<SubEvent> = emptyList()
    ): SectionUi.TeamStats? {
        val h = t.home
        val a = t.away
        val blocks = ArrayList<TeamBlockUi>()

        val table = listOfNotNull(
            cmp(Ar.POSITION, h?.position, a?.position, bar = false),
            cmp(Ar.PLAYED, h?.played, a?.played),
            cmp(Ar.WIN, h?.won, a?.won),
            cmp(Ar.DRAW, h?.drawn, a?.drawn),
            cmp(Ar.LOSS, h?.lost, a?.lost),
            cmp(Ar.GOALS_FOR, h?.goalsFor, a?.goalsFor),
            cmp(Ar.GOALS_AGAINST, h?.goalsAgainst, a?.goalsAgainst),
            cmp(Ar.GOAL_DIFF, h?.goalDiff, a?.goalDiff, bar = false),
            cmp(Ar.POINTS, h?.points, a?.points)
        )
        if (table.isNotEmpty()) blocks += TeamBlockUi.Compare(Ar.BLOCK_TABLE, table)

        formBlock(h, a)?.let { blocks += it }
        playersBlock(Ar.BLOCK_SCORERS, h?.scorers, a?.scorers)?.let { blocks += it }
        playersBlock(Ar.BLOCK_ASSISTS, h?.assists, a?.assists)?.let { blocks += it }

        val averages = listOfNotNull(
            cmp(Ar.POSSESSION, h?.possession, a?.possession, percent = true),
            cmp(Ar.SHOTS, h?.shots, a?.shots),
            cmp(Ar.SHOTS_ON_TARGET, h?.shotsOnTarget, a?.shotsOnTarget)
        )
        if (averages.isNotEmpty()) blocks += TeamBlockUi.Compare(Ar.BLOCK_AVERAGES, averages, Ar.AVERAGE_NOTE)

        val discipline = listOfNotNull(
            cmp(Ar.YELLOW, h?.yellowCards, a?.yellowCards),
            cmp(Ar.RED, h?.redCards, a?.redCards),
            cmp(Ar.CLEAN_SHEETS, h?.cleanSheets, a?.cleanSheets),
            cmp(Ar.PENALTIES, h?.penalties, a?.penalties),
            cmp(Ar.PENALTIES_MISSED, h?.penaltiesMissed, a?.penaltiesMissed),
            cmp(Ar.OWN_GOALS, h?.ownGoals, a?.ownGoals),
            cmp(Ar.WOODWORK, h?.woodwork, a?.woodwork),
            cmp(Ar.DISALLOWED, h?.disallowedGoals, a?.disallowedGoals)
        )
        if (discipline.isNotEmpty()) blocks += TeamBlockUi.Compare(Ar.BLOCK_DISCIPLINE, discipline)

        // The order the filled blocks will have, so nothing jumps when the data lands: cards, then substitutions,
        // then the penalties leader, then the predicted XI at the end.
        if (cards.isNotEmpty()) blocks += TeamBlockUi.Cards(Ar.BLOCK_CARDS, cards.filter { it.side == Side.HOME }, cards.filter { it.side == Side.AWAY })
        // No cards published keeps the block and says so, rather than the block vanishing: he asked for the cards by
        // name, and a block that is simply missing reads as the feature not existing. The words claim only that none
        // are published, not that the match had none.
        else blocks += TeamBlockUi.Note(Ar.BLOCK_CARDS, Ar.CARDS_NONE)
        if (subs.isNotEmpty()) blocks += TeamBlockUi.Subs(Ar.BLOCK_SUBS, subs.filter { it.side == Side.HOME }, subs.filter { it.side == Side.AWAY })
        else if (blocks.isNotEmpty()) blocks += TeamBlockUi.Note(Ar.BLOCK_SUBS, Ar.SUBS_WAITING)
        penaltyBlock(h, a)?.let { blocks += it }

        val squad = listOfNotNull(
            textRow(Ar.COACH, h?.coach, a?.coach),
            textRow(Ar.SQUAD_SIZE, h?.squad?.size?.toString(), a?.squad?.size?.toString()),
            textRow(Ar.FOREIGN, h?.squad?.foreign?.toString(), a?.squad?.foreign?.toString()),
            textRow(Ar.AVG_AGE, h?.squad?.avgAge?.let { fmtNum(it) }, a?.squad?.avgAge?.let { fmtNum(it) }),
            textRow(Ar.MARKET_VALUE, h?.squad?.marketValue, a?.squad?.marketValue)
        )
        if (squad.isNotEmpty()) blocks += TeamBlockUi.Text(Ar.BLOCK_SQUAD, squad)

        // The predicted XI closes the block, where the real lineup will sit, and it is drawn even when nothing else in
        // this card has a value yet. It used to ride along only inside a card that was already drawn, which meant a
        // match with no published lineup and thin stats showed no lineup block at all, and a missing block reads as a
        // feature that does not exist. The block says what it is waiting for and when that usually arrives, so the
        // reader sees the feature and knows the state of it. This is the one block that may stand alone.
        // التشكيل المتوقع is its own section now, drawn from the lineup itself, so the card does not promise it twice.

        // The four facts only match_stats.json's teamInfo holds. They keep their place in the tab now that the
        // teamInfo table is no longer drawn beside this card.
        val rating = listOfNotNull(
            textRow(Ar.RATING, info?.home?.rating?.value?.let { fmtNum(it) }, info?.away?.rating?.value?.let { fmtNum(it) }),
            textRow(Ar.RATING_RANK, info?.home?.rating?.rank?.toString(), info?.away?.rating?.rank?.toString()),
            textRow(Ar.GPM, info?.home?.goalsPerMatch?.let { fmtNum(it) }, info?.away?.goalsPerMatch?.let { fmtNum(it) }),
            textRow(Ar.GCPM, info?.home?.goalsConcededPerMatch?.let { fmtNum(it) }, info?.away?.goalsConcededPerMatch?.let { fmtNum(it) })
        )
        if (rating.isNotEmpty()) blocks += TeamBlockUi.Text(Ar.BLOCK_RATING, rating)

        // No floor on the row count any more: the predicted block above is always present, so this card is never an
        // empty frame, and a match whose source has published nothing but the fixture still draws the block that says
        // what is coming. A score_only match never reaches this function with a card to draw.
        return SectionUi.TeamStats(Ar.SEC_TEAMS, homeName, awayName, blocks)
    }

    /** A comparison row, or null when neither side holds the value. The bar is drawn only when both sides hold one. */
    private fun cmp(label: String, hv: Number?, av: Number?, percent: Boolean = false, bar: Boolean = true): StatUi? {
        if (hv == null && av == null) return null
        val hd = hv?.toDouble()
        val ad = av?.toDouble()
        var hf: Float? = null
        var af: Float? = null
        if (bar && hd != null && ad != null) {
            val top = maxOf(hd, ad, 0.0)
            hf = if (top > 0) (maxOf(hd, 0.0) / top).toFloat() else 0f
            af = if (top > 0) (maxOf(ad, 0.0) / top).toFloat() else 0f
        }
        // Leading versus trailing is one rule for every row on this card: the bigger value is the bright bar and the
        // smaller one is muted. It is not polarity - the card does not know that cards are bad and goals are good,
        // and المركز is neither - so the same rule holds for a rank, a count and a percentage alike. Level rows stay
        // both muted, so a draw reads as a draw.
        val lead = if (hd != null && ad != null) (if (hd > ad) 0 else if (ad > hd) 1 else null) else null
        return StatUi(label, hd?.let { fmtNum(it, percent) }, ad?.let { fmtNum(it, percent) }, hf, af, lead)
    }

    private fun textRow(label: String, hv: String?, av: String?): TeamRowUi? {
        val h = hv?.takeIf { it.isNotBlank() }
        val a = av?.takeIf { it.isNotBlank() }
        return if (h == null && a == null) null else TeamRowUi(label, h, a)
    }

    private fun playersBlock(title: String, h: List<PlayerLine>?, a: List<PlayerLine>?): TeamBlockUi.Players? {
        // A list whose every value is zero carries no information (the source prints 0 for every assist in a
        // competition with no assist data). That list is dropped whole. A zero beside other values still draws.
        if (allZero(h) && allZero(a)) return null
        val hl = h.orEmpty().map { line(it) }
        val al = a.orEmpty().map { line(it) }
        if (hl.isEmpty() && al.isEmpty()) return null
        return TeamBlockUi.Players(title, hl, al)
    }

    /** The row's own face, off the row's own player. A name is never used to look one up. */
    private fun line(p: PlayerLine): PlayerLineUi =
        PlayerLineUi(p.name, p.value?.toString(), p.rank?.let { r -> "#$r" }, p.photo, p.playerId)

    /**
     * The penalties row: each side's own player with the most penalties his own row prints, with his count.
     *
     * The count comes off the same row the scorers block draws: the team file's top-scorers row, keyed by the ys player
     * id that row already carries, under the Arabic name that row already carries. There is no second file and no
     * second id space, so no name is ever matched and no English name reaches an Arabic card.
     *
     * A count of zero is not drawn, and that is deliberate. This row is read as a leader - "the man who takes their
     * penalties" - and a published zero says only that this listed player has none, not that nobody in the squad has
     * one. A zero shown as a leading value is a claim the data cannot support, and a row we do not draw is better than
     * a claim we cannot support. An absent count is treated the same way: no line. This is the one place the "a
     * published zero draws" rule does not apply, because the number is presented as a leader rather than as a stat.
     *
     * The row draws exactly where the stats block draws and nowhere else: a competition the team file has no season
     * view for has no player rows either, so there is nothing to read a count from.
     */
    private fun penaltyBlock(h: TeamSeason?, a: TeamSeason?): TeamBlockUi.Players? {
        val home = penaltyLeader(h)
        val away = penaltyLeader(a)
        if (home == null && away == null) return null
        return TeamBlockUi.Players(Ar.BLOCK_PENALTIES, listOfNotNull(home), listOfNotNull(away))
    }

    private fun penaltyLeader(side: TeamSeason?): PlayerLineUi? {
        val own = side?.scorers.orEmpty().filter { (it.penalties ?: 0) > 0 }
        if (own.isEmpty()) return null
        // One line per player even if the row repeats him; the higher count wins, then the earlier name for a stable pick.
        val best = own.groupBy { it.playerId ?: it.name }.values.map { g -> g.maxByOrNull { it.penalties ?: -1 }!! }
            .maxWithOrNull(compareBy<PlayerLine> { it.penalties ?: -1 }.thenByDescending { it.name })
            ?: return null
        return PlayerLineUi(best.name, best.penalties?.toString(), null, best.photo, best.playerId)
    }

    private fun allZero(l: List<PlayerLine>?): Boolean = l.isNullOrEmpty() || l.all { (it.value ?: 0) == 0 }

    private fun formBlock(h: TeamSeason?, a: TeamSeason?): TeamBlockUi.Form? {
        val hl = pills(h)
        val al = pills(a)
        if (hl.isEmpty() && al.isEmpty()) return null
        return TeamBlockUi.Form(Ar.BLOCK_FORM, hl, al)
    }

    private fun pills(s: TeamSeason?): List<FormPillUi> {
        val form = s?.form.orEmpty()
        if (form.isEmpty()) return emptyList()
        val own = ownName(form)
        return form.map { f ->
            val opponent = when {
                own == null -> null
                f.homeAr == own -> f.awayAr
                f.awayAr == own -> f.homeAr
                else -> null
            }
            FormPillUi(f.result?.uppercase(Locale.ROOT) ?: "", f.score, opponent)
        }
    }

    /** The team the five form lines belong to: the name that appears in more than half of them, or null when they do not say. */
    private fun ownName(form: List<FormLine>): String? {
        val counts = LinkedHashMap<String, Int>()
        for (f in form) for (n in listOfNotNull(f.homeAr, f.awayAr)) counts[n] = (counts[n] ?: 0) + 1
        val best = counts.entries.maxByOrNull { it.value } ?: return null
        return if (best.value * 2 > form.size) best.key else null
    }

    private fun formText(f: FormEntry): String {
        val r = when (f.result?.uppercase(Locale.ROOT)) { "W" -> Ar.WIN; "D" -> Ar.DRAW; "L" -> Ar.LOSS; else -> null }
        return listOfNotNull(r, f.score).joinToString(" ").ifEmpty { Ar.ABSENT }
    }
}
