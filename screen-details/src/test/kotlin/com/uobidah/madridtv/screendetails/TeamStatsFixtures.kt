package com.uobidah.madridtv.screendetails

import org.json.JSONObject

/**
 * Real rows of team_stats.json (schema 1), copied from the published file and trimmed to the fields the team block
 * reads. Nothing here is invented: every number and name below is what the file prints for that fixture.
 *
 * Three shapes the file actually contains:
 *  - [full]    both sides carry a standings row, the season block, form, a scorer, an assister, a coach and a squad.
 *  - [half]    one side has a standings row and no season block (2 of the 196 sides in the file look like this), and
 *              it publishes a real 0 for played and goals_for while goals_against is absent.
 *  - [neither] neither side has a standings row or a season block: one coach, and nothing else.
 */
object TeamStatsFixtures {
    const val FULL_ID = "5868152"
    const val FULL_KEY = "2026-12-06|15:15|athletic-club|real-madrid"
    const val HALF_ID = "60792316"
    const val HALF_KEY = "2026-12-05|13:00|red-arrows-fc|as-maniema-union"
    const val NEITHER_ID = "6615121"
    const val NEITHER_KEY = "2026-12-05|15:00|york-city|carlisle-united"

    const val FULL_JSON = """{"match_key":"2026-12-06|15:15|athletic-club|real-madrid","home":{"ys_team_id":"8315","position":9,"played":13,"won":5,"drawn":4,"lost":4,"goals_for":19,"goals_against":15,"goal_diff":4,"points":19,"stats_competition_ar":"الدوري الإسباني","clean_sheets":5,"yellow_cards":26,"red_cards":2,"penalties":2,"penalties_missed":1,"disallowed_goals":0,"own_goals":0,"woodwork":6,"avg_possession":54.54,"shots_per_match":15.08,"shots_on_target_per_match":4.54,"form_last5":[{"ys_match_id":"6757997","result":"W","home_ar":"نومانسيا","score_home":0,"score_away":2,"away_ar":"أتلتيك بلباو"},{"ys_match_id":"5868147","result":"W","home_ar":"ملقا","score_home":3,"score_away":4,"away_ar":"أتلتيك بلباو"},{"ys_match_id":"5868132","result":"L","home_ar":"أتلتيك بلباو","score_home":0,"score_away":1,"away_ar":"إسبانيول"}],"top_scorers":[{"rank":15,"player_ar":"أليكس بيرينغر","ys_player_id":"574629","value":5}],"top_assists":[{"rank":11,"player_ar":"أليكس بيرينغر","ys_player_id":"574629","value":4}],"coach":{"name_ar":"إيدين تيرزيتش","ys_coach_id":"1216045"},"squad":{"squad_size":"26","foreign_players":"5","avg_age":"26.2","market_value":"€ 229.8M"}},"away":{"ys_team_id":"8633","position":2,"played":15,"won":12,"drawn":0,"lost":3,"goals_for":38,"goals_against":13,"goal_diff":25,"points":36,"stats_competition_ar":"الدوري الإسباني","clean_sheets":5,"yellow_cards":29,"red_cards":3,"penalties":3,"penalties_missed":2,"disallowed_goals":4,"own_goals":0,"woodwork":12,"avg_possession":55.53,"shots_per_match":18.2,"shots_on_target_per_match":7.4,"form_last5":[{"ys_match_id":"5868239","result":"W","home_ar":"ريال سوسيداد","score_home":0,"score_away":4,"away_ar":"ريال مدريد"},{"ys_match_id":"5868148","result":"L","home_ar":"ريال مدريد","score_home":1,"score_away":2,"away_ar":"ألافيس"},{"ys_match_id":"6106243","result":"W","home_ar":"ريال مدريد","score_home":5,"score_away":1,"away_ar":"آيندهوفن"}],"top_scorers":[{"rank":2,"player_ar":"كيليان مبابي","ys_player_id":"701154","value":14},{"rank":18,"player_ar":"جود بيلينغهام","ys_player_id":"1077894","value":5}],"top_assists":[{"rank":3,"player_ar":"أردا غولر","ys_player_id":"1253890","value":6},{"rank":9,"player_ar":"جود بيلينغهام","ys_player_id":"1077894","value":4},{"rank":18,"player_ar":"كيليان مبابي","ys_player_id":"701154","value":3},{"rank":19,"player_ar":"يان ديوماندي","ys_player_id":"1735453","value":3}],"coach":{"name_ar":"جوزيه مورينيو","ys_coach_id":"78719"},"squad":{"squad_size":"27","foreign_players":"21","avg_age":"25.6","market_value":"€ 1.4B"}}}"""
    const val HALF_JSON = """{"match_key":"2026-12-05|13:00|red-arrows-fc|as-maniema-union","home":{"ys_team_id":"102134","position":2,"played":0,"won":0,"drawn":0,"lost":0,"goals_for":0,"goal_diff":0,"points":0,"form_last5":[{"ys_match_id":"41871791","result":"L","home_ar":"كايزر تشيفز","score_home":1,"score_away":0,"away_ar":"ريد أروز"},{"ys_match_id":"32537348","result":"W","home_ar":"ريد أروز","score_home":1,"score_away":0,"away_ar":"كايزر تشيفز"},{"ys_match_id":"4616828","result":"L","home_ar":"مازيمبي","score_home":2,"score_away":1,"away_ar":"ريد أروز"}]},"away":{"ys_team_id":"164856","position":1,"played":1,"won":1,"drawn":0,"lost":0,"goals_for":2,"goals_against":0,"goal_diff":2,"points":3,"stats_competition_ar":"كأس الكونفيدرالية","clean_sheets":1,"yellow_cards":0,"red_cards":0,"penalties":0,"penalties_missed":0,"disallowed_goals":0,"own_goals":0,"woodwork":0,"avg_possession":47.0,"shots_per_match":16.0,"shots_on_target_per_match":7.0,"form_last5":[{"ys_match_id":"29702177","result":"W","home_ar":"مانيما","score_home":2,"score_away":0,"away_ar":"سينجيدا"},{"ys_match_id":"69229324","result":"W","home_ar":"مانيما","score_home":4,"score_away":1,"away_ar":"كابوسكورب"},{"ys_match_id":"53791415","result":"W","home_ar":"كابوسكورب","score_home":1,"score_away":4,"away_ar":"مانيما"}]}}"""
    const val NEITHER_JSON = """{"match_key":"2026-12-05|15:00|york-city|carlisle-united","home":{"ys_team_id":"9916","form_last5":[{"ys_match_id":"6469312","result":"W","home_ar":"يورك سيتي","score_home":4,"score_away":0,"away_ar":"نورثامبتون تاون"},{"ys_match_id":"5820080","result":"L","home_ar":"يورك سيتي","score_home":0,"score_away":2,"away_ar":"كراولي تاون"},{"ys_match_id":"5898845","result":"L","home_ar":"يورك سيتي","score_home":1,"score_away":5,"away_ar":"سندرلاند"}]},"away":{"ys_team_id":"10196","form_last5":[{"ys_match_id":"6469315","result":"W","home_ar":"كارلايل يونايتد","score_home":1,"score_away":0,"away_ar":"سالفورد سيتي"},{"ys_match_id":"4659104","result":"L","home_ar":"كارلايل يونايتد","score_home":0,"score_away":2,"away_ar":"ويغان أثليتيك"},{"ys_match_id":"4523905","result":"L","home_ar":"كارلايل يونايتد","score_home":0,"score_away":2,"away_ar":"ستوك سيتي"}],"coach":{"name_ar":"روبرت إليوت","ys_coach_id":"23979"}}}"""

    /**
     * The full fixture with a penalties count on its top-scorer rows and the faces from [fullWithFaces]: the shape
     * team_stats.json takes once the page prints that column beside the goals. The file carries no such column today, so
     * this is built here rather than claimed as a published row. مبابي has 3, which makes him the away side's leader;
     * بيرينغر has a published 0, which is a count and not a leader, so the home side of the row stays empty. It carries
     * the faces too, so one picture shows the row and the face slots together.
     */
    val fullWithPenalties: TeamStatsMatch get() {
        val m = fullWithFaces
        fun withCount(l: List<PlayerLine>) = l.map {
            when (it.playerId) {
                "574629" -> it.copy(penalties = 0)
                "701154" -> it.copy(penalties = 3)
                "1077894" -> it.copy(penalties = 1)
                else -> it
            }
        }
        val h = m.home
        val a = m.away
        return m.copy(home = h?.copy(scorers = withCount(h.scorers)), away = a?.copy(scorers = withCount(a.scorers)))
    }

    /** The published root shape: a schema, then a matches object keyed by ys_match_id. */
    fun root(id: String, row: String, schema: Int = 1): JSONObject =
        JSONObject("{\"schema\":" + schema + ",\"matches\":{\"" + id + "\":" + row + "}}")

    val full: TeamStatsMatch get() = TeamStatsReader.find(root(FULL_ID, FULL_JSON), FULL_KEY, null) ?: error("full fixture does not parse")
    val fullById: TeamStatsMatch get() = TeamStatsReader.find(root(FULL_ID, FULL_JSON), null, FULL_ID) ?: error("full fixture does not parse by id")
    val half: TeamStatsMatch get() = TeamStatsReader.find(root(HALF_ID, HALF_JSON), HALF_KEY, null) ?: error("half fixture does not parse")
    val neither: TeamStatsMatch get() = TeamStatsReader.find(root(NEITHER_ID, NEITHER_JSON), NEITHER_KEY, null) ?: error("neither fixture does not parse")

    /** The full fixture with every assist value at 0, the way the Egyptian second division publishes them. */
    val zeroAssists: TeamStatsMatch get() {
        val m = full
        val h = m.home
        val a = m.away
        fun zero(l: List<PlayerLine>) = l.map { it.copy(value = 0) }
        return m.copy(home = h?.copy(assists = zero(h.assists)), away = a?.copy(assists = zero(a.assists)))
    }

    /**
     * The full fixture with a face on two of its player rows: the shape team_stats.json takes once the publisher prints
     * one per player row. The file carries no photo on any of its 387 player rows today, so this is built here rather
     * than claimed as a published row; the two URLs are the ones league_scorers.json publishes for those player ids.
     */
    val fullWithFaces: TeamStatsMatch get() {
        val m = full
        fun withFace(l: List<PlayerLine>) = l.map {
            when (it.playerId) {
                "574629" -> it.copy(photo = "https://images.fotmob.com/image_resources/playerimages/574629.png")
                "701154" -> it.copy(photo = "https://images.fotmob.com/image_resources/playerimages/701154.png")
                else -> it
            }
        }
        val h = m.home
        val a = m.away
        return m.copy(home = h?.copy(scorers = withFace(h.scorers)), away = a?.copy(scorers = withFace(a.scorers)))
    }

    /** The full fixture with one real 0 left among non-zero assists, so the list still carries information. */
    val mixedAssists: TeamStatsMatch get() {
        val m = full
        val a = m.away
        return m.copy(away = a?.copy(assists = a.assists.mapIndexed { i, p -> if (i == 0) p.copy(value = 0) else p }))
    }
}
