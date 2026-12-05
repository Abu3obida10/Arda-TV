package com.uobidah.madridtv.screendetails

import com.uobidah.madridtv.contracts.Side
import org.json.JSONArray
import org.json.JSONObject

/** Which card a card event is. `second_yellow` is its own kind, not a red: the feed says which, so the page draws which. */
enum class CardKind { YELLOW, RED, SECOND_YELLOW }

/**
 * One card from the detail payload's `cards[]`.
 *
 * [name] and [photo] are null when the payload's `name_state` is `pending`: the event happened, so the row is drawn with
 * its minute and its kind, and only the name and the face are absent. A row that vanished because the name is
 * unconfirmed would say nothing happened, which is a worse error than a row with no name on it.
 */
data class CardEvent(
    val minute: String,
    val side: Side,
    val kind: CardKind,
    val name: String?,
    val photo: String?,
    val pending: Boolean
)

/**
 * One substitution from `subs[]`. [inName] is the player who came on, which is the row's subject; [outName] is who went
 * off. Either is null when the payload is pending, and the row is still drawn with its minute.
 */
data class SubEvent(
    val minute: String,
    val side: Side,
    val inName: String?,
    val outName: String?,
    val pending: Boolean
)

/**
 * The two lists the details block needs from `live_ticks.json?detail=1`.
 *
 * Only `full` coverage carries them: a `score_only` match draws no cards and no substitutions, and an empty block is
 * not drawn because a field exists. Anything malformed is dropped rather than guessed at, so a bad row never becomes a
 * claim on the card.
 */
object LiveDetailReader {
    fun cards(o: JSONObject?): List<CardEvent> {
        val a = o?.optJSONArray("cards") ?: return emptyList()
        val out = ArrayList<CardEvent>(a.length())
        for (i in 0 until a.length()) {
            val c = a.optJSONObject(i) ?: continue
            val minute = minuteOf(c) ?: continue
            val kind = when (c.optString("type")) {
                "yellow" -> CardKind.YELLOW
                "red" -> CardKind.RED
                "second_yellow" -> CardKind.SECOND_YELLOW
                else -> continue
            }
            val pending = c.optString("name_state") == "pending"
            out += CardEvent(
                minute = minute,
                side = sideOf(c.optString("team")),
                kind = kind,
                name = if (pending) null else c.optString("player_name").takeIf { it.isNotBlank() },
                photo = if (pending) null else c.optString("player_photo").takeIf { it.isNotBlank() },
                pending = pending
            )
        }
        return out
    }

    fun subs(o: JSONObject?): List<SubEvent> {
        val a = o?.optJSONArray("subs") ?: return emptyList()
        val out = ArrayList<SubEvent>(a.length())
        for (i in 0 until a.length()) {
            val s = a.optJSONObject(i) ?: continue
            val minute = minuteOf(s) ?: continue
            val pending = s.optString("name_state") == "pending"
            fun who(k: String): String? =
                if (pending) null else s.optJSONObject(k)?.optString("name")?.takeIf { it.isNotBlank() }
            out += SubEvent(minute, sideOf(s.optString("team")), who("in"), who("out"), pending)
        }
        return out
    }

    /** `45+2` when the payload publishes added time, `45` otherwise, with the apostrophe the page prints. */
    private fun minuteOf(o: JSONObject): String? {
        val m = o.optInt("minute", -1)
        if (m < 0) return null
        val added = o.optInt("added", 0)
        return (if (added > 0) "$m+$added" else "$m") + "'"
    }

    private fun sideOf(team: String): Side = when (team) {
        "home" -> Side.HOME
        "away" -> Side.AWAY
        else -> Side.UNKNOWN
    }
}
