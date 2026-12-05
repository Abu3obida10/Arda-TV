package com.uobidah.madridtv.screendetails

import android.util.Log
import com.uobidah.madridtv.contracts.StatRow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reads matches[].stats of match_stats.json into [StatRow]s.
 *
 * The current file gives a list of row objects. pass_accuracy and xg also carry a numeric companion
 * (pass_accuracy_int, xg_num) as {home, away}; an absent or null companion is the same thing and the printed text is drawn alone.
 * Any other shape (an older generation of the file) is not drawn half-filled: the result is empty and the mismatch is logged.
 */
object StatsReader {
    private const val TAG = "ArdaStatsReader"
    private val COMPANIONS = listOf("pass_accuracy_int", "xg_num")
    private val PLAIN = Regex("^\\s*(-?[0-9]+(?:\\.[0-9]+)?)\\s*$")

    fun read(match: JSONObject): List<StatRow> = readStats(match.opt("stats"))

    fun readStats(stats: Any?): List<StatRow> {
        try {
            if (stats == null || stats == JSONObject.NULL) return emptyList()
            if (stats !is JSONArray) return mismatch("stats is not a list")
            val out = ArrayList<StatRow>(stats.length())
            for (i in 0 until stats.length()) {
                val o = stats.opt(i) as? JSONObject ?: return mismatch("row $i is not an object")
                out += row(o) ?: return mismatch("row $i has an unexpected shape")
            }
            return out
        } catch (e: Exception) {
            return mismatch("unreadable: ${e.javaClass.simpleName}")
        }
    }

    private fun mismatch(why: String): List<StatRow> {
        try { Log.w(TAG, "match_stats stats shape not recognised ($why); drawing no stats") } catch (_: Throwable) { }
        return emptyList()
    }

    /** null = this row is not in the shape we know. */
    private fun row(o: JSONObject): StatRow? {
        val key = o.opt("key") as? String ?: return null
        val label = (o.opt("label_ar") as? String)?.takeIf { it.isNotBlank() }
        val comp = COMPANIONS.firstNotNullOfOrNull { c ->
            when (val v = o.opt(c)) {
                null, JSONObject.NULL -> null
                is JSONObject -> v
                else -> return null
            }
        }
        val h = value(o.opt("home"), comp?.opt("home")) ?: return null
        val a = value(o.opt("away"), comp?.opt("away")) ?: return null
        return StatRow(key, label, h.first, a.first, h.second, a.second)
    }

    /** (number for the bar, text for the label), or null when the raw value is not a number, text or null. */
    private fun value(raw: Any?, companion: Any?): Pair<Double?, String?>? {
        val text: String? = when (raw) {
            null, JSONObject.NULL -> null
            is Number -> null
            is String -> raw.takeIf { it.isNotBlank() }
            else -> return null
        }
        val num: Double? = when {
            companion is Number -> companion.toDouble()
            companion == null || companion == JSONObject.NULL -> when (raw) {
                is Number -> raw.toDouble()
                is String -> PLAIN.find(raw)?.groupValues?.get(1)?.toDouble()   // a plain number only; "81%" or "244 (81%)" is never parsed
                else -> null
            }
            else -> return null
        }
        return num to text
    }
}
