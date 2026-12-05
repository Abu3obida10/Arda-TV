package com.uobidah.madridtv.quran

/**
 * Search folding (same rules as the adhkar screen): drops harakat and tatweel and folds alef and yeh shapes.
 * interchangeably, so "الملك" finds "الْمُلْكُ" and "اللهم" finds "اللَّهُمَّ". [map] keeps, for every folded
 * character, its index in the original text, which is what lets a hit be highlighted on the voweled string.
 */
object QuranNormalizer {
    private fun isMark(c: Char): Boolean =
        c in '\u064B'..'\u065F' || c == '\u0670' || c in '\u06D6'..'\u06ED' || c == '\u0640' ||
            c in '\u0610'..'\u061A' || c == '\u08D3'

    private fun fold(c: Char): Char = when (c) {
        '\u0623', '\u0625', '\u0622', '\u0671' -> '\u0627' // أ إ آ ٱ -> ا
        '\u0649' -> '\u064A' // ى -> ي
        '\u06A9' -> '\u0643' // ک -> ك
        '\u06CC' -> '\u064A' // ی -> ي
        else -> c
    }

    class Folded(val text: String, val map: IntArray)

    fun map(s: String): Folded {
        val sb = StringBuilder(s.length)
        val idx = IntArray(s.length)
        var n = 0
        for (i in s.indices) {
            val c = s[i]
            if (isMark(c)) continue
            sb.append(fold(c)); idx[n++] = i
        }
        return Folded(sb.toString(), idx.copyOf(n))
    }

    fun normalize(s: String): String = map(s).text
}
