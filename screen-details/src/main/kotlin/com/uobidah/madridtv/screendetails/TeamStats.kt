package com.uobidah.madridtv.screendetails

/**
 * team_stats.json, read for one fixture: the season view of both sides, keyed by ys_match_id and carrying the same
 * match_key the cards use. Every field is optional by design - the file publishes a field only when the source page
 * has it - so a null here means the source does not hold that fact, never that it is zero.
 */
data class TeamStatsMatch(
    val matchKey: String?,
    val home: TeamSeason?,
    val away: TeamSeason?
)

/** One side's season, as the source page prints it. Standings and the season block are separate: a side can have one and not the other. */
data class TeamSeason(
    val ysTeamId: String? = null,
    val competitionAr: String? = null,
    /** Standings row. Present on the sides that have a league table for this competition. */
    val position: Int? = null,
    val played: Int? = null,
    val won: Int? = null,
    val drawn: Int? = null,
    val lost: Int? = null,
    val goalsFor: Int? = null,
    /** Only published when the season block's matches and goals_for agree with the standings row; absent otherwise. Never computed here. */
    val goalsAgainst: Int? = null,
    val goalDiff: Int? = null,
    val points: Int? = null,
    /** Season block. A competition with no played matches is a placeholder and is dropped whole by the publisher. */
    val cleanSheets: Int? = null,
    val yellowCards: Int? = null,
    val redCards: Int? = null,
    val penalties: Int? = null,
    val penaltiesMissed: Int? = null,
    val disallowedGoals: Int? = null,
    val ownGoals: Int? = null,
    val woodwork: Int? = null,
    /** Averages per match, from the source. */
    val possession: Double? = null,
    val shots: Double? = null,
    val shotsOnTarget: Double? = null,
    /** Newest first, as published. */
    val form: List<FormLine> = emptyList(),
    /** The competition's top-20 scorers and assisters, filtered to this team. Empty when no player of the team is listed. */
    val scorers: List<PlayerLine> = emptyList(),
    val assists: List<PlayerLine> = emptyList(),
    val coach: String? = null,
    val squad: Squad? = null
) {
    /** True when the side carries nothing this block could draw: it is then left out entirely rather than drawn as an empty column. */
    val isEmpty: Boolean
        get() = position == null && played == null && won == null && drawn == null && lost == null &&
            goalsFor == null && goalsAgainst == null && goalDiff == null && points == null &&
            cleanSheets == null && yellowCards == null && redCards == null && penalties == null &&
            penaltiesMissed == null && disallowedGoals == null && ownGoals == null && woodwork == null &&
            possession == null && shots == null && shotsOnTarget == null &&
            form.isEmpty() && scorers.isEmpty() && assists.isEmpty() && coach == null && squad == null
}

/** One previous result inside form_last5. [homeAr] and [awayAr] name both sides, so the opponent is read off them and never guessed. */
data class FormLine(
    val result: String?,
    val score: String?,
    val homeAr: String?,
    val awayAr: String?,
    val matchId: String?
)

/**
 * A line of the competition's scorer or assist list, filtered to this team. [playerId] is the id the file publishes for
 * him (ys_player_id); it is what a photo and a penalty count are looked up by, never his name.
 */
data class PlayerLine(val rank: Int?, val name: String, val value: Int?, val playerId: String? = null)

/**
 * One row of league_scorers.json, kept as published: the player id, his team id, the penalties he has scored and his
 * photo. [penalties] is null when the file does not carry a count, which is not the same as zero.
 */
data class LeagueScorerRow(val playerId: String?, val name: String, val teamId: String?, val penalties: Int?, val photo: String?)

/**
 * league_scorers.json for the fixture's competition, read only for what the team block joins on: the scorer rows of
 * each side's own team id. An empty list is the file having nothing for this competition, never a zero.
 */
data class LeagueScorers(val rows: List<LeagueScorerRow>)

/** squad of team_stats.json. All four values arrive as printed strings in the file and are read as numbers where they are numbers. */
data class Squad(
    val size: Int? = null,
    val foreign: Int? = null,
    val avgAge: Double? = null,
    val marketValue: String? = null
) {
    val isEmpty: Boolean get() = size == null && foreign == null && avgAge == null && marketValue == null
}
