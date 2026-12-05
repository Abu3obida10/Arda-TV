package com.uobidah.madridtv.designkit

/** Latin digits launcher-wide: Arabic-Indic and Extended Arabic-Indic digits in feed text are folded to ASCII. */
object Digits {
    fun toLatin(s: String): String {
        if (s.isEmpty()) return s
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(
            when (c) {
                in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                else -> c
            }
        )
        return sb.toString()
    }
}
