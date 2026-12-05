package com.uobidah.madridtv.hisn

import org.json.JSONObject

/** One dhikr. [key] is stable across lists: counters and pins follow the dhikr, not the list it is shown in. */
data class Dhikr(val chapterId: Int, val index: Int, val text: String, val repeat: Int) {
    val key: String get() = "$chapterId:$index"
}

data class Chapter(val id: Int, val title: String, val items: List<Dhikr>)

class HisnBook(val chapters: List<Chapter>) {
    val dhikrCount: Int get() = chapters.sumOf { it.items.size }
    private val byKey: Map<String, Dhikr> = chapters.flatMap { it.items }.associateBy { it.key }
    fun dhikr(key: String): Dhikr? = byKey[key]
    fun chapter(id: Int): Chapter? = chapters.firstOrNull { it.id == id }
    fun indexOf(id: Int): Int = chapters.indexOfFirst { it.id == id }
}

/** Reads the chapter list. Only titles, text and counts are read; any other field in the file is ignored on purpose. */
object HisnParser {
    fun parse(json: String): HisnBook {
        val arr = JSONObject(json).getJSONArray("categories")
        val chapters = ArrayList<Chapter>(arr.length())
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            val id = c.getInt("id")
            val items = c.getJSONArray("items")
            val list = ArrayList<Dhikr>(items.length())
            for (j in 0 until items.length()) {
                val it = items.getJSONObject(j)
                val rep = when (val r = it.opt("repeat")) {
                    is Number -> r.toInt()
                    is String -> r.trim().toIntOrNull() ?: 1
                    else -> 1
                }.coerceAtLeast(1)
                list.add(Dhikr(id, j, it.getString("text").trim(), rep))
            }
            chapters.add(Chapter(id, c.getString("category").trim(), list))
        }
        return HisnBook(chapters)
    }
}
