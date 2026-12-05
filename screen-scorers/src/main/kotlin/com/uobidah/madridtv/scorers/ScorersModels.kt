package com.uobidah.madridtv.scorers

/**
 * One row of a top-fifteen list, exactly as the published file has it. Names are never translated, shortened or
 * edited, and an id is only ever the one the file carries: a crest is looked up by it, never by a name.
 */
data class ScPlayer(
    val rank: Int,
    val name: String,
    val teamAr: String?,
    val teamEn: String?,
    /** FotMob team id as published, kept as text so nothing is re-parsed. */
    val teamId: String?,
    /** FotMob player id as published, kept as text so nothing is re-parsed. */
    val playerId: String?,
    /** The published count: goals on the scorers list, assists on the assists list. */
    val value: Int,
    /** Matches played in the same season, when the file carries it. Null means the source did not say; never guessed. */
    val matches: Int? = null,
    /** Goals from the penalty spot, when the file carries it. Null is not zero: it means the source did not say. */
    val penalties: Int? = null
) {
    /** Arabic team name when published, else the source's own English name, else nothing. */
    val teamLabel: String get() = teamAr?.takeIf { it.isNotBlank() } ?: teamEn.orEmpty()

    /** The value per match, computed from the two published numbers only. Null when there is no matches count. */
    val perMatch: Double? get() = matches?.takeIf { it > 0 }?.let { value.toDouble() / it }
}

/** One competition as the file publishes it. [status] is the publisher's own word, never rewritten here. */
data class ScCompetition(
    val nameAr: String,
    val nameEn: String?,
    val leagueId: String?,
    val seasonLabel: String?,
    val status: String,
    val source: String?,
    val updated: String?,
    val scorers: List<ScPlayer>,
    val assists: List<ScPlayer>
)

enum class ScTab { SCORERS, ASSISTS }

/** A competition as the screen lists it. [available] is false when the source gave nothing for it. */
data class ScEntry(val competition: ScCompetition) {
    val name: String get() = competition.nameAr
    val available: Boolean get() = competition.scorers.isNotEmpty() || competition.assists.isNotEmpty()
    fun list(tab: ScTab): List<ScPlayer> = if (tab == ScTab.SCORERS) competition.scorers else competition.assists
}

/**
 * The layouts the owner picked between. [id] is what the preference stores and must never change once shipped;
 * [labelAr] is what the settings row shows.
 */
enum class ScDesign(val id: String, val labelAr: String) {
    PODIUM("podium", "المنصة"),
    CARDS("cards", "البطاقات"),
    BARS("bars", "الأعمدة")
}
