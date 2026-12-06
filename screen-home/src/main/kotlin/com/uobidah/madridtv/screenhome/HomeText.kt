package com.uobidah.madridtv.screenhome

/** Every Arabic string of the home screen. Nothing here is a number, and nothing here fills a gap the feed left: an
 *  absent value collapses and the place it would have taken stays empty. */
object HomeText {
    const val LIVE = "مباشر"
    /** The score is real but its clock is not current: said, not hidden. */
    const val LIVE_BEHIND = "مباشر متأخر"
    const val HALF_TIME = "انتهاء الشوط الأول"
    const val FULL_TIME = "انتهاء المباراة"
    /** The short word the corner pill uses when the match is over: the pill is a state, not a sentence. */
    const val ENDED = "انتهت"
    /** A match the source has put off: the pill prints the state word in the time's place, never the old kickoff. */
    const val DELAYED = "متأجل"
    /** The hijri year's own suffix, as his bar prints it: «١٤٤٨ هـ». */
    const val HIJRI_SUFFIX = "هـ"
    /** The Gregorian year's own suffix, as his bar prints it: «٢٠٢٦ م». */
    const val GREGORIAN_SUFFIX = "م"
    const val TODAY = "اليوم"
    const val TOMORROW = "غدا"
    const val AM = "ص"
    const val PM = "م"
    const val DEGREE = "°"
    const val COMMENTATOR_LABEL = "المعلق"
    /** The commentator the source has not named yet: the field is still drawn, said, not left blank. */
    const val COMMENTATOR_UNKNOWN = "لم يُعلن بعد"
    const val CHANNEL_LABEL = "القناة"
    const val VENUE_LABEL = "الملعب"
    /** A goal the feed published without a scorer name: the row still has to exist, and it may not invent a name. */
    const val GOAL = "هدف"
    const val REFEREE_LABEL = "الحكم"
    const val MARK_SINGLE = "مصدر واحد"
    const val MARK_CONFLICT = "تعارض"
    const val PRAYER_TITLE = "الصلاة"
    const val PRAYER_NEXT = "الصلاة القادمة"
    const val PRAYER_REMAINING = "متبقي"
    const val AFTER = "بعد"
    const val MINUTE_SHORT = "د"
    const val PRAYER_UNAVAILABLE = "مواقيت الصلاة غير متاحة"
    const val WEATHER_UNAVAILABLE = "الطقس غير متاح"
    const val FORECAST_UNAVAILABLE = "توقعات الطقس غير متاحة"
    const val VERSE_TITLE = "آية اليوم"
    const val NO_MATCH = "لا توجد مباراة معلنة"
    const val TICKER_URGENT = "عاجل"
    /** His wordmark, drawn in the top bar beside the badge. */
    const val WORDMARK = "مدريد TV"
    /** "last update", drawn with the age when the strip has not refreshed inside its own interval. */
    const val STALE = "\u0622\u062E\u0631 \u062A\u062D\u062F\u064A\u062B"
    const val MINUTE_WORD = "\u062F"
    const val HOUR_WORD = "\u0633"
    const val SETTINGS = "الإعدادات"
    const val SEARCH = "بحث"
    const val MENU = "القائمة"
    const val RADIO = "الراديو"
    const val ALL_APPS = "كل التطبيقات"
    const val ADD = "إضافة"
    const val OLD_DATA = "بيانات قديمة"

    val WEEKDAYS = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")
    val MONTHS = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    val HIJRI_MONTHS = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
    val PRAYER_NAMES = mapOf("fajr" to "الفجر", "dhuhr" to "الظهر", "asr" to "العصر", "maghrib" to "المغرب", "isha" to "العشاء")

    fun rain(pct: Int): String = "مطر $pct%"

    /** WMO weather code to Arabic words. Codes outside the standard table give null: absent, not guessed. */
    fun weatherWord(code: Int?): String? = when (code) {
        0 -> "صافي"
        1 -> "غالبا صافي"
        2 -> "غائم جزئيا"
        3 -> "غائم"
        45, 48 -> "ضباب"
        51, 53, 55, 56, 57 -> "رذاذ"
        61, 63, 65, 66, 67 -> "مطر"
        71, 73, 75, 77 -> "ثلج"
        80, 81, 82 -> "زخات مطر"
        85, 86 -> "زخات ثلج"
        95, 96, 99 -> "عاصفة رعدية"
        else -> null
    }
}
