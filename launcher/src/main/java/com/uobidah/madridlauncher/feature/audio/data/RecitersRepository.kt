package com.uobidah.madridlauncher.feature.audio.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * القراء from mp3quran, exactly as the API returns them: 244 reciters, no invented
 * names, no invented surah counts. A reciter whose moshaf carries no server or no
 * surah list keeps that absence here; the screen decides what to hide, this does not
 * fill anything in.
 *
 * The host matters: `www.mp3quran.net` answers 200, the bare domain answers 301 and
 * `api.mp3quran.net` answers 404.
 */
object RecitersRepository {

    const val ENDPOINT = "https://www.mp3quran.net/api/v3/reciters?language=ar"

    /**
     * The head of the list, by id and never by name: a name match would also catch
     * خالد الشريمي (218) beside سعود الشريم (31), and بدر التركي beside عبدالرحمن البدر.
     * Every id below was read off the live response, not guessed.
     */
    val FAME_ORDER: List<Int> = listOf(
        112,   // محمد صديق المنشاوي
        51,    // عبدالباسط عبدالصمد
        118,   // محمود خليل الحصري
        102,   // ماهر المعيقلي
        54,    // عبدالرحمن السديس
        31,    // سعود الشريم
        5,     // أحمد بن علي العجمي
        30,    // سعد الغامدي
        21193, // عبدالرحمن بن عبدالرزاق البدر
        86,    // ناصر القطامي
        9,     // أحمد نعينع
        241,   // محمد رفعت
    )

    data class Moshaf(
        val id: Int,
        val name: String,
        val rewayaId: Int,
        val server: String,
        val surahTotal: Int,
        val surahList: List<Int>,
    )

    data class Reciter(
        val id: Int,
        val name: String,
        val moshafs: List<Moshaf>,
    ) {
        /** The moshaf with the most surahs: the one a tap should open. */
        val best: Moshaf? = moshafs.maxByOrNull { it.surahTotal }
        val surahCount: Int = best?.surahTotal ?: 0
        fun urlFor(surah: Int): String? {
            val m = best ?: return null
            if (m.server.isBlank() || !m.surahList.contains(surah)) return null
            val base = if (m.server.endsWith("/")) m.server else m.server + "/"
            return base + String.format("%03d.mp3", surah)
        }
    }

    class RecitersException(message: String, cause: Throwable? = null) : Exception(message, cause)

    /** The shipped copy: 244 reciters, 299 moshafs, read straight from the APK. */
    const val ASSET = "reciters.json"

    /**
     * The list as it ships in the APK, so the screen works with the network off.
     * It is the live response, captured whole: every server, every surah_list.
     */
    fun fromAssets(context: android.content.Context): List<Reciter> =
        context.assets.open(ASSET).use { parse(it.reader(Charsets.UTF_8).readText()) }

    fun fetch(timeoutMs: Int = 20_000): List<Reciter> {
        val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code != 200) throw RecitersException("reciters endpoint answered $code")
            return parse(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    fun parse(raw: String): List<Reciter> {
        try {
            // Two shapes reach this: the live API wraps its list in an object
            // under "reciters", and the copy shipped in the APK is the bare
            // array. Both are the same 244 reciters.
            val trimmed = raw.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
            val array = if (trimmed.startsWith("[")) JSONArray(trimmed)
            else JSONObject(trimmed).optJSONArray("reciters")
            if (array == null) throw RecitersException("response has no reciters array")
            val out = ArrayList<Reciter>(array.length())
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                val id = o.optInt("id", -1)
                if (id < 0 || name.isEmpty()) continue
                out.add(Reciter(id = id, name = name, moshafs = parseMoshafs(o.optJSONArray("moshaf"))))
            }
            return out
        } catch (e: JSONException) {
            throw RecitersException("reciters response is not valid JSON", e)
        }
    }

    private fun parseMoshafs(array: JSONArray?): List<Moshaf> {
        if (array == null) return emptyList()
        val out = ArrayList<Moshaf>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            out.add(
                Moshaf(
                    id = o.optInt("id"),
                    name = o.optString("name").trim(),
                    rewayaId = o.optInt("rewaya_id"),
                    server = o.optString("server").trim(),
                    surahTotal = o.optInt("surah_total"),
                    // An array of numbers in the shipped copy, a comma string
                    // in the live one.
                    surahList = o.optJSONArray("surah_list")?.let { arr ->
                        (0 until arr.length()).mapNotNull { i -> arr.optInt(i).takeIf { it in 1..114 } }
                    } ?: parseSurahList(o.optString("surah_list")),
                ),
            )
        }
        return out
    }

    private fun parseSurahList(text: String): List<Int> {
        if (text.isBlank()) return emptyList()
        val out = ArrayList<Int>()
        for (part in text.split(',')) {
            val n = part.trim().toIntOrNull() ?: continue
            if (n in 1..114) out.add(n)
        }
        return out
    }

    /** The whole list in display order: the head by [FAME_ORDER], then everything else alphabetically. */
    fun inDisplayOrder(reciters: List<Reciter>): List<Reciter> {
        val byId = reciters.associateBy { it.id }
        val head = FAME_ORDER.mapNotNull { byId[it] }
        val seen = head.map { it.id }.toSet()
        val rest = reciters.filterNot { it.id in seen }
            .sortedWith(compareBy({ sortKey(it.name) }, { it.id }))
        return head + rest
    }

    /** Arabic alphabetical key: no diacritics, alef/ya/ta-marbuta folded, and the article ال ignored. */
    fun sortKey(name: String): String {
        val folded = buildString(name.length) {
            for (ch in name) {
                when (ch) {
                    in '\u064B'..'\u065F' -> {}
                    '\u0670', '\u0640' -> {}
                    in '\u06D6'..'\u06ED' -> {}
                    '\u0622', '\u0623', '\u0625', '\u0671' -> append('\u0627')
                    '\u0649' -> append('\u064A')
                    '\u0629' -> append('\u0647')
                    else -> append(ch)
                }
            }
        }.trim()
        return if (folded.startsWith("ال") && folded.length > 3) folded.substring(2) else folded
    }
}
