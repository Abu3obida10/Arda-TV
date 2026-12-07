package com.uobidah.madridlauncher.feature.deen.ui

/** Type sizes in canvas units, straight from the spec's table. Nothing below 17. */
object DeenType {
    const val SCREEN_TITLE = 34f
    const val CHAPTER_HEADER = 30f
    const val CHAPTER_ROW_TITLE = 26f
    const val MATN = 40f
    const val PREVIEW = 22f
    const val AYAH = 34f
    const val REFERENCE = 20f
    const val AYAH_NUMBER = 20f
    const val META = 18f
    const val FOOTER = 17f
    const val TILE_NAME = 26f
    const val TILE_META = 17f
    const val LINE_HEIGHT_MATN = 1.9f
    const val LINE_HEIGHT_PREVIEW = 1.8f
    const val LINE_HEIGHT_AYAH = 2.1f
}

/**
 * The two credit lines at the foot of the section: who the text is from and under what licence.
 * They are not a data source note, and they are not on a card.
 *
 * The Quran line is a licence condition of the text itself (CC-BY), so it stays. Both are one line
 * at the smallest size the section uses.
 */
object DeenSource {
    const val ADHKAR = "حصن المسلم: د. سعيد بن علي بن وهف القحطاني، نص إسلام هاوس"
    // The two Latin runs sit inside bidi isolates (U+2066 ... U+2069) so their punctuation does
    // not jump inside the RTL line. Nothing else about the line is touched.
    const val QURAN = "النص القرآني: مشروع تنزيل \u2066Tanzil.net\u2069، رخصة \u2066CC-BY\u2069"
}
