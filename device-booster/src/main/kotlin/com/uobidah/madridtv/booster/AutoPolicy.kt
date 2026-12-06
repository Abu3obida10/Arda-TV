package com.uobidah.madridtv.booster

enum class AutoTrigger { LAUNCHER_OPENED, TIMER, LOW_RAM }

data class AutoConfig(
    val enabled: Boolean = true,
    val onLauncherOpen: Boolean = true,
    /** كل كام دقيقة: 0 (مقفول) أو 15 أو 30 أو 60. الافتراضي 30. */
    val everyMinutes: Int = 30,
    val lowRamEnabled: Boolean = true,
    /** تشغيل لما المتاح أقل من النسبة دي من الإجمالي، أو أقل من lowRamMb (أيهما يتحقق). */
    val lowRamPct: Int = 15,
    val lowRamMb: Int = 400,
) {
    val timerMinutes: Int get() = if (everyMinutes in ALLOWED_INTERVALS) everyMinutes else if (everyMinutes <= 0) 0 else 30
    companion object {
        val ALLOWED_INTERVALS = listOf(0, 15, 30, 60)
        const val OPEN_GAP_MIN = 5
        const val TIMER_GAP_MIN = 5
        const val LOW_RAM_GAP_MIN = 10
    }
}

/** قرار التشغيل التلقائي، نقي من أندرويد عشان يتختبر. التلقائي بيقفل الخلفية بس: مش بيخفي ولا بيعطّل أبداً. */
object AutoPolicy {
    sealed interface Decision {
        object Run : Decision
        data class Skip(val why: String) : Decision
    }

    fun isLowRam(availBytes: Long, totalBytes: Long, c: AutoConfig): Boolean =
        availBytes < c.lowRamMb * 1048576L || (totalBytes > 0 && availBytes * 100 < c.lowRamPct.toLong() * totalBytes)

    fun decide(
        cfg: AutoConfig,
        trigger: AutoTrigger,
        lastRunMs: Long?,
        nowMs: Long,
        usageAccess: Boolean,
        mediaActive: Boolean,
        availBytes: Long,
        totalBytes: Long,
        /** وقت أذان/صلاة: المُستدعي بيقول لا تشغّل. */
        noRunWindow: Boolean = false,
    ): Decision {
        if (!cfg.enabled) return Decision.Skip("التنظيف التلقائي معطّل")
        val gapMin = when (trigger) {
            AutoTrigger.LAUNCHER_OPENED -> { if (!cfg.onLauncherOpen) return Decision.Skip("التشغيل عند فتح اللانشر معطّل"); AutoConfig.OPEN_GAP_MIN }
            AutoTrigger.TIMER -> {
                if (cfg.timerMinutes == 0) return Decision.Skip("المؤقت معطّل")
                // من غير Usage Access منعرفش التطبيق اللي قدامك، فمش هنقفل حاجة وإنت بتتفرج عليها.
                if (!usageAccess) return Decision.Skip("المؤقت محتاج صلاحية الاستخدام")
                AutoConfig.TIMER_GAP_MIN
            }
            AutoTrigger.LOW_RAM -> {
                if (!cfg.lowRamEnabled) return Decision.Skip("تشغيل الذاكرة المنخفضة معطّل")
                if (!usageAccess) return Decision.Skip("الرام القليلة محتاجة صلاحية الاستخدام")
                if (!isLowRam(availBytes, totalBytes, cfg)) return Decision.Skip("الرام المتاحة فوق الحد")
                AutoConfig.LOW_RAM_GAP_MIN
            }
        }
        if (noRunWindow) return Decision.Skip("وقت الأذان")
        if (mediaActive) return Decision.Skip("في صوت/فيديو شغال")
        if (lastRunMs != null && nowMs - lastRunMs < gapMin * 60_000L) return Decision.Skip("قريب جدًا من آخر تشغيل")
        return Decision.Run
    }
}
