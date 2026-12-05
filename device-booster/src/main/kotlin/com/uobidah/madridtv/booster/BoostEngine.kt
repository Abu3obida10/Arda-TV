package com.uobidah.madridtv.booster

/** نتيجة التشغيل: التقرير، أو سبب إنه ما اشتغلش. */
sealed interface BoostRun {
    data class Done(val report: BoostReport) : BoostRun
    /** الذاكرة مش مقروءة: منقفلش حاجة ومنعرضش رقم مخترع. */
    data class NoMemoryReading(val skipped: List<Skipped>) : BoostRun
    object NothingToClose : BoostRun
}

class BoostEngine(
    private val selfPackage: String,
    private val apps: AppSource,
    private val procs: ProcessProbe,
    private val mem: MemoryProbe,
    private val killer: Killer,
    private val play: PlayState,
    private val clock: () -> Long,
) {
    fun scan(userProtected: Set<String>, allowSystemApps: Boolean = false): Plan = BoostPlanner.plan(input(userProtected, allowSystemApps))

    private fun input(userProtected: Set<String>, allowSystemApps: Boolean) = PlanInput(
        apps.installedApps(), selfPackage, play.foregroundPackage(), play.mediaActive(),
        play.usageAccess(), userProtected, clock(), allowSystemApps = allowSystemApps,
    )

    fun boost(userProtected: Set<String>, allowSystemApps: Boolean = false): BoostRun {
        val plan = scan(userProtected, allowSystemApps)
        if (plan.candidates.isEmpty()) return BoostRun.NothingToClose
        val before = mem.snapshot() ?: return BoostRun.NoMemoryReading(plan.skipped)
        // نعيد الفحص لحظة التنفيذ: لو المستخدم فتح حاجة بين الفحص والقفل ما نلمسهاش.
        val fresh = input(userProtected, allowSystemApps)
        val targets = mutableListOf<AppInfo>()
        val lateSkipped = plan.skipped.toMutableList()
        for (c in plan.candidates) {
            val r = BoostPlanner.skipReason(c.app, fresh)
            if (r == null) targets += c.app else lateSkipped += Skipped(c.app, r)
        }
        val runningBefore = procs.runningPackages()
        val errors = mutableMapOf<String, String>()
        val denied = mutableSetOf<String>()
        for (t in targets) when (val k = killer.kill(t.pkg)) {
            KillCall.Sent -> {}
            is KillCall.Denied -> { denied += t.pkg; k.detail?.let { errors[t.pkg] = it } }
            is KillCall.Failed -> errors[t.pkg] = k.detail
        }
        val runningAfter = procs.runningPackages()
        val after = mem.snapshot() ?: before
        val results = BoostPlanner.classify(targets, runningBefore, runningAfter, errors, denied)
        val verified = runningBefore != null && runningAfter != null
        return BoostRun.Done(BoostReport(before, after, results, lateSkipped, verified))
    }
}
