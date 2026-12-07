package com.uobidah.madridlauncher.feature.deen.data

import com.uobidah.madridlauncher.feature.deen.model.Ayah
import com.uobidah.madridlauncher.feature.deen.model.PageMark
import com.uobidah.madridlauncher.feature.deen.model.QuranPage
import com.uobidah.madridlauncher.feature.deen.model.Sura
import com.uobidah.madridlauncher.feature.deen.model.SuraType
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Loads the Tanzil Uthmani text once, and serves ayahs by page without parsing the whole book.
 *
 * The document is decoded to one string; [JsonScan] records where every ayah sits; a page is then
 * a slice per ayah. Page boundaries come from the asset's own `pages[]` (604 rows) and are never
 * computed here, and no text is measured, wrapped or sliced by length anywhere.
 */
object QuranRepository {

    fun load(source: DeenAssetSource, path: String = DeenAssets.QURAN): QuranText {
        val bytes = source.read(path)
        return parse(String(bytes, Charsets.UTF_8))
    }

    fun parse(raw: String): QuranText {
        val top = JsonScan.topLevelValues(raw)
        val surasSpan = top["suras"] ?: throw DeenDataException("quran asset has no suras")
        val pagesSpan = top["pages"] ?: throw DeenDataException("quran asset has no pages")
        val textSpan = top["text"] ?: throw DeenDataException("quran asset has no text")
        val suras = parseSuras(JsonScan.valueText(raw, surasSpan))
        val pages = parseMarks(JsonScan.valueText(raw, pagesSpan))
        val juz = top["juz"]?.let { parseMarks(JsonScan.valueText(raw, it)) }.orEmpty()
        val copyright = parseCopyright(top["meta"]?.let { JsonScan.valueText(raw, it) })
        if (suras.size != 114) throw DeenDataException("quran asset has ${suras.size} suras, expected 114")
        if (pages.isEmpty()) throw DeenDataException("quran asset has no page marks")
        val spans = JsonScan.ayahSpans(raw, textSpan)
        if (spans.starts.isEmpty()) throw DeenDataException("quran asset has no ayahs")
        return QuranText(
            raw = raw,
            spans = spans,
            suras = suras,
            pages = pages,
            juz = juz,
            copyright = copyright
        )
    }

    private fun parseSuras(text: String): List<Sura> {
        try {
            val array = JSONArray(text)
            val out = ArrayList<Sura>(array.length())
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val n = o.optInt("n", i + 1)
                val name = o.optString("name")
                if (name.isEmpty()) continue
                out.add(Sura(n = n, name = name, ayas = o.optInt("ayas"), type = SuraType.from(o.optString("type"))))
            }
            return out
        } catch (e: JSONException) {
            throw DeenDataException("quran suras are not valid JSON", e)
        }
    }

    private fun parseMarks(text: String): List<PageMark> {
        try {
            val array = JSONArray(text)
            val out = ArrayList<PageMark>(array.length())
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                out.add(PageMark(n = o.optInt("n", i + 1), sura = o.optInt("sura"), aya = o.optInt("aya")))
            }
            return out
        } catch (e: JSONException) {
            throw DeenDataException("quran page marks are not valid JSON", e)
        }
    }

    private fun parseCopyright(metaText: String?): String {
        if (metaText == null) return ""
        return try {
            JSONObject(metaText).optString("copyright")
        } catch (e: JSONException) {
            ""
        }
    }
}

/**
 * The whole Quran text in memory as one string, with an index into it. Ayah strings are produced
 * on demand, so opening a page costs the page, not the book.
 */
class QuranText internal constructor(
    private val raw: String,
    private val spans: AyahSpans,
    val suras: List<Sura>,
    val pages: List<PageMark>,
    val juz: List<PageMark>,
    val copyright: String
) {
    private val suraFirstAyah = IntArray(115) { -1 }
    private val suraAyahCount = IntArray(115)
    private val pageOfSura = IntArray(115) { 1 }

    val ayahCount: Int get() = spans.starts.size
    val pageCount: Int get() = pages.size

    init {
        for (sura in suras) {
            if (sura.n in 1..114) {
                suraFirstAyah[sura.n] = spans.suraFirst[sura.n]
                suraAyahCount[sura.n] = sura.ayas
            }
        }
        var page = 0
        for (sura in 1..114) {
            while (page + 1 < pages.size && startsAtOrBefore(pages[page + 1], sura)) page += 1
            pageOfSura[sura] = pages[page].n
        }
    }

    /** The page a sura opens on; a sura that starts mid-page opens on that page. */
    fun pageOfSura(sura: Int): Int = if (sura in 1..114) pageOfSura[sura] else 1

    /** Every ayah from this page's start to the start of the next page, in order. */
    fun page(number: Int): QuranPage {
        if (pages.isEmpty()) return QuranPage(1, emptyList())
        val index = (number - 1).coerceIn(0, pages.size - 1)
        val first = globalIndex(pages[index])
        val last = if (index + 1 < pages.size) globalIndex(pages[index + 1]) else ayahCount
        val out = ArrayList<Ayah>(maxOf(0, last - first))
        var g = first
        while (g < last && g < ayahCount) {
            val sura = suraAt(g)
            out.add(Ayah(sura = sura, aya = g - suraFirstAyah[sura] + 1, text = ayahText(g)))
            g += 1
        }
        return QuranPage(pages[index].n, out)
    }

    fun ayah(sura: Int, aya: Int): Ayah? {
        if (sura !in 1..114 || aya < 1) return null
        val g = suraFirstAyah[sura] + (aya - 1)
        if (g < 0 || g >= ayahCount) return null
        if (suraAt(g) != sura) return null
        return Ayah(sura, aya, ayahText(g))
    }

    /** The sura's ayahs, in order. Used by the sura index and by tests. */
    fun ayahsOfSura(sura: Int): List<Ayah> {
        if (sura !in 1..114) return emptyList()
        val start = suraFirstAyah[sura]
        val count = suraAyahCount[sura]
        val out = ArrayList<Ayah>(count)
        for (k in 0 until count) {
            val g = start + k
            if (g < 0 || g >= ayahCount) break
            out.add(Ayah(sura, k + 1, ayahText(g)))
        }
        return out
    }

    private fun startsAtOrBefore(mark: PageMark, sura: Int): Boolean =
        mark.sura < sura || (mark.sura == sura && mark.aya <= 1)

    private fun globalIndex(mark: PageMark): Int {
        if (mark.sura !in 1..114) return 0
        return (suraFirstAyah[mark.sura] + (mark.aya - 1)).coerceIn(0, ayahCount)
    }

    private fun suraAt(global: Int): Int {
        var low = 1
        var high = 114
        var found = 1
        while (low <= high) {
            val mid = (low + high) / 2
            if (suraFirstAyah[mid] in 0..global) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }

    private fun ayahText(global: Int): String =
        JsonScan.unescape(raw, spans.starts[global], spans.ends[global])
}
