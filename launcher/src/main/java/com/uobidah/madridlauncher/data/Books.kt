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
        Diagnostics.success(Diagnostics.TEAM_CRESTS, version = "teams " + out.size, bytes = raw.length)
    }

    fun url(ysId: Int?): String? = ysId?.let { byYs[it] }
    val size: Int get() = byYs.size
}

data class StatRow(
    val label: String,
    val home: String,
    val away: String,
    val homeShare: Float,
    /** True when this row exists in the approved 14-row design table. */
    val core: Boolean = true,
)

/** One past meeting between the two sides, straight from the feed. */
data class H2hMeeting(
    val dateUtc: String?,
    val competition: String?,
    val home: String?,
    val away: String?,
    val homeGoals: Int?,
    val awayGoals: Int?,
)

/**
 * match_stats.json is 3.2 MB, so nothing from it is held globally. When a detail
 * screen opens, the file is read once, only that match's rows are kept, and the
 * rows are cached on disk per match. The big text and parsed tree are dropped.
 */
object StatsBook {
    private const val URL = "https://madrid-live.mostafahassan1582000.workers.dev/v1/file/match_stats.json"
    /**
     * Every stat the feed publishes, in the order the approved screen shows them.
     * [core] = the row exists in the approved design's 14-row table; the rest are
     * real feed rows the owner asked to keep ("عايز كل التفاصيل"), shown in an
     * "أرقام إضافية" group instead of being dropped.
     */
    private val SHOW: List<Triple<String, Boolean, Int>> = listOf(
        Triple("possession", true, 0),
        Triple("shots", true, 1),
        Triple("shots_on_target", true, 2),
        Triple("shots_off_target", true, 3),
        Triple("blocked_shots", true, 4),
        Triple("passes", true, 5),
        Triple("accurate_passes", true, 6),
        Triple("fouls", true, 7),
        Triple("keeper_saves", true, 8),
        Triple("yellow_cards", true, 9),
        Triple("red_cards", true, 10),
        Triple("corners", false, 11),
        Triple("offsides", false, 12),
        Triple("tackles", false, 13),
        Triple("interceptions", false, 14),
        Triple("clearances", false, 15),
        Triple("xg", false, 16),
        Triple("pass_accuracy", false, 17),
    )
    private val memory = android.util.LruCache<String, List<StatRow>>(8)
    @Volatile var cacheDir: java.io.File? = null
    /** Tests only: serve this text instead of the network. */
    @Volatile var rawOverride: String? = null

    fun key(m: MatchInfo): String =
        java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd|HH:mm")
            .withZone(java.time.ZoneOffset.UTC)
            .format(m.kickoff ?: java.time.Instant.EPOCH) + "|ys:${m.home.ysId}|ys:${m.away.ysId}"

    suspend fun load(m: MatchInfo): List<StatRow> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val k = key(m)
        memory.get(k)?.let { return@withContext it }
        val file = cacheDir?.let { java.io.File(it, "stats-" + k.hashCode().toUInt().toString(16) + ".json") }
        if (file != null && file.isFile) {
            val rows = runCatching { decode(file.readText()) }.getOrNull()
            if (rows != null) { memory.put(k, rows); return@withContext rows }
        }
        val raw = rawOverride ?: download()
        if (raw == null) {
            // A feed that can fail and leaves no trace is the thing the
            // diagnostics screen exists to prevent. match_stats renders a match
            // detail, so its failures belong on that screen too.
            Diagnostics.failure(Diagnostics.MATCH_STATS, "fetch failed for " + m.key)
            return@withContext emptyList()
        }
        val rows = parse(raw, k)
        if (rows.isEmpty()) {
            Diagnostics.failure(Diagnostics.MATCH_STATS, "no stats for " + m.key)
        } else {
            Diagnostics.success(Diagnostics.MATCH_STATS, version = "rows " + rows.size, bytes = raw.length)
        }
        if (file != null && rows.isNotEmpty()) runCatching { file.parentFile?.mkdirs(); file.writeText(encode(rows)) }
        if (rows.isNotEmpty()) memory.put(k, rows)
        rows
    }

    private fun download(): String? = runCatching {
        val c = java.net.URL(URL).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 20000
        c.setRequestProperty("Accept-Encoding", "gzip")
        try {
            if (c.responseCode !in 200..299) null else {
                val raw = c.inputStream
                val st = if (c.contentEncoding?.contains("gzip", true) == true) java.util.zip.GZIPInputStream(raw) else raw
                st.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
        } finally { c.disconnect() }
    }.getOrNull()

    fun parse(raw: String, key: String): List<StatRow> {
        val arr = JSONObject(raw).optJSONArray("matches") ?: return emptyList()
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            if (m.optString("match_key") != key) continue
            val stats = m.optJSONArray("stats") ?: return emptyList()
            val rows = ArrayList<Pair<Int, StatRow>>()
            for (j in 0 until stats.length()) {
                val s = stats.optJSONObject(j) ?: continue
                val spec = SHOW.firstOrNull { it.first == s.optString("key") } ?: continue
                if (s.isNull("home") || s.isNull("away")) continue
                val h = s.opt("home").toString().removeSuffix("%").toDoubleOrNull() ?: continue
                val a = s.opt("away").toString().removeSuffix("%").toDoubleOrNull() ?: continue
                val pct = s.optString("key") in setOf("possession", "pass_accuracy")
                val total = h + a
                rows += spec.third to StatRow(
                    s.optString("label_ar"), fmt(h) + if (pct) "%" else "", fmt(a) + if (pct) "%" else "",
                    if (total > 0) (h / total).toFloat() else 0.5f, spec.second,
                )
            }
            return rows.sortedBy { it.first }.map { it.second }
        }
        return emptyList()
    }

    /** The meetings block of the same file, for the head-to-head card. */
    suspend fun loadH2h(m: MatchInfo): List<H2hMeeting> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val raw = rawOverride ?: download() ?: return@withContext emptyList()
        parseH2h(raw, key(m))
    }

    fun parseH2h(raw: String, key: String): List<H2hMeeting> {
        val arr = JSONObject(raw).optJSONArray("matches") ?: return emptyList()
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            if (m.optString("match_key") != key) continue
            val meetings = m.optJSONObject("h2h")?.optJSONArray("meetings") ?: return emptyList()
            val out = ArrayList<H2hMeeting>(meetings.length())
            for (j in 0 until meetings.length()) {
                val o = meetings.optJSONObject(j) ?: continue
                out += H2hMeeting(
                    dateUtc = o.optString("dateUtc").takeIf { it.isNotBlank() },
                    competition = o.optString("competition").takeIf { it.isNotBlank() },
                    home = o.optString("home").takeIf { it.isNotBlank() },
                    away = o.optString("away").takeIf { it.isNotBlank() },
                    homeGoals = if (o.isNull("homeGoals")) null else o.optInt("homeGoals"),
                    awayGoals = if (o.isNull("awayGoals")) null else o.optInt("awayGoals"),
                )
            }
            return out
        }
        return emptyList()
    }

    private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()
    private fun encode(rows: List<StatRow>) = org.json.JSONArray(rows.map { org.json.JSONArray(listOf(it.label, it.home, it.away, it.homeShare.toDouble())) }).toString()
    private fun decode(t: String): List<StatRow> {
        val a = org.json.JSONArray(t)
        return (0 until a.length()).map { val r = a.getJSONArray(it); StatRow(r.getString(0), r.getString(1), r.getString(2), r.getDouble(3).toFloat()) }
    }
}
