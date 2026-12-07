package com.uobidah.madridlauncher.feature.deen.model

/**
 * مكية / مدنية, as the asset spells the type.
 *
 * [UNKNOWN] is the honest answer for a sura the asset does not type: the screen draws no label
 * rather than claiming one of the two.
 */
enum class SuraType(val arabicLabel: String) {
    MECCAN("مكية"),
    MEDINAN("مدنية"),
    UNKNOWN("");

    companion object {
        fun from(raw: String?): SuraType = when (raw?.trim()?.lowercase()) {
            "medinan" -> MEDINAN
            "meccan" -> MECCAN
            else -> UNKNOWN
        }
    }
}

data class Sura(val n: Int, val name: String, val ayas: Int, val type: SuraType)

/** The first sura/ayah of a page, juz or quarter. */
data class PageMark(val n: Int, val sura: Int, val aya: Int)

/** One ayah, exactly as the asset spells it. */
data class Ayah(val sura: Int, val aya: Int, val text: String)

/** One printed page's worth of ayahs, in reading order. */
data class QuranPage(val number: Int, val ayahs: List<Ayah>)

/** Addresses one ayah. Used by the highlight hook the reciters lane will drive. */
data class AyahRef(val sura: Int, val aya: Int)
