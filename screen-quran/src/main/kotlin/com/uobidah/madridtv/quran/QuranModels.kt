package com.uobidah.madridtv.quran

import com.uobidah.madridtv.designkit.Initials
import org.json.JSONObject

data class Surah(val id: Int, val name: String, val startPage: Int, val endPage: Int, val makki: Boolean)

/** One recording of the whole or part of the Quran by a reciter. [riwaya] is the short label shown on cards. */
data class Moshaf(val id: Int, val name: String, val server: String, val surahs: Set<Int>) {
    val riwaya: String get() = QuranParser.shortRiwaya(name)
    fun audioUrl(surah: Int): String = server.trimEnd('/') + "/" + surah.toString().padStart(3, '0') + ".mp3"
}

data class Reciter(val id: Int, val name: String, val moshafs: List<Moshaf>) {
    /** Two letters for the placeholder portrait: the rule lives once in [Initials], not once per screen. */
    val initials: String get() = Initials.of(name)
}

class QuranData(val surahs: List<Surah>, val reciters: List<Reciter>) {
    private val byId = surahs.associateBy { it.id }
    fun surah(id: Int): Surah? = byId[id]
    fun reciter(id: Int): Reciter? = reciters.firstOrNull { it.id == id }
    /**
     * Colour slot 0..7 for the placeholder disc: the reciter's own id modulo 8, so a disc keeps its tone when the list
     * gains or loses a name. The old rule used the list position, which recoloured every disc in the app between two
     * releases of the same data file.
     */
    fun tone(r: Reciter): Int = Math.floorMod(r.id, 8)
}

object QuranParser {
    /** "حفص عن عاصم - مرتل" becomes "حفص عن عاصم": the part before the first dash, which names the riwaya. */
    fun shortRiwaya(full: String): String = full.substringBefore(" - ").trim().ifEmpty { full }

    fun parse(suwarJson: String, recitersJson: String): QuranData {
        val sa = JSONObject(suwarJson).getJSONArray("suwar")
        val surahs = (0 until sa.length()).map { sa.getJSONObject(it) }.map {
            Surah(it.getInt("id"), it.getString("name"), it.getInt("p0"), it.getInt("p1"), it.getInt("mk") == 1)
        }.sortedBy { it.id }
        val ra = JSONObject(recitersJson).getJSONArray("reciters")
        val reciters = (0 until ra.length()).map { ra.getJSONObject(it) }.mapNotNull { r ->
            val ma = r.getJSONArray("m")
            val ms = (0 until ma.length()).map { ma.getJSONObject(it) }.mapNotNull { m ->
                val set = m.getString("s").split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..114 }.toSet()
                if (set.isEmpty()) null else Moshaf(m.getInt("id"), m.getString("name"), m.getString("server"), set)
            }
            if (ms.isEmpty()) null else Reciter(r.getInt("id"), r.getString("name"), ms)
        }
        return QuranData(surahs, reciters)
    }
}
