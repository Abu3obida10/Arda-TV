package com.uobidah.madridtv.quran

import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

/**
 * سورة من نص المصحف: اسمها كما في الملف، وآياتها بالرسم العثماني، مرقّمة بالترتيب.
 *
 * One surah of the bundled Uthmani text. The verses are stored exactly as the file has them; the only thing this class
 * adds is the verse number in the reader's own form (Arabic-Indic digits inside the ornamental brackets ﴿﴾), because a
 * number is part of the text a reader sees and must not be a separate draw call that can drift away from its verse.
 */
class MushafSurah(val number: Int, val name: String, val ayahs: List<String>) {
    val verses: Int get() = ayahs.size

    /** The whole surah as one string, each verse closed by its number. One string means one layout, so nothing is lost. */
    fun oneText(): String = buildString(ayahs.sumOf { it.length } + ayahs.size * 6) {
        ayahs.forEachIndexed { i, ayah ->
            if (i > 0) append(' ')
            append(ayah)
            append(' ').append('\uFD3E').append(QuranText.arabic((i + 1).toString())).append('\uFD3F')
        }
    }
}

/** The text the app bundles, all of it or nothing: a short or padded file is a failure, never a partial Quran. */
class MushafText(val surahs: List<MushafSurah>) {
    private val byNumber = surahs.associateBy { it.number }
    fun surah(number: Int): MushafSurah? = byNumber[number]
    val verses: Int get() = surahs.sumOf { it.verses }
}

/**
 * Reads the bundled mushaf: 114 surahs, 6236 verses, Uthmani (Tanzil-derived, via AlQuran Cloud).
 *
 * The source tree carries `quran/mushaf.json.gz`, and the build decompresses it into the APK as `quran/mushaf.json`
 * with the suffix dropped - measured, not assumed: build/intermediates/assets/debug/mergeDebugAssets/quran/mushaf.json
 * is the 1,379,882-byte plain body. So both names are tried, and whether a body is gzipped or plain is decided by its
 * magic bytes rather than by its name, which is the only way this cannot break again when the asset is repackaged.
 *
 * A failure is a [QuranDataException] naming the asset, the same contract as [QuranEntry.loadData], so the screen can
 * say which file failed instead of drawing a blank page.
 */
object MushafLoader {
    const val ASSET = "quran/mushaf.json"
    const val SURAH_COUNT = 114
    const val VERSE_COUNT = 6236

    fun load(context: Context, asset: String = ASSET): MushafText {
        var missing: Throwable? = null
        for (name in listOf(asset, "$asset.gz")) {
            val bytes = try {
                context.assets.open(name).use { it.readBytes() }
            } catch (t: Throwable) {
                missing = t
                continue
            }
            return try {
                parse(unpack(bytes))
            } catch (t: Throwable) {
                throw QuranDataException(name, t)
            }
        }
        throw QuranDataException(asset, missing ?: java.io.FileNotFoundException(asset))
    }

    /** The JSON body, whether the asset carries a gzip stream or plain text. */
    fun unpack(bytes: ByteArray): String =
        if (bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte())
            GZIPInputStream(ByteArrayInputStream(bytes)).bufferedReader(Charsets.UTF_8).use { it.readText() }
        else String(bytes, Charsets.UTF_8)

    fun parse(raw: String): MushafText {
        val arr = JSONObject(raw).getJSONArray("surahs")
        val out = ArrayList<MushafSurah>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.getJSONObject(i)
            val a = s.getJSONArray("ayahs")
            val ayahs = ArrayList<String>(a.length())
            for (j in 0 until a.length()) {
                // 1:1 of the bundled file starts with a byte-order mark; it is not part of the verse and would open a
                // blank gap at the start of the line. Every verse is trimmed for the same reason.
                val v = a.getString(j).replace("\uFEFF", "").trim()
                require(v.isNotEmpty()) { "الآية ${i + 1}:${j + 1} فارغة" }
                ayahs.add(v)
            }
            out.add(MushafSurah(s.getInt("id"), s.getString("name").trim(), ayahs))
        }
        require(out.size == SURAH_COUNT) { "عدد السور ${out.size}" }
        require(out.withIndex().all { (k, s) -> s.number == k + 1 }) { "ترقيم السور غير متصل" }
        val verses = out.sumOf { it.verses }
        require(verses == VERSE_COUNT) { "عدد الآيات $verses" }
        return MushafText(out)
    }
}
