package com.uobidah.madridtv.booster

/** نوع التطبيق (مبسّط من ApplicationInfo.category). */
enum class AppCategory { AUDIO, VIDEO, GAME, OTHER }

/** أدوار حساسة يكتشفها طبقة أندرويد (لوحة المفاتيح، الوصول، إدخال التلفزيون...). */
enum class Role { IME, ACCESSIBILITY, DEVICE_ADMIN, HOME_LAUNCHER, TV_INPUT, LIVE_WALLPAPER, PERSISTENT }

data class AppInfo(
    val pkg: String,
    val label: String,
    val isSystem: Boolean,
    val category: AppCategory = AppCategory.OTHER,
    val roles: Set<Role> = emptySet(),
    /** آخر استخدام (ms) من UsageStats، أو null لو مفيش بيانات عن التطبيق ده. */
    val lastUsedMs: Long? = null,
)

data class PlanInput(
    val apps: List<AppInfo>,
    val selfPackage: String,
    val foregroundPackage: String?,
    /** true لو في صوت شغال دلوقتي (AudioManager.isMusicActive). */
    val mediaActive: Boolean,
    /** هل صلاحية Usage Access متاحة؟ لو آه، lastUsedMs null معناها "مش مستخدم مؤخراً". */
    val usageDataAvailable: Boolean,
    val userProtected: Set<String> = emptySet(),
    val nowMs: Long,
    /** تطبيق اتستخدم من أقل من كده يتسيب (افتراضي ٢ دقيقة). */
    val recentGraceMs: Long = 2 * 60_000L,
    /** أقدم استخدام لسه نعتبره ممكن يكون في الرام (افتراضي ٢٤ ساعة). */
    val maxAgeMs: Long = 24 * 3_600_000L,
    /**
     * true = تطبيقات النظام العادية (إعلانات، بلوت) تبقى مرشحة. الحزم والأدوار الحساسة (CRITICAL_*)
     * بتفضل ممنوعة دايماً مهما كانت القيمة، عشان ما نبوّظش التلفزيون.
     */
    val allowSystemApps: Boolean = false,
)

enum class SkipReason(val ar: String) {
    SELF("اللانشر نفسه"),
    FOREGROUND("يعمل الآن"),
    USER_PROTECTED("استثنيته بنفسك"),
    SYSTEM_APP("تطبيق نظام"),
    CRITICAL_PACKAGE("حزمة نظام حساسة"),
    CRITICAL_ROLE("خدمة حساسة (كيبورد/وصول/إدخال/لانشر)"),
    MEDIA_PLAYING("يشغّل صوتًا وهو تطبيق وسائط"),
    RECENTLY_USED("استُخدم قبل لحظات"),
    NOT_RECENT("لا دليل على أنه في الذاكرة"),
    HOST_PROTECTED("يعتمد عليه اللانشر (فيديو/راديو/أذان)"),
}

data class Candidate(val app: AppInfo)
data class Skipped(val app: AppInfo, val reason: SkipReason)
data class Plan(val candidates: List<Candidate>, val skipped: List<Skipped>)

/** المسار اللي اتنفّذ بيه الطلب. */
enum class Method(val ar: String) {
    KILL("قفل عمليات الخلفية"),
    HIDE("إيقاف نهائي (Device Owner)"),
    ADB("أمر ADB من الخارج"),
}

/** اللي الجهاز بيسمح بيه فعلاً دلوقتي (بيتقاس، مش بيتفترض). */
data class Capabilities(
    val isDeviceOwner: Boolean,
    val adbEnabled: Boolean,
    val adbWifiEnabled: Boolean,
    val usageAccess: Boolean,
    /** ComponentName بالشكل اللي بيتحط في أمر dpm، مثلاً com.x/com.madridtv.booster.android.BoosterAdminReceiver */
    val adminComponent: String,
) {
    /** الإيقاف النهائي متاح فقط لو التطبيق Device Owner. غير كده لا نقول إنه اتوقف نهائي. */
    val canHide: Boolean get() = isDeviceOwner
}

enum class Outcome(val ar: String) {
    /** اتأكدنا إنه مبقاش ظاهر في العمليات بعد الطلب. */
    CONFIRMED_STOPPED("أُغلق (متأكد)"),
    /** اتأكدنا إنه لسه شغّال بعد الطلب: أندرويد رفض أو رجّعه. */
    STILL_RUNNING("أندرويد رفض الإغلاق أو أعاده للعمل"),
    /** الطلب اتبعت بس مقدرناش نتأكد (أندرويد مش بيسمح نشوف عمليات التطبيقات التانية). */
    REQUESTED_UNVERIFIED("أُرسل طلب الإغلاق، ولم يُتأكد منه"),
    /** مش شغّال أصلاً. */
    NOT_RUNNING("لا يعمل"),
    /** الاستدعاء نفسه فشل (خطأ غير متوقع). */
    ERROR("فشل الطلب"),
    /** أندرويد رفض بسبب صلاحية ناقصة (SecurityException، أو محتاج Device Owner). */
    NEEDS_PERMISSION("لا يُغلق بدون صلاحية"),
    /** setApplicationHidden رجّعت true وisApplicationHidden أكدت: التطبيق متوقف ومخفي (مش ممسوح). */
    HIDDEN("متوقف ومخفي (متأكد، غير محذوف)"),
    /** رجّعناه بـsetApplicationHidden(false) وisApplicationHidden أكدت. */
    RESTORED("عاد للعمل"),
    /** مسار من غير Device Owner: قفلنا الخلفية وخبّيناه من اللانشر بس. مش متوقف نهائي. */
    HIDDEN_FROM_LAUNCHER("أُخفي من اللانشر فقط، وليس متوقفًا نهائيًا"),
    /** حزمة محمية (اللانشر/فيديو/راديو/أذان/حساسة): مفيش تنفيذ. */
    PROTECTED("محمي، لا يُوقف"),
    /** تصنيف خطر ومفيش تأكيد صريح من المستخدم. */
    CONFIRM_NEEDED("خطر: محتاج تأكيد صريح"),
}

data class KillResult(val app: AppInfo, val outcome: Outcome, val detail: String? = null, val method: Method = Method.KILL)

data class MemSnapshot(val totalBytes: Long, val availBytes: Long) {
    val usedBytes: Long get() = totalBytes - availBytes
}

data class BoostReport(
    val before: MemSnapshot,
    val after: MemSnapshot,
    val results: List<KillResult>,
    val skipped: List<Skipped>,
    /** هل قدرنا نتحقق من العمليات الشغالة؟ */
    val verified: Boolean,
) {
    val freedBytes: Long get() = after.availBytes - before.availBytes
    fun count(o: Outcome) = results.count { it.outcome == o }
}
