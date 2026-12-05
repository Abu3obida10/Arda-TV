package com.uobidah.madridtv.screenhome

import android.content.Context
import com.uobidah.madridtv.contracts.Ayah
import com.uobidah.madridtv.contracts.AyahSource
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/**
 * The verse of the day, bundled. One of 366 short ayahs, picked by day of the year, read once from the module's own
 * asset - no endpoint, no key, no rate limit, and nothing to fail at 3am on a television with no network.
 *
 * The asset (assets/ayah_daily.json) records its source, the counting rule and the selection rule in its header, so
 * anyone with the same source text can regenerate it byte for byte. Nothing here invents, shortens or paraphrases a
 * verse: the words are the source's words.
 */
class BundledAyahSource(context: Context, private val zone: () -> TimeZone = { TimeZone.getDefault() }) : AyahSource {
    private val ayahs: List<Ayah> by lazy { load(context.applicationContext) }

    /** The ayah for that day, or null when the asset is missing or the day has none: the band then shows its own line. */
    override fun ayahFor(nowMs: Long): Ayah? {
        val list = ayahs
        if (list.isEmpty()) return null
        val cal = Calendar.getInstance(zone().let { tz -> tz })
        cal.timeInMillis = nowMs
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR).coerceAtLeast(1)
        val i = (dayOfYear - 1).coerceIn(0, list.size - 1)
        return list.getOrNull(i)
    }

    internal fun count(): Int = ayahs.size

    private fun load(c: Context): List<Ayah> = try {
        val text = c.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val arr = JSONObject(text).getJSONArray("ayahs")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val words = o.optString("text")
            val surah = o.optInt("s", 0)
            val number = o.optInt("a", 0)
            val name = o.optString("surah")
            if (words.isEmpty() || surah <= 0 || number <= 0 || name.isEmpty()) null
            else Ayah(surah, number, name, words, null)
        }
    } catch (e: Exception) {
        // A missing or broken asset is an absent verse, never a made-up one: the band falls back to its own line.
        emptyList()
    }

    companion object { const val ASSET = "ayah_daily.json" }
}
