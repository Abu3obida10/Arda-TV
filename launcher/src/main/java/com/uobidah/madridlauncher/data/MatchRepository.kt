package com.uobidah.madridlauncher.data

import android.content.Context
import android.util.Log
import java.io.File
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Counters the owner asked for: how often the feed answers 200 vs 304. */
data class FeedHealth(
    val requests: Int = 0,
    val notModified: Int = 0,
    val ok: Int = 0,
    val failures: Int = 0,
    val consecutiveFailures: Int = 0,
    val lastError: String? = null,
    val lastSuccessAt: Instant? = null,
    val tickAgeSeconds: Long? = null,
    val seededFromCache: Boolean = false,
) {
    val conditionalShare: Float
        get() = if (requests == 0) 0f else notModified.toFloat() / requests
}

/**
 * One repository, one StateFlow. Composition never triggers a request: the
 * polling loop below owns every fetch, the UI only reads the latest state.
 *
 * Endpoints (owner's decision, 2026-12-06):
 *  - /live_ticks.json            root path; updates with kickoff. The /v1/file/
 *                                copy is a stale cache and is never used.
 *  - /v1/file/match_center.json  schedule, names, scorers, channel, crest ids.
 *  - /v1/file/match_live.json    deprecated; not touched.
 */
class MatchRepository(private val appContext: Context) {

    companion object {
        const val BASE = "https://madrid-live.mostafahassan1582000.workers.dev"
        const val LIVE_TICKS_URL = "$BASE/live_ticks.json"
        /** State, score and minute for every live match, a few KB. The fast read. */
        const val DIGEST_URL = "$BASE/live_digest.json"
        const val MATCH_CENTER_URL = "$BASE/v1/file/match_center.json"

        const val LIVE_INTERVAL_MS = 20_000L
        const val IDLE_INTERVAL_MS = 600_000L
        const val MAX_BACKOFF_MS = 300_000L
        const val CENTER_INTERVAL_MS = 30 * 60_000L
        /** The digest's cadence while one of the owner's clubs is playing. */
        const val DIGEST_INTERVAL_MS = 1_500L
        /** The event file is read at least this often during a live match. */
        const val TICKS_FLOOR_MS = 60_000L
        const val WINDOW_BEFORE_MIN = 30L
        const val WINDOW_AFTER_MIN = 160L
        private const val CLUB = "ريال مدريد"
        private const val TAG = "MatchRepository"
    }

    private val feed = MatchFeed(File(appContext.cacheDir, "matchfeed"))

    private val _island = MutableStateFlow<IslandState?>(null)
    val island: StateFlow<IslandState?> = _island

    /** The clubs the owner follows, in the order his cards must appear. */
    private val FOLLOWED_CLUBS = listOf(
        101745, // الأهلي
        10260,  // مانشستر يونايتد
        8633,   // ريال مدريد
    )

    private val _matches = MutableStateFlow<List<MatchInfo>>(emptyList())
    val matches: StateFlow<List<MatchInfo>> = _matches
    /** Exactly one slot per followed club, in order. Null until the first feed read. */
    private val _slots = MutableStateFlow<List<FollowedSlot>?>(null)
    val slots: StateFlow<List<FollowedSlot>?> = _slots
    private val _all = MutableStateFlow<List<MatchInfo>>(emptyList())
    /** Every fixture in the feed, for the full-schedule and channel screens. */
    val all: StateFlow<List<MatchInfo>> = _all

    private val _health = MutableStateFlow(FeedHealth())
    val health: StateFlow<FeedHealth> = _health

    private var job: Job? = null
    private var info: MatchInfo? = null
    /** Every fixture of a followed club from the last centre read. */
    private var followed: List<MatchInfo> = emptyList()
    private var tick: LiveTick? = null
    /** Whether a tick file has been read at least once. */
    private var ticksSeen = false
    private var lastCenterAt = 0L
    private var lastTicksAt = 0L
    /** The digest's rows, minus the stale ones, keyed by match key. */
    private var digest: Map<String, DigestRow> = emptyMap()
    private var digestChanged = false
    private var seenGoalSeq = -1

    fun start(scope: CoroutineScope) {
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.IO) {
            seedFromCache()
            var failures = 0
            while (isActive) {
                val nowMs = System.currentTimeMillis()
                if (info == null || nowMs - lastCenterAt > CENTER_INTERVAL_MS) refreshCenter()
                val live = inWindow(Instant.now())
                val digestOk = if (live) refreshDigest() else true
                // The 1.7 MB file carries the events, not the score, so it is read
                // when the digest says something changed and on a slow floor so a
                // quiet spell still gets its cards and substitutions.
                val ticksDue = !ticksSeen || digestChanged || nowMs - lastTicksAt > TICKS_FLOOR_MS
                val ok = if (ticksDue) refreshTicks().also { lastTicksAt = System.currentTimeMillis() } else digestOk
                failures = if (ok) 0 else failures + 1
                publish(Instant.now())
                val base = if (inWindow(Instant.now())) DIGEST_INTERVAL_MS else IDLE_INTERVAL_MS
                val wait = if (failures >= 3) {
                    minOf(MAX_BACKOFF_MS, LIVE_INTERVAL_MS shl (failures - 3))
                } else base
                delay(wait)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private fun inWindow(match: MatchInfo, now: Instant): Boolean {
        val kickoff = match.kickoff ?: return false
        val before = Duration.between(now, kickoff).toMinutes()
        val after = Duration.between(kickoff, now).toMinutes()
        return before <= WINDOW_BEFORE_MIN && after <= WINDOW_AFTER_MIN
    }

    /**
     * Live means live for any club the owner follows, not for the one match
     * picked for the island. Al Ahly kicking off has to put the app on the
     * 20-second clock exactly as a Madrid kickoff does.
     */
    private fun inWindow(now: Instant): Boolean = followed.any { inWindow(it, now) }

    /**
     * The id decides. The name is read only for a row that carries no id at all,
     * so the two can never disagree about the same fixture.
     */
    private fun isFollowed(m: MatchInfo): Boolean {
        val id = m.home.fotmobId ?: m.away.fotmobId
        return if (id != null) id in FOLLOWED_CLUBS else m.home.name == CLUB || m.away.name == CLUB
    }

    private fun seedFromCache() {
        feed.cached("team_crests")?.let { runCatching { CrestBook.set(it) } }
        val centerRaw = feed.cached("match_center")
        val ticksRaw = feed.cached("live_ticks")
        if (centerRaw != null) {
            val list = runCatching { MatchJson.matchList(centerRaw) }.getOrDefault(emptyList())
            followed = list.filter { isFollowed(it) }
            info = pickMatch(list, Instant.now())
            _all.value = list.map { it.withTick(tick) }
            _matches.value = clubMatches(list, Instant.now()).mapNotNull { it.match?.withTick(tick) }
            _slots.value = clubMatches(list, Instant.now())
                .map { it.copy(match = it.match?.withTick(tick)) }
            lastCenterAt = 0L
        }
        if (ticksRaw != null && info != null) {
            tick = runCatching { MatchJson.liveTick(ticksRaw, info!!.key) }.getOrNull()
        }
        _health.value = _health.value.copy(seededFromCache = centerRaw != null)
        publish(Instant.now())
    }

    init { StatsBook.cacheDir = File(appContext.cacheDir, "stats") }

    private fun refreshBooks() {
        runCatching {
            val c = feed.fetch("$BASE/v1/file/team_crests.json", "team_crests", feed.etag("team_crests"))
            (c.body ?: feed.cached("team_crests"))?.let { CrestBook.set(it) }
        }
    }

    private fun refreshCenter(): Boolean {
        refreshBooks()
        val res = feed.fetch(MATCH_CENTER_URL, "match_center", feed.etag("match_center"))
        countRequest(res, Diagnostics.MATCH_CENTER)
        val body = res.body ?: feed.cached("match_center") ?: return false
        if (res.error == null && res.body != null) {
            Diagnostics.success(
                Diagnostics.MATCH_CENTER,
                version = Diagnostics.versionOf(res.body, res.body.length),
                bytes = res.body.length,
            )
        } else if (res.error != null) {
            Diagnostics.failure(Diagnostics.MATCH_CENTER, res.error)
        }
        val list = runCatching { MatchJson.matchList(body) }.getOrElse {
            Log.w(TAG, "match_center parse failed: ${it.message}")
            return false
        }
        followed = list.filter { isFollowed(it) }
        val picked = pickMatch(list, Instant.now())
        if (picked != null) info = picked
        _all.value = list.map { it.withTick(tick) }
        _matches.value = clubMatches(list, Instant.now()).mapNotNull { it.match?.withTick(tick) }
        _slots.value = clubMatches(list, Instant.now())
            .map { it.copy(match = it.match?.withTick(tick)) }
        lastCenterAt = System.currentTimeMillis()
        return res.error == null
    }

    /** One row of live_digest.json: six fields, no events. */
    private data class DigestRow(
        val key: String,
        val status: String?,
        val scoreHome: Int?,
        val scoreAway: Int?,
        val minute: Int?,
        val stale: Boolean,
    )

    private fun intOrNull(o: JSONObject, name: String): Int? =
        if (o.has(name) && !o.isNull(name)) o.optInt(name) else null

    private fun parseDigest(raw: String): Map<String, DigestRow> {
        val root = JSONObject(raw)
        // The worker serves `matches`; the older draft shape was `rows`. Both are
        // accepted so a shape change cannot blank the screen without a word.
        val arr = root.optJSONArray("matches") ?: root.optJSONArray("rows") ?: return emptyMap()
        val out = HashMap<String, DigestRow>(arr.length() * 2)
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val key = o.optString("key").takeIf { it.isNotBlank() } ?: continue
            out[key] = DigestRow(
                key = key,
                status = o.optString("status").takeIf { it.isNotBlank() && it != "null" },
                scoreHome = intOrNull(o, "score_home"),
                scoreAway = intOrNull(o, "score_away"),
                minute = intOrNull(o, "minute"),
                stale = o.optBoolean("stale", false),
            )
        }
        return out
    }

    /**
     * The fast read: state, score and minute for every live match. A row with
     * `stale` set is dropped, never drawn: a frozen row is the most convincing
     * wrong answer this screen could give.
     */
    private fun refreshDigest(): Boolean {
        val res = feed.fetch(DIGEST_URL, "live_digest", feed.etag("live_digest"))
        if (res.notModified && digest.isNotEmpty()) return res.error == null
        val body = res.body ?: if (res.notModified) feed.cached("live_digest") else null
        if (body == null) return res.error == null
        val fresh = runCatching { parseDigest(body) }.getOrNull() ?: return false
        val usable = fresh.filterValues { !it.stale }
        digestChanged = usable.any { (k, v) ->
            val old = digest[k]
            old == null || old.status != v.status || old.scoreHome != v.scoreHome ||
                old.scoreAway != v.scoreAway || old.minute != v.minute
        }
        digest = usable
        applyDigest()
        return res.error == null
    }

    /**
     * The digest wins for state, score and minute; the tick file keeps the events.
     * A null score or a null minute holds what is already on screen - a shootout
     * before the kicks are known is a real state, and blanking the score during
     * it would be the worst moment to do it.
     */
    private fun applyDigest() {
        if (digest.isEmpty()) return
        fun merge(m: MatchInfo): MatchInfo {
            val d = digest[m.key] ?: return m
            return m.copy(
                scoreHome = d.scoreHome ?: m.scoreHome,
                scoreAway = d.scoreAway ?: m.scoreAway,
                minute = d.minute ?: m.minute,
                status = d.status ?: m.status,
            )
        }
        _all.value = _all.value.map { merge(it) }
        _matches.value = _matches.value.map { merge(it) }
        _slots.value = _slots.value?.map { slot -> slot.copy(match = slot.match?.let { merge(it) }) }
    }

    private fun refreshTicks(): Boolean {
        val res = feed.fetch(LIVE_TICKS_URL, "live_ticks", feed.etag("live_ticks"))
        countRequest(res, Diagnostics.LIVE_TICKS)
        if (res.error == null && res.body != null) {
            Diagnostics.success(
                Diagnostics.LIVE_TICKS,
                version = Diagnostics.versionOf(res.body, res.body.length),
                bytes = res.body.length,
            )
        } else if (res.error != null) {
            Diagnostics.failure(Diagnostics.LIVE_TICKS, res.error)
        }
        // A 304 means the file is byte-for-byte what we already applied, so a
        // 1 GB device does not parse 1.7 MB again for nothing.
        if (res.notModified && ticksSeen) return res.error == null
        val body = res.body ?: if (res.notModified) feed.cached("live_ticks") else null
        if (body != null) {
            // Every row, not the selected match: each card carries its own club's
            // tick, and withTick only takes the tick whose key matches the match.
            // A stale tick drawn over a centre row looks live and is not, so it
            // is dropped and the centre row is what the card shows.
            val ticks = runCatching { MatchJson.liveTicks(body) }.getOrNull()
                .orEmpty().filterValues { !it.stale }
            if (ticks.isNotEmpty()) {
                ticksSeen = true
                info?.let { i -> ticks[i.key]?.let { tick = it } }
                // The cards read the same lists as everything else, so the new
                // ticks have to reach them now, not at the next centre refresh.
                _all.value = _all.value.map { it.withTick(ticks[it.key]) }
                _matches.value = _matches.value.map { it.withTick(ticks[it.key]) }
                _slots.value = _slots.value?.map { slot ->
                    slot.copy(match = slot.match?.withTick(slot.match?.key?.let { ticks[it] }))
                }
            }
            digestChanged = false
            applyDigest()
        }
        return res.error == null
    }

    private fun countRequest(res: MatchFeed.Response, name: String) {
        val h = _health.value
        _health.value = h.copy(
            requests = h.requests + 1,
            notModified = h.notModified + if (res.notModified) 1 else 0,
            ok = h.ok + if (res.error == null && !res.notModified) 1 else 0,
            failures = h.failures + if (res.error != null) 1 else 0,
            consecutiveFailures = if (res.error == null) 0 else h.consecutiveFailures + 1,
            lastError = res.error ?: h.lastError,
            lastSuccessAt = if (res.error == null) Instant.now() else h.lastSuccessAt,
        )
    }

    private fun publish(now: Instant) {
        val match = info
        val t = tick
        if (match != null && t != null) {
            val freshGoal = t.goals.filter { it.seq > seenGoalSeq }
            val newest = freshGoal.maxByOrNull { it.seq }
            if (newest != null && seenGoalSeq >= 0) {
                _island.value = IslandState.GoalMoment(match, t, newest)
                seenGoalSeq = newest.seq
                return
            }
            seenGoalSeq = maxOf(seenGoalSeq, t.goals.maxOfOrNull { it.seq } ?: -1)
        }
        _island.value = MatchJson.resolve(match, t, now)
        _health.value = _health.value.copy(
            tickAgeSeconds = t?.generatedUtc?.let { Duration.between(it, now).seconds },
        )
    }

    /** Today's fixtures in Cairo, plus the next few if today is empty. */
    /**
     * One card per followed club, in this order. For each club: a live match
     * first, then its next kickoff, then its most recent finished match. Two
     * followed clubs meeting each other share a single card.
     */
    private fun clubMatches(list: List<MatchInfo>, now: Instant): List<FollowedSlot> =
        followedSlots(list, now)

    private fun dayMatches(list: List<MatchInfo>, now: Instant): List<MatchInfo> {
        val today = now.atZone(CairoZone).toLocalDate()
        val todayMatches = list
            .filter { it.kickoff?.atZone(CairoZone)?.toLocalDate() == today }
            .sortedBy { it.kickoff ?: java.time.Instant.MAX }
        if (todayMatches.isNotEmpty()) return todayMatches.take(8)
        return list.filter { it.kickoff?.isAfter(now) == true }.sortedBy { it.kickoff ?: java.time.Instant.MAX }.take(8)
    }

    /** Live first, then the nearest upcoming match of any club the owner follows. */
    private fun pickMatch(list: List<MatchInfo>, now: Instant): MatchInfo? {
        val mine = list.filter { isFollowed(it) }
        mine.firstOrNull { inWindow(it, now) }?.let { return it }
        return mine.filter { it.kickoff?.isAfter(now) == true }.minByOrNull { it.kickoff ?: java.time.Instant.MAX }
    }
}

data class FollowedSlot(val clubId: Int, val clubName: String, val match: MatchInfo?)

private val FOLLOWED = listOf(
    101745 to "الأهلي",
    10260 to "مانشستر يونايتد",
    8633 to "ريال مدريد",
)

/**
 * Three slots, always the same three clubs in the same order. Per club: a live
 * match, else one that finished in the last 4 hours, else its next kickoff,
 * else its latest result. A club with nothing in the feed gets an empty slot.
 * No slot is ever filled with another club's match.
 */
fun followedSlots(list: List<MatchInfo>, now: Instant): List<FollowedSlot> =
    FOLLOWED.map { (id, name) ->
        val mine = list.filter { it.home.fotmobId == id || it.away.fotmobId == id }
        val pick = mine.firstOrNull { it.status == "live" }
            ?: mine.filter { it.status == "finished" && it.kickoff?.isAfter(now.minusSeconds(4 * 3600)) == true }.maxByOrNull { it.kickoff ?: java.time.Instant.MIN }
            ?: mine.filter { it.kickoff?.isAfter(now) == true }.minByOrNull { it.kickoff ?: java.time.Instant.MAX }
            ?: mine.filter { it.status == "finished" }.maxByOrNull { it.kickoff ?: java.time.Instant.MIN }
        FollowedSlot(id, name, pick)
    }
