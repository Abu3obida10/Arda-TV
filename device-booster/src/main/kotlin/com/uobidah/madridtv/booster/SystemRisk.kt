package com.uobidah.madridtv.booster

enum class Risk(val ar: String) { SAFE("آمن"), DANGEROUS("خطر") }

/** برنامج نظام في تاب «برامج النظام». */
data class SystemAppEntry(
    val app: AppInfo,
    val risk: Risk,
    /** حجم ملف الـAPK (مش استهلاك الرام). null لو مش معروف. */
    val apkSizeBytes: Long?,
    val lastUsedMs: Long?,
    /** موقوف/مخفي دلوقتي (Device Owner) أو مخفي من اللانشر. */
    val stopped: Boolean,
    /** لو غير null: مش هيتوقف أبداً من المعزّز، والسبب. */
    val blocked: SkipReason?,
)

object SystemRisk {
    /** أي اسم حزمة فيه واحدة من دي = خطر (TV/صوت/HDMI/إدخال/تيونر/ليانباك). */
    val dangerTokens = listOf("tv", "audio", "hdmi", "input", "tuner", "leanback")

    fun riskOf(pkg: String, dependsOn: Set<String> = emptySet()): Risk {
        val l = pkg.lowercase()
        return if (pkg in dependsOn || dangerTokens.any { l.contains(it) }) Risk.DANGEROUS else Risk.SAFE
    }

    /**
     * ممنوع نهائياً: اللانشر، اللي اللانشر بيعتمد عليه (فيديو/راديو/أذان)، الحزم والأدوار الحساسة.
     * مفيش تأكيد بيفكّ ده.
     */
    fun hardBlock(app: AppInfo, selfPackage: String, hostProtected: Set<String>): SkipReason? = when {
        app.pkg == selfPackage -> SkipReason.SELF
        app.pkg in hostProtected -> SkipReason.HOST_PROTECTED
        BoostPlanner.isCriticalPackage(app.pkg) -> SkipReason.CRITICAL_PACKAGE
        app.roles.isNotEmpty() -> SkipReason.CRITICAL_ROLE
        else -> null
    }

    /** القرار قبل التنفيذ: null = مسموح. الخطر مسموح بس بتأكيد صريح على الحزمة دي. */
    fun gate(e: SystemAppEntry, confirmedDangerous: Set<String>): Outcome? = when {
        e.blocked != null -> Outcome.PROTECTED
        e.risk == Risk.DANGEROUS && e.app.pkg !in confirmedDangerous -> Outcome.CONFIRM_NEEDED
        else -> null
    }
}
