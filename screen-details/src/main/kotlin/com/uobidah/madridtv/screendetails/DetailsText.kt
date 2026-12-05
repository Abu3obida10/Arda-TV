package com.uobidah.madridtv.screendetails

/** Every user-visible string of the details page. Arabic only; digits are always Latin. */
internal object Ar {
    const val ABSENT = "غير متاح"
    const val HOME_FALLBACK = "الفريق المضيف"
    const val AWAY_FALLBACK = "الفريق الضيف"

    const val NOT_STARTED = "لم تبدأ"

    /** The same weekday and month names the home's cards use, so a kickoff reads the same on both surfaces. */
    val WEEKDAYS = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")
    val MONTHS = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    const val AM = "ص"
    const val PM = "م"
    const val LIVE = "مباشر"
    const val FINISHED = "انتهت"
    const val MINUTE_STALE = "متأخر"

    /** The separator between two facts on one line. */
    const val SEP = "، "

    /** A count of goals in the four Arabic forms: the dual has its own word, and the numeral stays Latin. */
    const val GOAL_ONE = "هدف واحد"
    const val GOAL_DUAL = "هدفان"
    fun goals(n: Int): String = when {
        n == 1 -> GOAL_ONE
        n == 2 -> GOAL_DUAL
        n in 3..10 -> "$n أهداف"
        else -> "$n هدفاً"
    }

    const val SEC_GOALS = "الأهداف"
    const val SEC_INFO = "معلومات المباراة"
    const val SEC_STUDIO = "الأستوديو التحليلي"
    const val SEC_LINEUPS = "التشكيلات"
    const val SEC_STATS = "إحصائيات المباراة"
    const val SEC_H2H = "المواجهات السابقة"
    const val SEC_CARDS = "الكروت"
    const val UNPUBLISHED = "ما لم يُنشر بعد"
    const val UNPUBLISHED_NOTE = "لم تُنشر الكروت ولا التبديلات لهذه المباراة بعد"
    const val SEC_TEAMS = "عن الفريقين"

    /** Blocks of the team card. Each is drawn only when it holds at least one real value. */
    const val BLOCK_TABLE = "الترتيب والنقاط"
    /**
     * No number in this title. It used to carry a count, and the Arabic-Indic five of that count reads as a zero in the
     * kit's font, so the header looked like "last 0 matches" over ten result boxes. The strips show how many there are;
     * the words do not claim a count, and no Arabic-Indic digit is written anywhere in this module.
     */
    const val BLOCK_FORM = "آخر المباريات"
    const val BLOCK_SCORERS = "الهدافون"
    const val BLOCK_ASSISTS = "صناعة الأهداف"
    const val BLOCK_PENALTIES = "ضربات الجزاء"
    const val BLOCK_AVERAGES = "المتوسطات لكل مباراة"
    /** Said in words under the averages block: two averages close to each other are not a broken total. */
    const val AVERAGE_NOTE = "كل رقم هنا متوسط لكل مباراة في الموسم"
    const val BLOCK_DISCIPLINE = "إحصائيات أخرى"
    const val BLOCK_CARDS = "الكروت"
    const val CARDS_NONE = "لا كروت منشورة لهذه المباراة"
    const val BLOCK_SUBS = "التبديلات"
    const val SECOND_YELLOW = "صفراء ثانية"
    const val SUB_ON = "دخل"
    const val SUB_OFF = "خرج"
    const val SUBS_WAITING = "تظهر التبديلات مع التشكيل الرسمي للمباراة"
    const val BLOCK_PREDICTED = "التشكيل المتوقع"
    const val PREDICTED_WAITING = "لم يُنشر التشكيل المتوقع بعد، ويصل عادة قبل انطلاق المباراة بنحو ساعة"
    const val BLOCK_SQUAD = "المدرب والقائمة"
    const val BLOCK_RATING = "التقييم"

    const val GOALS_FOR = "أهداف له"
    const val GOALS_AGAINST = "أهداف عليه"
    const val POSSESSION = "الاستحواذ"
    const val SHOTS = "التسديدات"
    const val SHOTS_ON_TARGET = "على المرمى"
    const val CLEAN_SHEETS = "شباك نظيفة"
    const val YELLOW = "كروت صفراء"
    const val RED = "كروت حمراء"
    const val PENALTIES = "ركلات جزاء"
    const val PENALTIES_MISSED = "ركلات مهدرة"
    const val OWN_GOALS = "أهداف عكسية"
    const val WOODWORK = "عارضة"
    const val DISALLOWED = "أهداف ملغاة"
    const val SQUAD_SIZE = "عدد اللاعبين"
    const val FOREIGN = "لاعبون أجانب"
    const val AVG_AGE = "متوسط العمر"
    const val MARKET_VALUE = "القيمة السوقية"

    const val VENUE = "الملعب"
    const val REFEREE = "الحكم"
    const val PRESENTER = "المقدم"
    const val ANALYSTS = "المحللون"
    const val FORMATION = "الخطة"
    const val COACH = "المدرب"
    const val TAB_SUMMARY = "الملخص"
    const val TAB_STATS = "الإحصائيات"
    const val TAB_LINEUPS = "التشكيلات"
    const val SHOW_EXTRA = "عرض البدلاء والغائبين"
    const val HIDE_EXTRA = "إخفاء البدلاء والغائبين"
    const val STARTERS = "الأساسيون"
    const val BENCH = "البدلاء"
    const val OUT = "الغائبون"
    const val LINEUP_ABSENT = "التشكيل غير متاح بعد"
    /** For a match that has finished: "not yet" is a lie on a match that ended, and he can see the date. */
    const val LINEUP_UNAVAILABLE = "التشكيل غير متاح لهذه المباراة"
    const val CHANNEL = "القناة"
    const val COMMENTATOR = "المعلق"
    const val SEC_EXPECTED = "التشكيل المتوقع"
    const val EXPECTED_WAITING = "لم يُنشر التشكيل المتوقع بعد، ويصل عادة قبل انطلاق المباراة بنحو ساعة"
    const val SEC_SUBS = "التبديلات"
    /** The confirmed sheet, once it replaces the projection in place. */
    const val SEC_SHEET = "التشكيل"
    /** A projection says so, in one word, beside its title. */
    const val PROBABLE_BADGE = "متوقع"
    const val SUBS_PAGE_WAITING = "لم تُنشر التبديلات بعد، وتصل مع التشكيل الرسمي للمباراة"

    const val GOALS_PARTIAL = "بعض الأهداف غير متاحة"
    const val GOALS_ABSENT = "أهداف المباراة غير متاحة"
    const val STATS_BEHIND = "الإحصائيات متأخرة عن المباراة"
    const val STATS_AS_OF = "آخر تحديث"
    /** Under the heading إحصائيات المباراة: the line must not say the heading again, so it says what is missing instead. */
    const val STATS_ABSENT = "لا تتوفر إحصائيات لهذه المباراة"
    const val GOALS_WAITING = "تظهر الأهداف مع انطلاق المباراة"
    const val STATS_WAITING = "تظهر الإحصائيات بعد انطلاق المباراة"
    const val TEAMS_ABSENT = "بيانات الفريقين غير متاحة"
    const val H2H_ABSENT = "لا توجد مواجهات سابقة منشورة"

    const val LOADING = "جارٍ تحميل تفاصيل المباراة"
    const val ASSIST = "تمريرة"
    const val CANCELLED = "ملغى"
    const val CANCELLED_GOAL = "هدف ملغي"
    const val UNCONFIRMED = "غير مؤكد"
    const val PENALTY = "ركلة جزاء"
    const val OWN_GOAL = "هدف في مرماه"

    const val TOP_SCORER = "الهداف"
    const val ASSISTS = "صانع الألعاب الأول"
    const val TABLE = "الترتيب"
    const val TABLE_COMP = "البطولة"
    const val POSITION = "المركز"
    const val POINTS = "النقاط"
    const val PLAYED = "لعب"
    const val GOAL_DIFF = "فارق الأهداف"
    const val FORM = "آخر النتائج"
    const val RATING = "متوسط التقييم"
    const val RATING_RANK = "ترتيب التقييم"
    const val GPM = "أهداف في المباراة"
    const val GCPM = "أهداف مستقبلة في المباراة"

    const val WIN = "فوز"
    const val DRAW = "تعادل"
    const val LOSS = "خسارة"

    const val OLD_COPY = "هذه نسخة قديمة من البيانات"
    const val ERR_OFFLINE = "لا يوجد اتصال بالإنترنت"
    const val ERR_NOT_FOUND = "هذه المباراة غير موجودة في البيانات المنشورة"
    const val ERR_HTTP = "تعذر تحميل تفاصيل المباراة"
    const val ERR_RATE = "المصدر طلب الانتظار قليلا"
    const val ERR_PARSE = "بيانات المباراة وصلت بشكل غير مفهوم"
    const val ERR_NO_DATA = "المصدر لا يملك تفاصيل لهذه المباراة"

    /** Arabic labels for the stat keys the file publishes, used only when a row carries no label of its own. */
    val STAT_LABELS: Map<String, String> = mapOf(
        "possession" to "الاستحواذ",
        "shots" to "التسديدات",
        "shots_on_target" to "التسديد على المرمى",
        "shots_off_target" to "التسديد بعيداً عن المرمى",
        "blocked_shots" to "التسديدات المعترضة",
        "xg" to "الأهداف المتوقعة (xG)",
        "corners" to "الركنيات",
        "fouls" to "الأخطاء",
        "offsides" to "التسللات",
        "yellow_cards" to "البطاقات الصفراء",
        "red_cards" to "البطاقات الحمراء",
        "passes" to "التمريرات",
        "accurate_passes" to "التمريرات الدقيقة",
        "pass_accuracy" to "دقة التمرير",
        "tackles" to "التدخلات",
        "interceptions" to "قطع الكرات",
        "clearances" to "الإبعادات",
        "keeper_saves" to "تصديات الحارس"
    )
}
