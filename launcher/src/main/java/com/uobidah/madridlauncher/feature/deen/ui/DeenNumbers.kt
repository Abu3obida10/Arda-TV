package com.uobidah.madridlauncher.feature.deen.ui

/**
 * Every number the reader sees is Arabic-Indic. Digits inside the text itself are left alone:
 * the matn is the edition's, and converting inside it would be editing the text.
 */
object DeenNumbers {

    private val ARABIC_INDIC = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    fun digits(value: Int): String {
        val latin = value.toString()
        val out = StringBuilder(latin.length)
        for (c in latin) {
            out.append(if (c in '0'..'9') ARABIC_INDIC[c - '0'] else c)
        }
        return out.toString()
    }

    /** «٤ أذكار» on a chapter row, with the Arabic plural the number asks for. */
    fun chapterItems(count: Int): String = when {
        count == 1 -> "ذكر واحد"
        count == 2 -> "ذكران"
        count in 3..10 -> digits(count) + " أذكار"
        else -> digits(count) + " ذكرًا"
    }

    /** «٧ آيات» under a sura name. */
    fun ayahs(count: Int): String = when {
        count == 1 -> "آية واحدة"
        count == 2 -> "آيتان"
        count in 3..10 -> digits(count) + " آيات"
        else -> digits(count) + " آية"
    }
}
