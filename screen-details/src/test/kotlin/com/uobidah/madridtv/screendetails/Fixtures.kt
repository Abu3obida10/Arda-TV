package com.uobidah.madridtv.screendetails

import com.uobidah.madridtv.contracts.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Test-only reader of the published fixtures. core-net owns the real parsing; this maps just enough for the page. */
object Fixtures {
    private fun load(name: String) = JSONObject(File("../fixtures/$name").readText())

    /**
     * A raw value as the contract can hold it: a JSON number, or text that is a plain number (no percent sign, no unit).
     * Text such as "34%" or "244 (81%)" is never parsed here: where the feed gives a numeric companion it is read from that.
     */
    fun num(v: Any?): Double? = when (v) {
        is Number -> v.toDouble()
        is String -> Regex("^\\s*(-?[0-9]+(?:\\.[0-9]+)?)\\s*$").find(v)?.groupValues?.get(1)?.toDouble()
        else -> null
    }

    /** One side of a stat: the companion (pass_accuracy_int, xg_num) when it is a number, else a plain-number value. An absent companion is the same as a null one. */
    private fun side(o: JSONObject, side: String): Double? {
        val comp = (o.optJSONObject("pass_accuracy_int") ?: o.optJSONObject("xg_num"))?.opt(side)
        return (comp as? Number)?.toDouble() ?: num(o.opt(side))
    }

    fun statMatch(key: String): JSONObject {
        val ms = load("match_stats.json").getJSONArray("matches")
        for (i in 0 until ms.length()) if (ms.getJSONObject(i).getString("match_key") == key) return ms.getJSONObject(i)
        error("no $key")
    }

    fun stats(m: JSONObject): List<StatRow> = StatsReader.read(m)

    /** One of three real rows (state live, finished, not_started) kept as a test resource, read the way core-net hands them over. */
    fun sample(state: String): JSONObject {
        val txt = Fixtures::class.java.getResourceAsStream("/match_stats_sample.json")!!.bufferedReader().readText()
        val ms = JSONObject(txt).getJSONArray("matches")
        for (i in 0 until ms.length()) if (ms.getJSONObject(i).getString("state") == state) return ms.getJSONObject(i)
        error("no sample $state")
    }

    fun h2h(m: JSONObject): List<H2hMeeting> {
        val a: JSONArray = m.optJSONObject("h2h")?.optJSONArray("meetings") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            H2hMeeting(it.getString("date_utc"), it.optString("competition").ifEmpty { null }, it.optString("home").ifEmpty { null },
                it.optString("away").ifEmpty { null }, if (it.isNull("home_goals")) null else it.getInt("home_goals"), if (it.isNull("away_goals")) null else it.getInt("away_goals"))
        }
    }

    private fun lineupSide(o: JSONObject?): TeamLineup? {
        o ?: return null
        fun players(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { p ->
            LineupPlayer(p.getString("name"), p.optString("slug").ifEmpty { null }, if (p.isNull("number")) null else p.optInt("number"), p.optString("pos").ifEmpty { null }, p.optString("reason").ifEmpty { null })
        } } ?: emptyList()
        return TeamLineup(o.optString("formation").ifEmpty { null }, o.optString("coach").ifEmpty { null }, players("starters"), players("bench"), players("absent"))
    }

    fun lineups(): Pair<TeamLineup?, TeamLineup?> {
        val rows = load("ys_lineups.json").getJSONArray("rows")
        for (i in 0 until rows.length()) {
            val r = rows.getJSONObject(i)
            val h = lineupSide(r.optJSONObject("home")); val a = lineupSide(r.optJSONObject("away"))
            if (h != null && a != null && h.bench.isNotEmpty() && h.absent.isNotEmpty()) return h to a
        }
        error("no full lineup row")
    }

    const val KEY = "2026-11-29|12:00|everton|liverpool"

    fun card(live: LiveScore? = null, goals: List<Goal> = emptyList()) = MatchCard(
        KEY, 1_795_953_600_000L, "الدوري الإنجليزي الممتاز", "الجولة 13", "إيفرتون", "ليفربول", "everton", "liverpool", null, null,
        live, goals, emptyList(), CommentatorState.UNKNOWN, null
    )

    fun live(status: LiveStatus, h: Int?, a: Int?, minute: String? = null) = LiveScore(
        KEY, null, "2026-11-29", 1_795_953_600_000L, "إيفرتون", "ليفربول", null, status, minute, h, a, null, null, null, null, "two_source_agree", null, 0L
    )

    fun fullDetails(): MatchDetails {
        val (h, a) = lineups()
        val goals = listOf(
            Goal("كالفرت لوين", Side.HOME, 23, null, "normal", null, null, scorerImage = "https://img.example/cl.png", assistAr = "جاك غريليش"),
            Goal("محمد صلاح", Side.AWAY, 45, 2, "penalty", null, null, scorerImage = "https://img.example/ms.png"),
            Goal("ريان غرافنبيرش", Side.AWAY, 78, null, "normal", null, null),
            Goal("هدف ملغى للاعب", Side.AWAY, 61, null, "normal", null, null, GoalState.CANCELLED, "ملغى بعد المراجعة")
        )
        val sm = statMatch(KEY)
        val teams = TeamInfoPair(
            TeamSideInfo("إيفرتون", "Everton", PlayerStat("كالفرت لوين", null, 6), PlayerStat("غاي", null, 3), TeamTable("الدوري الإنجليزي", null, 14, 15, 12, -4),
                listOf(FormEntry("W", "2 - 1"), FormEntry("D", "0 - 0"), FormEntry("L", "1 - 3")), TeamRating(6.9, 12, null), 1.1, 1.4),
            TeamSideInfo("ليفربول", "Liverpool", null, null, null, emptyList(), null, null, null)
        )
        return MatchDetails(KEY, 1_795_953_600_000L, "غوديسون بارك", "مايكل أوليفر", 1, 2, goals, h, a, YsStudio("مذيع تجريبي", listOf("محلل أول", "محلل ثانٍ"), null),
            stats(sm), "Everton", "Liverpool", h2h(sm), teams)
    }

    /** Everything optional is absent: the page must say so rather than draw zeros. */
    fun bareDetails() = MatchDetails(KEY, 1_795_953_600_000L, null, null, null, null, emptyList(), null, null, null)
}
