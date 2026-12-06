package com.uobidah.madridtv.booster

/** منطق اختيار المرشحين للقفل. بدون أي اعتماد على أندرويد عشان يتختبر على JVM. */
object BoostPlanner {

    /** حزم حساسة حتى لو ظهرت كتطبيق مستخدم. */
    val criticalPrefixes = listOf(
        "android", "com.android.", "com.google.android.gms", "com.google.android.gsf",
        "com.google.android.tvlauncher", "com.google.android.tv", "com.google.android.inputmethod",
        "com.google.android.webview", "com.mediatek.", "com.mstar.", "com.jvc.",
    )

    fun isCriticalPackage(pkg: String) = criticalPrefixes.any { p ->
        if (p.endsWith(".")) pkg.startsWith(p) else pkg == p || pkg.startsWith("$p.")
    }

    fun plan(input: PlanInput): Plan {
        val candidates = mutableListOf<Candidate>()
        val skipped = mutableListOf<Skipped>()
        for (app in input.apps.distinctBy { it.pkg }) {
            val reason = skipReason(app, input)
            if (reason == null) candidates += Candidate(app) else skipped += Skipped(app, reason)
        }
        return Plan(candidates.sortedBy { it.app.label.lowercase() }, skipped)
    }

    /** الترتيب مهم: أول سبب ينطبق هو اللي يتعرض. null = مرشح للقفل. */
    internal fun skipReason(app: AppInfo, i: PlanInput): SkipReason? {
        if (app.pkg == i.selfPackage) return SkipReason.SELF
        if (app.pkg == i.foregroundPackage) return SkipReason.FOREGROUND
        if (app.pkg in i.userProtected) return SkipReason.USER_PROTECTED
        // الحساس ممنوع دايماً، حتى لو allowSystemApps. الترتيب مهم: الحساس قبل النظام عشان السبب يبان صح.
        if (isCriticalPackage(app.pkg)) return SkipReason.CRITICAL_PACKAGE
        if (app.roles.isNotEmpty()) return SkipReason.CRITICAL_ROLE
        if (app.isSystem && !i.allowSystemApps) return SkipReason.SYSTEM_APP
        if (i.mediaActive && (app.category == AppCategory.AUDIO || app.category == AppCategory.VIDEO))
            return SkipReason.MEDIA_PLAYING
        val last = app.lastUsedMs
        if (last != null && i.nowMs - last < i.recentGraceMs) return SkipReason.RECENTLY_USED
        if (i.usageDataAvailable && (last == null || i.nowMs - last > i.maxAgeMs)) return SkipReason.NOT_RECENT
        return null
    }

    /**
     * يحدد نتيجة كل تطبيق.
     * [runningBefore]/[runningAfter] = null لو أندرويد مش مدّينا نشوف العمليات (الحالة العادية على Android 6+ من غير root/ADB).
     * [errors] = حزم الطلب فيها فشل.
     */
    fun classify(
        targets: List<AppInfo>,
        runningBefore: Set<String>?,
        runningAfter: Set<String>?,
        errors: Map<String, String>,
        permissionDenied: Set<String> = emptySet(),
    ): List<KillResult> = targets.map { app ->
        val err = errors[app.pkg]
        when {
            app.pkg in permissionDenied -> KillResult(app, Outcome.NEEDS_PERMISSION, err)
            err != null -> KillResult(app, Outcome.ERROR, err)
            runningBefore != null && app.pkg !in runningBefore -> KillResult(app, Outcome.NOT_RUNNING)
            runningAfter == null || runningBefore == null -> KillResult(app, Outcome.REQUESTED_UNVERIFIED)
            app.pkg in runningAfter -> KillResult(app, Outcome.STILL_RUNNING)
            else -> KillResult(app, Outcome.CONFIRMED_STOPPED)
        }
    }

    fun formatMb(bytes: Long): String = String.format(java.util.Locale.US, "%.0f", bytes / 1048576.0)

    /**
     * نتيجة الإخفاء. HIDDEN بس لو setApplicationHidden رجّعت true وisApplicationHidden أكدت بعدها.
     * من غير Device Owner الكل NEEDS_PERMISSION (ومنقولش أبداً "اتوقف نهائي").
     */
    fun classifyHide(
        targets: List<AppInfo>,
        isDeviceOwner: Boolean,
        setReturned: Map<String, Boolean>,
        hiddenAfter: Map<String, Boolean>,
        errors: Map<String, String>,
    ): List<KillResult> = targets.map { app ->
        val m = Method.HIDE
        when {
            !isDeviceOwner -> KillResult(app, Outcome.NEEDS_PERMISSION, "يحتاج صلاحية Device Owner", m)
            errors[app.pkg] != null -> KillResult(app, Outcome.ERROR, errors[app.pkg], m)
            setReturned[app.pkg] == true && hiddenAfter[app.pkg] == true -> KillResult(app, Outcome.HIDDEN, null, m)
            setReturned[app.pkg] == false -> KillResult(app, Outcome.ERROR, "النظام رفض الإخفاء", m)
            else -> KillResult(app, Outcome.ERROR, "تعذّر التأكد من الإخفاء", m)
        }
    }

    fun classifyRestore(
        targets: List<AppInfo>,
        isDeviceOwner: Boolean,
        setReturned: Map<String, Boolean>,
        hiddenAfter: Map<String, Boolean>,
        errors: Map<String, String>,
    ): List<KillResult> = targets.map { app ->
        val m = Method.HIDE
        when {
            !isDeviceOwner -> KillResult(app, Outcome.NEEDS_PERMISSION, "يحتاج صلاحية Device Owner", m)
            errors[app.pkg] != null -> KillResult(app, Outcome.ERROR, errors[app.pkg], m)
            setReturned[app.pkg] == true && hiddenAfter[app.pkg] == false -> KillResult(app, Outcome.RESTORED, null, m)
            else -> KillResult(app, Outcome.ERROR, "الرجوع مااتأكدش", m)
        }
    }
}
