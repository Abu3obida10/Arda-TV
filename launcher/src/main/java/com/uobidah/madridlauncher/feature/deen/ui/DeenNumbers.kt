package com.uobidah.madridlauncher.feature.deen.ui

/**
 * Numbers the reader composes itself — sura counts, ayah counts, chapter counts, the page
 * number — are Latin, matching the launcher's rule that every number it draws is Latin. Digits
 * inside the text are never touched: the matn is the edition's.
 *
 * [chromeArabicIndic] flips the chrome to Arabic-Indic if that is ever wanted; the ayah markers
 * go through [markerDigits], which ignores the switch.
 */
object DeenNumbers {

    private val ARABIC_INDIC = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    /** False: chrome is Latin. True: chrome is Arabic-Indic. The markers are unaffected. */
    @Volatile
    var chromeArabicIndic: Boolean = false

    fun digits(value: Int): String {
        if (!chromeArabicIndic) return value.toString()
        return markerDigits(value)
    }

    /** Always Arabic-Indic: the ornamental ayah marker inside the page text. */
    fun markerDigits(value: Int): String {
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
