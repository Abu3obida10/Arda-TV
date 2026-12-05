package com.uobidah.madridtv.hisn

/** A hit: the dhikr plus the [start, end) range of the match on the ORIGINAL voweled text. */
data class SearchHit(val dhikr: Dhikr, val chapterTitle: String, val start: Int, val end: Int)

class HisnSearch(private val book: HisnBook) {
    private class Entry(val d: Dhikr, val title: String, val folded: ArabicNormalizer.Folded)

    private val entries: List<Entry> = book.chapters.flatMap { ch ->
        ch.items.map { Entry(it, ch.title, ArabicNormalizer.map(it.text)) }
    }

    fun search(query: String, limit: Int = 200): List<SearchHit> {
        val q = ArabicNormalizer.normalize(query).trim().replace(Regex("\\s+"), " ")
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<SearchHit>()
        for (e in entries) {
            val at = e.folded.text.indexOf(q)
            if (at < 0) continue
            val last = at + q.length - 1
            val start = e.folded.map[at]
            // extend the end over trailing harakat so the highlight covers the whole voweled word part
            var end = e.folded.map[last] + 1
            while (end < e.d.text.length && e.d.text[end].let { it in '\u064B'..'\u065F' || it == '\u0670' }) end++
            out.add(SearchHit(e.d, e.title, start, end))
            if (out.size >= limit) break
        }
        return out
    }
}
