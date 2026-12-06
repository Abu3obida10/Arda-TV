package com.uobidah.madridlauncher.data

import org.json.JSONObject

/**
 * team_crests.json: ys_team_id -> crest url. match_center carries a FotMob id
 * for only some teams (193 of 481 teams in the current feed have none), so the
 * crest comes from here first and from the FotMob CDN only when this book has
 * no entry.
 */
object CrestBook {
    @Volatile private var byYs: Map<Int, String> = emptyMap()

    fun set(raw: String) {
        val out = HashMap<Int, String>()
        val arr = JSONObject(raw).optJSONArray("teams") ?: return
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            val url = t.optString("crest").takeIf { it.isNotBlank() && it != "null" } ?: continue
            out[t.optInt("ys_team_id")] = url
        }
        byYs = out
    }

    fun url(ysId: Int?): String? = ysId?.let { byYs[it] }
    val size: Int get() = byYs.size
}

data class StatRow(val label: String, val home: String, val away: String, val homeShare: Float)

/** match_stats.json: per match list of stat rows, keyed by "date|HH:mm|ys:home|ys:away" (UTC kickoff). */
object StatsBook {
    @Volatile private var byKey: Map<String, List<StatRow>> = emptyMap()
    private val SHOW = listOf("possession", "shots", "shots_on_target", "corners", "fouls", "yellow_cards", "red_cards", "offsides")

    fun set(raw: String) {
        val out = HashMap<String, List<StatRow>>()
        val arr = JSONObject(raw).optJSONArray("matches") ?: return
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val stats = m.optJSONArray("stats") ?: continue
            val rows = ArrayList<Pair<Int, StatRow>>()
            for (j in 0 until stats.length()) {
                val s = stats.optJSONObject(j) ?: continue
                val idx = SHOW.indexOf(s.optString("key"))
                if (idx < 0 || s.isNull("home") || s.isNull("away")) continue
                val h = s.opt("home").toString().removeSuffix("%").toDoubleOrNull() ?: continue
                val a = s.opt("away").toString().removeSuffix("%").toDoubleOrNull() ?: continue
                val pct = s.optString("key") == "possession"
                val total = h + a
                rows += idx to StatRow(
                    s.optString("label_ar"),
                    fmt(h) + if (pct) "%" else "",
                    fmt(a) + if (pct) "%" else "",
                    if (total > 0) (h / total).toFloat() else 0.5f,
                )
            }
            if (rows.isNotEmpty()) out[m.optString("match_key")] = rows.sortedBy { it.first }.map { it.second }
        }
        byKey = out
    }

    private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()

    fun forMatch(m: MatchInfo): List<StatRow> {
        val k = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd|HH:mm")
            .withZone(java.time.ZoneOffset.UTC).format(m.kickoff) + "|ys:${m.home.ysId}|ys:${m.away.ysId}"
        return byKey[k].orEmpty()
    }
}
