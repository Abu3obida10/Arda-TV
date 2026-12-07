package com.uobidah.madridlauncher.feature.deen.ui

/** Type sizes in canvas units, straight from the spec's table. Nothing below 17. */
object DeenType {
    const val SCREEN_TITLE = 34f
    const val CHAPTER_HEADER = 30f
    const val CHAPTER_ROW_TITLE = 26f
    const val MATN = 40f
    const val PREVIEW = 22f
    const val AYAH = 40f

    /** Auto-fit range for a mushaf page: the largest size that fits, within these bounds. */
    const val AYAH_FIT_MAX = 96f
    const val AYAH_FIT_MIN = 22f
    const val REFERENCE = 20f
    const val AYAH_NUMBER = 20f

    /** The ayah marker as a share of the fitted page size. */
    const val MARKER_SCALE = 0.86f
    const val META = 18f
    const val FOOTER = 17f
    const val TILE_NAME = 26f
    const val TILE_META = 17f
    const val LINE_HEIGHT_MATN = 1.9f
    const val LINE_HEIGHT_PREVIEW = 1.8f
    const val LINE_HEIGHT_AYAH = 2.1f
}

/** The two attribution lines. The Quran one is a licence condition, not a courtesy. */
object DeenSource {
    const val ADHKAR =
        "حصن المسلم من أذكار الكتاب والسنة، د. سعيد بن علي بن وهف القحطاني، نص إسلام هاوس، روجع على طبعة دار سفير"
    // The two Latin runs sit inside bidi isolates (U+2066 ... U+2069) so their punctuation does
    // not jump inside the RTL line. Nothing else about the line is touched.
    // One wording, the same one settings uses, and no em dashes: they are a
    // punctuation tell he does not want in his product. The two Latin runs keep
    // their bidi isolates so their punctuation cannot jump inside the line.
    const val QURAN =
        "مشروع تنزيل (\u2066Tanzil.net\u2069)، رواية حفص عن عاصم، الرسم العثماني، رخصة \u2066CC-BY\u2069"
}
