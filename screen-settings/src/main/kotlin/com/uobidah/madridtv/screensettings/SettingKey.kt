package com.uobidah.madridtv.screensettings

/** The module that owns the behaviour a key switches. Every key names exactly one. */
enum class Consumer(val module: String) {
    THEME("design-kit"),
    HOME("screen-home"),
    PRAYER("screen-prayer"),
    STREAM("stream player"),
    RADIO("radio player"),
    ISLAND("dynamic island service"),
    NOTIFIER("match notifier"),
    BOOT("boot receiver"),
    NAVIGATION("settings navigation"),
    BOOSTER("memory booster"),
    UPDATER("updater")
}

/** Where in the code the key is read. [symbol] is what the owning module calls, so a reviewer can grep for it. */
data class Reader(val consumer: Consumer, val symbol: String)

/** Board position. Order of the enum entries is the order shown on screen. */
enum class SectionId(val titleAr: String) {
    LOOK("المظهر"),
    HOME("الرئيسية"),
    MATCHES("المباريات"),
    PRAYER("الصلاة والأذكار"),
    STREAM("البث والإذاعة"),
    ISLAND("البطاقة العائمة والإشعارات"),
    SYSTEM("النظام والتشغيل"),
    ABOUT("التحديثات وعن التطبيق")
}

enum class PartId(val section: SectionId, val titleAr: String) {
    LOOK_APPEARANCE(SectionId.LOOK, "المظهر والتخطيط"),
    HOME_SCREEN(SectionId.HOME, "الشاشة الرئيسية"),
    MATCHES_TEAMS(SectionId.MATCHES, "الفرق المفضلة"),
    MATCHES_SOURCES(SectionId.MATCHES, "مصادر النتائج"),
    PRAYER_TIMES(SectionId.PRAYER, "مواقيت الصلاة"),
    STREAM_IPTV(SectionId.STREAM, "قوائم IPTV"),
    STREAM_RADIO(SectionId.STREAM, "الإذاعة"),
    ISLAND_OVER_APPS(SectionId.ISLAND, "البطاقة العائمة فوق التطبيقات"),
    ISLAND_ALERTS(SectionId.ISLAND, "تنبيهات المباراة"),
    SYSTEM_ACTIVATION(SectionId.SYSTEM, "التشغيل والرجوع"),
    SYSTEM_BOOSTER(SectionId.SYSTEM, "تنظيف الذاكرة والتسريع"),
    ABOUT_UPDATES(SectionId.ABOUT, "التحديثات"),
    ABOUT_DEVICE(SectionId.ABOUT, "حول الجهاز والتشخيص")
}

/**
 * Every switch of the settings screen. Each one is stored under [id], has a default, and names the code that reads it.
 * A key without a real reader must not be added: the baseline test rejects it.
 */
enum class SettingKey(
    val id: String,
    val part: PartId,
    val labelAr: String,
    val descAr: String,
    val default: Boolean,
    val reader: Reader
) {

    HOME_PRAYER_CARD("home.prayer_card", PartId.HOME_SCREEN, "بطاقة مواقيت الصلاة", "إظهار مواقيت الصلاة في الرئيسية", true, Reader(Consumer.HOME, "HomeState.showPrayerCard")),
    HOME_WEATHER_CARD("home.weather_card", PartId.HOME_SCREEN, "بطاقة الطقس", "إظهار الطقس في الرئيسية", true, Reader(Consumer.HOME, "HomeState.showWeatherCard")),
    HOME_RADIO_STRIP("home.radio_strip", PartId.HOME_SCREEN, "شريط الإذاعة", "شريط الإذاعة أسفل الرئيسية", true, Reader(Consumer.HOME, "HomeState.showRadioStrip")),
    HOME_INPUTS_OPENS_APP("home.inputs_opens_app", PartId.HOME_SCREEN, "زر المدخلات يفتح تطبيق المدخلات", "الزر يفتح تطبيق المدخلات في التلفزيون", true, Reader(Consumer.HOME, "InputsButton.opensInputsApp")),
    HOME_UPDATE_POPUP("home.update_popup", PartId.HOME_SCREEN, "نافذة التحديث عند الفتح", "تنبيه عند وجود تحديث جديد", true, Reader(Consumer.UPDATER, "UpdatePrompt.showOnLaunch")),
    HOME_WHATS_NEW("home.whats_new", PartId.HOME_SCREEN, "شاشة ما الجديد", "عرض الجديد بعد كل تحديث", true, Reader(Consumer.UPDATER, "WhatsNew.showAfterUpdate")),

    PRAYER_ADHAN("prayer.adhan", PartId.PRAYER_TIMES, "رفع الأذان", "تشغيل صوت الأذان في وقته", true, Reader(Consumer.PRAYER, "PrayerAudio.playAdhan")),
    // Two switches used to sit here, تنبيه قبل الأذان and صوت الإقامة. Both are a number of minutes, not an on or off: the
    // reminder is N minutes before the adhan and the iqama is N minutes after it, and the alarm side stores those minutes.
    // They were drawn with no handler, so they were removed rather than left on the screen claiming to work. They come
    // back in the settings redesign as a minutes picker, with the numbers he chooses.

    IPTV_AUTO_QUALITY("stream.auto_quality", PartId.STREAM_IPTV, "الجودة التلقائية", "اختيار الجودة حسب سرعة الإنترنت", true, Reader(Consumer.STREAM, "PlayerQuality.auto")),
    IPTV_DUAL_PIP("stream.dual_pip", PartId.STREAM_IPTV, "نافذتان مصغرتان معا", "تشغيل نافذتين صغيرتين معا", false, Reader(Consumer.STREAM, "PipHost.allowTwoWindows")),
    IPTV_CACHE_LISTS("stream.cache_lists", PartId.STREAM_IPTV, "حفظ قوائم القنوات على الجهاز", "تحميل القوائم مرة واحدة وحفظها", true, Reader(Consumer.STREAM, "ChannelListStore.persist")),

    RADIO_CAIRO_FIRST("radio.cairo_first", PartId.STREAM_RADIO, "إذاعة القرآن الكريم من القاهرة أولا", "تبدأ القائمة بإذاعة القاهرة", true, Reader(Consumer.RADIO, "RadioOrder.cairoFirst")),
    RADIO_RESUME_LAST("radio.resume_last", PartId.STREAM_RADIO, "استئناف آخر محطة", "يعود لآخر محطة كنت تسمعها", true, Reader(Consumer.RADIO, "RadioSession.resumeLast")),

    ISLAND_ENABLED("island.enabled", PartId.ISLAND_OVER_APPS, "تشغيل البطاقة العائمة", "البطاقة العائمة تظهر فوق كل التطبيقات", true, Reader(Consumer.ISLAND, "IslandService.enabled")),
    ISLAND_ON_GOAL("island.on_goal", PartId.ISLAND_OVER_APPS, "عند الهدف", "إظهار الهدف مع اسم اللاعب", true, Reader(Consumer.ISLAND, "IslandEvents.goal")),
    ISLAND_ON_KICKOFF("island.on_kickoff", PartId.ISLAND_OVER_APPS, "عند بداية المباراة", "إظهار بداية المباراة", true, Reader(Consumer.ISLAND, "IslandEvents.kickoff")),
    ISLAND_ON_FULLTIME("island.on_fulltime", PartId.ISLAND_OVER_APPS, "عند نهاية المباراة", "إظهار نتيجة نهاية المباراة", true, Reader(Consumer.ISLAND, "IslandEvents.fullTime")),
    ISLAND_ON_PRAYER("island.on_prayer", PartId.ISLAND_OVER_APPS, "عند دخول وقت الصلاة", "إظهار دخول وقت الصلاة", true, Reader(Consumer.ISLAND, "IslandEvents.prayer")),

    ALERT_GOALS("alerts.goals", PartId.ISLAND_ALERTS, "إشعار الأهداف", "إشعار عند كل هدف", true, Reader(Consumer.NOTIFIER, "Notifier.goals")),
    ALERT_FULLTIME("alerts.fulltime", PartId.ISLAND_ALERTS, "إشعار نهاية المباراة", "إشعار بالنتيجة النهائية", true, Reader(Consumer.NOTIFIER, "Notifier.fullTime")),
    ALERT_FAVOURITES_ONLY("alerts.favourites_only", PartId.ISLAND_ALERTS, "المباريات المفضلة فقط", "التنبيهات لمباريات فرقك فقط", false, Reader(Consumer.NOTIFIER, "Notifier.favouritesOnly")),
    ALERT_WHILE_WATCHING("alerts.while_watching", PartId.ISLAND_ALERTS, "إشعارات أثناء المشاهدة", "التنبيهات تظهر حتى أثناء المشاهدة", true, Reader(Consumer.NOTIFIER, "Notifier.whileWatching")),
    // The feed publishes more moments than the two the app used to derive itself: a lineup, the cards, the substitutions
    // and the match's own kickoff and half-time. Each kind has its own switch so one noisy kind can be turned off
    // without losing the rest.
    ALERT_LINEUPS("alerts.lineups", PartId.ISLAND_ALERTS, "إشعار التشكيلات", "إشعار عند نشر تشكيل المباراة", true, Reader(Consumer.NOTIFIER, "Notifier.lineups")),
    ALERT_EVENTS("alerts.events", PartId.ISLAND_ALERTS, "إشعار الكروت والتبديلات", "بطاقة أو تبديل أو بداية الشوط الثاني", true, Reader(Consumer.NOTIFIER, "Notifier.events")),
    ALERT_KICKOFF("alerts.kickoff", PartId.ISLAND_ALERTS, "إشعار قبل المباراة", "قبل الانطلاق بـ15 دقيقة وعند البداية", true, Reader(Consumer.NOTIFIER, "Notifier.kickoff")),

    BOOT_OPEN_LAUNCHER("system.boot_open_launcher", PartId.SYSTEM_ACTIVATION, "فتح اللانشر عند تشغيل التلفزيون", "اللانشر يفتح مع تشغيل التلفزيون", true, Reader(Consumer.BOOT, "BootReceiver.openLauncher")),
    BACK_TO_PREVIOUS_TAB("system.back_to_previous_tab", PartId.SYSTEM_ACTIVATION, "الرجوع من الإعدادات إلى التبويب السابق", "زر الرجوع يعيدك للتبويب السابق", true, Reader(Consumer.NAVIGATION, "SettingsNav.back")),

    BOOST_AUTO("system.boost_auto", PartId.SYSTEM_BOOSTER, "تنظيف تلقائي في الخلفية", "إغلاق التطبيقات الخلفية تلقائيا", false, Reader(Consumer.BOOSTER, "Booster.background")),
    BOOST_ON_OPEN("system.boost_on_open", PartId.SYSTEM_BOOSTER, "تنظيف عند فتح اللانشر", "تنظيف الذاكرة عند فتح اللانشر", false, Reader(Consumer.BOOSTER, "Booster.onLauncherOpen")),

    BETA_CHANNEL("about.beta_channel", PartId.ABOUT_UPDATES, "القناة التجريبية", "استقبال النسخ التجريبية", false, Reader(Consumer.UPDATER, "UpdateChannel.includePrerelease"));

    companion object {
        private val byId = values().associateBy { it.id }
        fun fromId(id: String): SettingKey? = byId[id]
    }
}

/** Parts that hold a page, not a switch. The host opens them; this module only says which one was picked. */
enum class Destination(val part: PartId, val labelAr: String, val descAr: String) {
    FAVOURITE_TEAMS(PartId.MATCHES_TEAMS, "تعديل الفرق المفضلة", "اختيار الفرق التي تتابعها في الرئيسية"),
    SCORE_SOURCES(PartId.MATCHES_SOURCES, "تعديل مصادر النتائج", "ترتيب مصادر النتائج ومصدرها الأول"),
    DEVICE_DIAGNOSTICS(PartId.ABOUT_DEVICE, "تشخيص الجهاز", "حالة الذاكرة والتخزين وإصدار النظام"),
    // The prayer sounds picker lives in its own module and is built by the host; this row is the way in. It is drawn only
    // when the host says it can back it with a panel, so a build without that wiring shows no row rather than a dead one.
    PRAYER_SOUNDS(PartId.PRAYER_TIMES, "أصوات التنبيه", "التنبيه والأذان والإقامة لكل صلاة")
}

/** A setting with a fixed list of values. The stored value is the value's [id]. Every one is read live by the module in [reader]. */
enum class ChoiceKey(
    val id: String,
    val part: PartId,
    val labelAr: String,
    val descAr: String,
    val values: List<ChoiceValue>,
    val reader: Reader
) {
    LAYOUT("look.layout", PartId.LOOK_APPEARANCE, "التخطيط", "شكل الشاشة الرئيسية",
        listOf(ChoiceValue("match_cards", "بطاقات المباريات"), ChoiceValue("cinematic", "السينمائي")), Reader(Consumer.HOME, "HomeLayout.current")),
    FONT_FAMILY("look.font_family", PartId.LOOK_APPEARANCE, "خط الواجهة", "الخط المستخدم في كل الشاشات",
        listOf(ChoiceValue("kufi", "الكوفي"), ChoiceValue("amiri", "أميري"), ChoiceValue("cairo", "القاهرة"),
            ChoiceValue("almarai", "المراعي"), ChoiceValue("tajawal", "تجوال"), ChoiceValue("plex_arabic", "آي بي إم بلكس")),
        Reader(Consumer.THEME, "Typography.family")),
    FONT_SIZE("look.font_size", PartId.LOOK_APPEARANCE, "حجم الخط", "ينطبق على كل الشاشات فورا",
        listOf(ChoiceValue("small", "صغير"), ChoiceValue("medium", "متوسط"), ChoiceValue("large", "كبير")), Reader(Consumer.THEME, "Typography.scale")),
    COLOR_SCHEME("look.color_scheme", PartId.LOOK_APPEARANCE, "نظام الألوان", "ألوان البطاقات والإطارات",
        listOf(ChoiceValue("royal", "كحلي ملكي"), ChoiceValue("emerald_gold", "زمردي وذهبي"), ChoiceValue("navy_gold", "كحلي وذهبي"), ChoiceValue("teal_mint", "فيروزي ونعناعي")), Reader(Consumer.THEME, "Theme.scheme")),
    BACKGROUND("look.background", PartId.LOOK_APPEARANCE, "الخلفية", "ثابتة أو متحركة حسب الأداء",
        listOf(ChoiceValue("night_stand", "مدرج الليل"), ChoiceValue("navy_plain", "كحلي سادة"), ChoiceValue("stand_motion", "مدرج متحرك")), Reader(Consumer.THEME, "Background.style")),
    ISLAND_SIZE("island.size", PartId.ISLAND_OVER_APPS, "حجم البطاقة العائمة", "حجم الشريط عند ظهوره",
        listOf(ChoiceValue("small", "صغير"), ChoiceValue("medium", "متوسط"), ChoiceValue("large", "كبير")), Reader(Consumer.ISLAND, "IslandView.size")),
    // The adhkar reminder card on the home. Both times are minutes away from a prayer the launcher already computes, so
    // they move with the year; the stored value is the number of minutes. Evening is BEFORE Maghrib on purpose.
    ADHKAR_REMINDER("adhkar.reminder", PartId.PRAYER_TIMES, "تذكير الأذكار", "بطاقة على الشاشة الرئيسية، بدون صوت",
        listOf(ChoiceValue("on", "مفعّل"), ChoiceValue("off", "متوقف")), Reader(Consumer.HOME, "AdhkarController.settings.enabled")),
    ADHKAR_MORNING("adhkar.morning_after_fajr", PartId.PRAYER_TIMES, "أذكار الصباح بعد الفجر", "كم دقيقة بعد أذان الفجر",
        listOf("15", "30", "45", "60", "90", "120").map { ChoiceValue(it, "بعد $it دقيقة") }, Reader(Consumer.HOME, "AdhkarController.settings.morningAfterFajrMin")),
    ADHKAR_EVENING("adhkar.evening_before_maghrib", PartId.PRAYER_TIMES, "أذكار المساء قبل المغرب", "كم دقيقة قبل أذان المغرب",
        listOf("10", "15", "20", "30", "45", "60").map { ChoiceValue(it, "قبل $it دقيقة") }, Reader(Consumer.HOME, "AdhkarController.settings.eveningBeforeMaghribMin"));

    /** The value shown when nothing was stored: the second entry for sizes, one hour after Fajr, twenty minutes before Maghrib, else the first. */
    val default: ChoiceValue get() = when (this) {
        FONT_SIZE, ISLAND_SIZE -> values[1]
        ADHKAR_MORNING -> values.first { it.id == "60" }
        ADHKAR_EVENING -> values.first { it.id == "20" }
        else -> values[0]
    }
    fun byId(id: String?): ChoiceValue = values.firstOrNull { it.id == id } ?: default
    fun next(current: ChoiceValue): ChoiceValue = values[(values.indexOf(current) + 1) % values.size]
}

data class ChoiceValue(val id: String, val labelAr: String)
