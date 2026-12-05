package com.uobidah.madridtv.designkit

/**
 * The kit's 21 icons. Each is a vector drawable on a 24 x 24 grid, drawn with one 1.75 stroke,
 * round caps and round joins, and nothing else: no fill, no glyph character, no raster.
 * At 48dp the stroke lands at 3.5dp, which holds up on a 720p panel from three metres.
 */
object Icons {
    const val GRID = 24f
    const val STROKE = 1.75f
    const val RES_PREFIX = "dk_ic_"

    enum class Icon(val id: String, val label: String, val mirrorsInRtl: Boolean) {
        HOME("home", "الرئيسية", false),
        TV_LIVE("tv-live", "بث مباشر", false),
        RADIO("radio", "الراديو", false),
        QURAN("quran", "القرآن", false),
        ADHKAR("adhkar", "الأذكار", false),
        PRAYER("prayer", "الصلاة", false),
        FOOTBALL("football", "المباريات", false),
        CALENDAR("calendar", "المواعيد", false),
        STAR("star", "المفضلة", false),
        SETTINGS("settings", "الإعدادات", false),
        SEARCH("search", "بحث", false),
        APPS("apps", "التطبيقات", false),
        HDMI("hdmi", "المدخل", false),
        SUN("sun", "الشمس", false),
        CLOUD("cloud", "الغيوم", false),
        PLAY("play", "تشغيل", false),
        PAUSE("pause", "إيقاف مؤقت", false),
        VOLUME("volume", "الصوت", false),
        REFRESH("refresh", "تحديث", false),
        WIFI_OFF("wifi-off", "لا يوجد اتصال", false),
        CHEVRON("chevron", "رجوع", true);

        val resName: String get() = RES_PREFIX + id.replace('-', '_')
    }

    val CANONICAL: List<Icon> = Icon.values().toList()

    /** Directional icons: the only ones that flip under RTL. Media transport never mirrors. */
    val MIRRORED: List<Icon> = CANONICAL.filter { it.mirrorsInRtl }

    /** Names kept from the first cut so no screen breaks. Drawn in the same system, not part of the 21. */
    val LEGACY: List<String> = listOf("bell", "clock")
}
