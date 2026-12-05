package com.uobidah.madridtv.screenhome

/** What a religious line is. The label is the type itself, so no view decides what a line is called. */
enum class ReligiousKind(val label: String) { AYAH("آية"), HADITH("حديث"), MAWIZA("موعظة") }

/**
 * One line of the religious slot: what it is, the words themselves, and where they come from. A verse carries its
 * surah and verse, a report from the Prophet ﷺ carries its attribution, and a saying carries none.
 */
data class ReligiousLine(val kind: ReligiousKind, val text: String, val source: String? = null) {
    /** The line as it is drawn: the label of its own type, the words, then the source when there is one. */
    fun drawn(): String = kind.label + ": " + text + (source?.let { " (" + it + ")" } ?: "")
}

/** The eight lines he fixed on 5 December, in his order. Nothing here is added, reordered, paraphrased or relabelled. */
object Religious {
    val LINES = listOf(
        ReligiousLine(ReligiousKind.AYAH, "فَإِنَّ مَعَ الْعُسْرِ يُسْرًا", "الشرح 5"),
        ReligiousLine(ReligiousKind.HADITH, "إنما الأعمال بالنيات", "متفق عليه"),
        ReligiousLine(ReligiousKind.MAWIZA, "الصبر مفتاح الفرج"),
        ReligiousLine(ReligiousKind.HADITH, "الدين النصيحة", "رواه مسلم"),
        ReligiousLine(ReligiousKind.AYAH, "وَمَن يَتَّقِ اللَّهَ يَجْعَل لَّهُ مَخْرَجًا", "الطلاق 2"),
        ReligiousLine(ReligiousKind.HADITH, "المسلم من سلم المسلمون من لسانه ويده", "متفق عليه"),
        ReligiousLine(ReligiousKind.HADITH, "اتق الله حيثما كنت، وأتبع السيئة الحسنة تمحها، وخالق الناس بخلق حسن", "رواه الترمذي"),
        ReligiousLine(ReligiousKind.HADITH, "من كان يؤمن بالله واليوم الآخر فليقل خيرًا أو ليصمت", "متفق عليه")
    )
}
