package com.uobidah.madridtv.quran

import android.content.Context
import android.content.res.AssetManager
import org.json.JSONObject
import java.io.InputStream

/** One ayah's tafsir, exactly as the source file writes it. Nothing here trims, joins or reflows a character. */
class TafsirVerse(
    val surah: Int,
    val ayah: Int,
    val ayahText: String,
    val tafsirText: String,
    val tafsirHtml: String?
)

/** Where one ayah's record lives: which file, at which byte, how long. */
data class TafsirRef(val file: Int, val offset: Long, val length: Int)

/** The attribution, read from the meta file that ships beside the data. No version is typed into the code. */
class TafsirMeta(val title: String, val author: String, val version: String, val license: String, val licenseUrl: String, val source: String) {
    /** The two lines the view draws. */
    fun creditLine() = "تفسير «$title» - $author · الإصدار $version · النص كما هو بدون تعديل"
    fun licenseLine() = "رخصة $license - $licenseUrl"
}

/**
 * The tafsir, opened one verse at a time.
 *
 * tafsir-index.json carries the file, byte offset and byte length of every ayah's record in the three source files, so a
 * verse costs one seek and one small parse instead of a scan of 27 MB. The index is generated from the unmodified files
 * by tools/gen_tafsir_index.py. A verse the data does not have returns null: never the nearest match, never an empty
 * shell that reads as text.
 */
interface TafsirSource {
    fun open(path: String): InputStream
    /** A stream that seeks instead of decompressing, when the source can give one. Null means fall back to [open]. */
    fun seekable(path: String): InputStream? = null
}

/** The app's own assets. The files are shipped in the module, unmodified. */
class AssetTafsirSource(private val assets: AssetManager) : TafsirSource {
    override fun open(path: String): InputStream = assets.open(path)

    /** Works when the build stored the asset instead of deflating it (noCompress in build.gradle.kts). */
    override fun seekable(path: String): InputStream? = try {
        assets.openFd(path).createInputStream()
    } catch (t: Throwable) {
        null   // not stored, or a harness that cannot open a descriptor: fall back to a plain stream
    }
}

class TafsirIndex(private val source: TafsirSource) {
    /** Reads the tafsir shipped in this module's assets. */
    constructor(context: Context) : this(AssetTafsirSource(context.assets))
    companion object {
        const val INDEX_ASSET = "tafsir/tafsir-index.json"
        const val META_ASSET = "tafsir/tafsir-meta.json"
        const val DIR = "tafsir/"
    }

    private val files: List<String>
    private val refs: HashMap<Int, TafsirRef> = HashMap()   // key = surah * 1000 + ayah
    private val ayahsIn = HashMap<Int, Int>()               // surah -> how many ayahs the data has for it
    private val lastAyahIn = HashMap<Int, Int>()            // surah -> its highest ayah number
    val count: Int

    init {
        val o = JSONObject(source.open(INDEX_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() })
        val fa = o.getJSONArray("files")
        files = (0 until fa.length()).map { fa.getString(it) }
        val ra = o.getJSONArray("records")
        for (i in 0 until ra.length()) {
            val r = ra.getJSONObject(i)
            val s = r.getInt("s"); val a = r.getInt("a")
            refs[key(s, a)] = TafsirRef(r.getInt("f"), r.getLong("o"), r.getInt("l"))
            ayahsIn[s] = (ayahsIn[s] ?: 0) + 1
            if (a > (lastAyahIn[s] ?: 0)) lastAyahIn[s] = a
        }
        count = refs.size
    }

    fun has(surah: Int, ayah: Int): Boolean = refs.containsKey(key(surah, ayah))

    /** How many ayahs the data carries for [surah], and its highest ayah number. */
    fun ayahCount(surah: Int): Int = ayahsIn[surah] ?: 0
    fun lastAyah(surah: Int): Int = lastAyahIn[surah] ?: 0

    /** The verse and its tafsir, or null when the data has no record for that ayah. */
    fun verse(surah: Int, ayah: Int): TafsirVerse? {
        val ref = refs[key(surah, ayah)] ?: return null
        val bytes = ByteArray(ref.length)
        (source.seekable(DIR + files[ref.file]) ?: source.open(DIR + files[ref.file])).use { ins ->
            var skipped = 0L
            while (skipped < ref.offset) {
                val n = ins.skip(ref.offset - skipped)
                if (n <= 0) break
                skipped += n
            }
            var read = 0
            while (read < ref.length) {
                val n = ins.read(bytes, read, ref.length - read)
                if (n <= 0) break
                read += n
            }
        }
        val o = JSONObject(String(bytes, Charsets.UTF_8))
        val html = o.optString("tafsir_html", "")
        return TafsirVerse(
            o.getInt("surah_number"),
            o.getString("ayah_number").trim().toIntOrNull() ?: return null,
            o.getString("ayah_text"),
            o.getString("tafsir_text"),
            if (html.isEmpty()) null else html
        )
    }

    fun meta(): TafsirMeta {
        val o = JSONObject(source.open(META_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() })
        return TafsirMeta(
            o.getString("title"), o.getString("author"), o.getString("version"),
            o.getString("license"), o.getString("licenseUrl"), o.getString("source")
        )
    }

    private fun key(s: Int, a: Int) = s * 1000 + a
}
