package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.Side
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.Test

/**
 * The team ids the crest is joined on come from match_center.json, per match, and from nowhere else. This is the file
 * that carries them: match_live has no team ids and match_channels carries slugs, which the crest file does not key on.
 * The same read carries the scorers' faces, which no other published file has.
 *
 * Written as the case that bit him: two clubs both named الأهلي, whose rows must give two different ids.
 */
class MatchCenterIdsTest {
    private val json = """
    {"schema":4,"matches":[
      {"match_key":"2026-11-29|16:00|al-ahly-egypt|primeiro-de-agosto","home_ar":"الأهلي","away_ar":"بريميرو دي أغوستو",
       "home_team_id":101745,"away_team_id":101667,"home_fotmob_id":null,"away_fotmob_id":null,
       "scorers":{"home":[{"player":"محمود صلاح","minute":15,"type":"penalty_goal","photo":"https://semedia.filgoal.com/Photos/Person/Medium/244158.png"},
                          {"player":"أشرف بنشرقي","minute":32,"type":"goal","photo":null}],"away":[]}},
      {"match_key":"2026-11-29|18:00|al-ahli-saudi|al-faisaly","home_ar":"الأهلي","away_ar":"الفيصلي",
       "home_team_id":2530,"away_team_id":205687,"home_fotmob_id":2530,"away_fotmob_id":205687},
      {"match_key":"2026-12-06|16:00|asko-kara|al-ahly-egypt","home_ar":"أسكو كارا","away_ar":"الأهلي",
       "home_team_id":null,"away_team_id":101745}
    ]}
    """

    @Test
    fun twoClubsNamedAlAhliGetTheirOwnIds() {
        val ids = MatchCenterParser.parse(json).value!!.teamIds
        assertEquals("101745", ids["2026-11-29|16:00|al-ahly-egypt|primeiro-de-agosto"]!!.home)
        assertEquals("2530", ids["2026-11-29|18:00|al-ahli-saudi|al-faisaly"]!!.home)
    }

    @Test
    fun anIdTheFileDoesNotPublishStaysNull() {
        val row = MatchCenterParser.parse(json).value!!.teamIds["2026-12-06|16:00|asko-kara|al-ahly-egypt"]!!
        assertNull(row.home, "a missing id must stay missing: a filled one would draw another club's crest")
        assertEquals("101745", row.away)
    }

    @Test
    fun aFileOfAnotherSchemaIsNotRead() {
        assertNull(MatchCenterParser.parse("""{"schema":3,"matches":[]}""").value)
    }

    @Test
    fun theScorersFaceAndKindComeFromTheCentreRow() {
        val g = MatchCenterParser.parse(json).value!!.goals["2026-11-29|16:00|al-ahly-egypt|primeiro-de-agosto"]!!
        assertEquals(2, g.size)
        assertEquals("penalty_goal", g[0].type)
        assertEquals("https://semedia.filgoal.com/Photos/Person/Medium/244158.png", g[0].photo)
        assertNull(g[1].photo, "a goal with no face in the file must stay faceless")
    }

    @Test
    fun aFaceAndItsKindAreJoinedOnTheSideTheMinuteAndTheScorer() {
        val goals = listOf(
            Goal("محمود صلاح", Side.HOME, 15, null, "goal", null, null),
            Goal("لاعب آخر", Side.AWAY, 60, null, "goal", null, null)
        )
        val center = listOf(CenterGoal(true, "محمود صلاح", 15, "penalty_goal", "https://x/1.png"))
        val out = CardJoin.withFaces(goals, center)
        assertEquals("penalty", out[0].type, "a penalty drawn as an open-play goal is the kind of detail he reads")
        assertEquals("https://x/1.png", out[0].scorerImage)
        assertNull(out[1].scorerImage, "a goal the centre does not name must draw no face")
        assertEquals("goal", out[1].type)
    }

    @Test
    fun aGoalTheCentreNamesOnTheOtherSideTakesNothing() {
        val goals = listOf(Goal("محمود صلاح", Side.HOME, 15, null, "goal", null, null))
        val center = listOf(CenterGoal(false, "محمود صلاح", 15, "penalty_goal", "https://x/1.png"))
        assertNull(CardJoin.withFaces(goals, center)[0].scorerImage, "the join must not take a row from the other side")
    }
}
