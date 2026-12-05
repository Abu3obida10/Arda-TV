package com.uobidah.madridtv.screendetails

import org.json.JSONObject
import kotlin.math.roundToInt

/** Where a player's displayed name came from, so a page can tell a real name from a URL slug. */
enum class NameSource { NAME, LATIN, SLUG }

/**
 * One player of a lineup. [position] is decoration: the feed only labels the codes it has evidence for, so a player
 * without one is drawn from his [x] and [y] and nothing shifts. [number] is a string, never a number.
 */
data class XiPlayer(
    val id: String?,
    val name: String,
    val number: String?,
    val position: String?,
    /**
     * The formation grid position, published 0 to 100 on each axis. [x] is DEPTH: 0 is the team's own goal and 100 the
     * opponent's, which is why a keeper sits at x 10. [y] is ACROSS the pitch. Swapping them draws the keeper on the
     * wing, which looks plausible enough that nobody catches it.
     */
    val x: Int?,
    val y: Int?,
    val from: NameSource
)

/**
 * Which frame the published coordinates are in. This is an input from whoever supplies them, never an assumption: two
 * sources that disagree about orientation look fine until the source changes and every side mirrors at once.
 *
 * - [PAGE] is this page's own frame: x is DEPTH with 0 at the side's own goal and 100 at the opponent's, y is ACROSS.
 *   The FotMob sheets the page draws today publish in this frame, already per side.
 * - [SHARED] is the live worker's frame (365): both teams arrive in the same orientation, keeper at y 0 and attack at
 *   y 99, with x across the pitch 0 to 100. The home side needs its axes swapped into the page's frame; the away side
 *   additionally has to be turned round, y 100-y and x 100-x, or both teams are drawn on the same half facing the same
 *   way.
 */
enum class PitchFrame { PAGE, SHARED }

/** The state of one side's sheet, as the feed says it: nothing yet, a projection, or the confirmed eleven. */
enum class SheetState { NOT_YET, PROBABLE, CONFIRMED }

data class XiSide(val formation: String?, val state: SheetState, val starters: List<XiPlayer>)

/**
 * A lineup for one fixture. There is one shape and one key: a projection and a confirmed sheet are the same object
 * earlier and later in its life, which the feed says with its own status field rather than with a second key.
 */
data class LineupXi(val home: XiSide, val away: XiSide) {
    val isEmpty: Boolean get() = home.starters.isEmpty() && away.starters.isEmpty()
    val isProbable: Boolean get() = home.state == SheetState.PROBABLE || away.state == SheetState.PROBABLE
}

/**
 * Reads a fixture's lineup out of the detail payload, for THIS match only.
 *
 * Name falls back name, then name_latin, then slug, because that is what the feed fills at each stage of a sheet's
 * life: a projection has Latin names and a number, a confirmed sheet has the Arabic name and a slug and no number. A
 * slug is URL-safe rather than a display name, so its hyphens become spaces and any percent-encoding is decoded; the
 * player keeps a mark saying the name came from a slug, so a page can treat it as the last resort it is.
 */
object LineupReader {

    fun forMatch(root: JSONObject?, matchKey: String, frame: PitchFrame = PitchFrame.PAGE): LineupXi? {
        if (root == null) return null
        val f = fixture(root, matchKey) ?: return null
        val lineup = f.optJSONObject("lineup") ?: return null
        val map = positions(root)
        val out = LineupXi(
            home = side(lineup.optJSONObject("home"), map, frame, away = false),
            away = side(lineup.optJSONObject("away"), map, frame, away = true)
        )
        return if (out.isEmpty) null else out
    }

    /** The fixture's own row, keyed by match id or found in a list by its match_key. Never index 0. */
    private fun fixture(o: JSONObject, matchKey: String): JSONObject? {
        if (matchKey.isBlank()) return null
        o.optJSONObject(matchKey)?.let { return it }
        for (name in listOf("fixtures", "matches")) {
            val v = o.opt(name)
            if (v is JSONObject) v.optJSONObject(matchKey)?.let { return it }
            if (v is org.json.JSONArray) for (i in 0 until v.length()) {
                val f = v.optJSONObject(i) ?: continue
                if (f.optString("match_key") == matchKey || f.optString("key") == matchKey) return f
            }
        }
        if (o.optString("match_key") == matchKey) return o
        return null
    }

    /** The doc-level position map: the only codes with evidence behind them. An unknown code gets no label. */
    private fun positions(root: JSONObject): Map<String, String> {
        val m = root.optJSONObject("position_map") ?: return emptyMap()
        val out = HashMap<String, String>()
        for (k in m.keys()) {
            val v = m.optString(k).takeIf { it.isNotBlank() } ?: continue
            out[k] = v
        }
        return out
    }

    /**
     * A field as the feed means it: absent, JSON null, or the four letters the JSON library prints for a null, all mean
     * no value. Without this an explicit null arrives as the string "null" and the page prints the word instead of the
     * name that sits in the next field along, which is how a fallback chain silently stops falling back.
     */
    private fun str(o: JSONObject, key: String): String? {
        if (!o.has(key) || o.isNull(key)) return null
        val v = o.optString(key).trim()
        return v.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private fun side(s: JSONObject?, map: Map<String, String>, frame: PitchFrame, away: Boolean): XiSide {
        if (s == null) return XiSide(null, SheetState.NOT_YET, emptyList())
        val state = when (str(s, "lineup_status") ?: str(s, "status")) {
            "confirmed" -> SheetState.CONFIRMED
            "probable" -> SheetState.PROBABLE
            else -> if (s.optBoolean("is_probable", false)) SheetState.PROBABLE else SheetState.NOT_YET
        }
        val list = s.optJSONArray("starters")
        val players = ArrayList<XiPlayer>()
        if (list != null) for (i in 0 until list.length()) {
            val p = list.optJSONObject(i) ?: continue
            val named = player(p, map, frame, away) ?: continue
            players += named
        }
        return XiSide(str(s, "formation"), state, players)
    }

    private fun player(p: JSONObject, map: Map<String, String>, frame: PitchFrame, away: Boolean): XiPlayer? {
        val name = str(p, "name")
        val latin = str(p, "name_latin")
        val slug = str(p, "slug")
        val shown: String
        val from: NameSource
        when {
            name != null -> { shown = name; from = NameSource.NAME }
            latin != null -> { shown = latin; from = NameSource.LATIN }
            slug != null -> { shown = display(slug); from = NameSource.SLUG }
            else -> return null   // a row with no name at all is not a player on a pitch
        }
        val rawX = coordinate(p, "x")
        val rawY = coordinate(p, "y")
        // The one place a source's orientation is turned into the page's. Nothing above this line has to know which
        // frame the sheet arrived in.
        val x: Int?
        val y: Int?
        when {
            frame == PitchFrame.PAGE -> { x = rawX; y = rawY }
            rawX == null || rawY == null -> { x = null; y = null }
            away -> { x = 100 - rawY; y = 100 - rawX }
            else -> { x = rawY; y = rawX }
        }
        return XiPlayer(
            id = str(p, "id"),
            name = shown,
            number = str(p, "number"),
            position = label(str(p, "position") ?: "", map),
            x = x,
            y = y,
            from = from
        )
    }

    /**
     * A grid coordinate as a 0..1 fraction. The feed publishes 0.1, 0.292, 0.875, so a value above 1 is read as a
     * percentage and scaled rather than taken at face value, and anything outside 0..100 is no coordinate at all: a
     * player the feed could not place is drawn as unplaceable, never at the corner, because 0,0 is a claim.
     */
    private fun coordinate(p: JSONObject, key: String): Int? {
        if (!p.has(key) || p.isNull(key)) return null
        val v = p.optDouble(key, Double.NaN)
        if (v.isNaN()) return null
        // Read as published: 0 to 100 on the grid. There is no per-player unit check, because a keeper can legitimately
        // sit at x 1 - one percent off his own line - and scaling that to 100 would put him at the opponent's goal in a
        // picture that still looks like a pitch. Anything outside the grid is no coordinate at all, never a guess.
        return v.roundToInt().takeIf { it in 0..100 }
    }

    /** A position the map knows, a label the feed already published, or nothing at all. Never a guess. */
    private fun label(raw: String, map: Map<String, String>): String? {
        val v = raw.trim()
        if (v.isEmpty()) return null
        map[v]?.let { return it }
        return v.takeIf { it.length in 2..3 && it.all { c -> c.isUpperCase() } }
    }

    /** A slug is URL-safe, not a name: hyphens become spaces and percent-encoding is decoded. */
    fun display(slug: String): String =
        java.net.URLDecoder.decode(slug, "UTF-8").replace('-', ' ').replace('_', ' ').trim()
}
