package com.uobidah.madridtv.quran

/**
 * One span of a tafsir line: the scripture the tafsir quotes, or the explanation around it. The quote keeps the ornate
 * pair the data gives it (﴿ ﴾), never converted to «» or to ASCII quotes, and it is drawn as scripture: full ink, bold,
 * at the same size as the line. The explanation recedes to the secondary ink. Nothing here rewrites a character.
 */
class TafsirSpan(val text: String, val quoted: Boolean)

/** One ayah of a surah with its tafsir. [ayah] is the number the data carries, or null when the data carries none. */
class ReaderRow(val ayah: Int?, val ayahText: String, val spans: List<TafsirSpan>, val tafsirText: String)

object QuranReader {
    /**
     * Splits a tafsir into quoted and unquoted spans. An unbalanced or missing pair is not invented: the rest of the
     * line stays explanation.
     */
    fun spans(tafsirText: String): List<TafsirSpan> {
        val out = ArrayList<TafsirSpan>()
        var i = 0
        while (i < tafsirText.length) {
            val open = tafsirText.indexOf('﴿', i)
            val close = if (open < 0) -1 else tafsirText.indexOf('﴾', open + 1)
            if (open < 0 || close < 0) {
                if (i < tafsirText.length) out.add(TafsirSpan(tafsirText.substring(i), false))
                break
            }
            if (open > i) out.add(TafsirSpan(tafsirText.substring(i, open), false))
            out.add(TafsirSpan(tafsirText.substring(open, close + 1), true))
            i = close + 1
        }
        return out.filter { it.text.isNotEmpty() }
    }

    /**
     * Every ayah of [surah] that the tafsir data carries, in order. An ayah with no record is not invented and not
     * shown: no row, no badge, no dash that would read as data.
     */
    fun rows(index: TafsirIndex, surah: Int): List<ReaderRow> {
        val last = index.lastAyah(surah)
        if (last <= 0) return emptyList()
        val out = ArrayList<ReaderRow>(last)
        for (a in 1..last) {
            val v = index.verse(surah, a) ?: continue
            out.add(ReaderRow(v.ayah, v.ayahText, spans(v.tafsirText), v.tafsirText))
        }
        return out
    }
}
