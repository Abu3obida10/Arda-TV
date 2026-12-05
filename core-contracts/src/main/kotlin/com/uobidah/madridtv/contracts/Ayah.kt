package com.uobidah.madridtv.contracts

/**
 * One Quran verse as a free source prints it. The app never paraphrases, translates or alters the text: a field the
 * source does not give stays null, never guessed.
 */
data class Ayah(
    /** Surah number, 1..114. */
    val surah: Int,
    /** Verse number inside the surah, 1-based. */
    val number: Int,
    /** Surah name in Arabic as the source prints it, e.g. "البقرة". */
    val surahNameAr: String,
    /** The verse text in Arabic, exactly as the source prints it. */
    val textAr: String,
    /** Juz number, 1..30, when the source gives it. */
    val juz: Int?
) {
    /** Reference label for the card, e.g. "سورة البقرة - الآية 255". */
    val referenceAr: String get() = "سورة $surahNameAr - الآية $number"
}

