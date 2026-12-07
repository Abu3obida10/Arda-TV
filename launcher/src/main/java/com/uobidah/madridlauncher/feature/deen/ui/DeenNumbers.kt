package com.uobidah.madridlauncher.feature.deen.ui

/**
 * Every number this section draws is Latin, like the rest of the launcher: counts, page numbers,
 * sura numbers, and the digits inside an ayah's marker. The words around them stay Arabic, with
 * the plural the number asks for.
 *
 * The matn itself is never touched: the ayah text is the edition's, and its digits are whatever
 * that edition printed.
 */
object DeenNumbers {

    /** Latin digits, whatever the locale. */
    fun digits(value: Int): String = value.toString()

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
