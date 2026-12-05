package com.uobidah.madridtv.booster

/** صف في القائمة الكاملة: كل تطبيق، ما فيش اختصار ولا "و٣ كمان". */
data class UiRow(val title: String, val status: String, val closed: Boolean)

data class UiNumbers(
    /** null = الرقم مش متاح، والشاشة تكتب "الرقم مش متاح" مش صفر. */
    val freedMb: String?,
    val availBeforeMb: String?,
    val availAfterMb: String?,
    val totalMb: String?,
)

data class BoosterUiModel(
    val headline: String,
    val numbers: UiNumbers,
    val closedRows: List<UiRow>,
    val skippedRows: List<UiRow>,
    val verifyNote: String?,
)

object BoosterUiMapper {
    const val ABSENT = "الرقم مش متاح"

    fun map(run: BoostRun): BoosterUiModel = when (run) {
        is BoostRun.NothingToClose -> BoosterUiModel("مفيش حاجة تتقفل دلوقتي", UiNumbers(null, null, null, null), emptyList(), emptyList(), null)
        is BoostRun.NoMemoryReading -> BoosterUiModel("ما قدرتش أقرأ الرام، فمقفلتش حاجة", UiNumbers(null, null, null, null), emptyList(),
            run.skipped.map { UiRow(it.app.label, it.reason.ar, false) }, null)
        is BoostRun.Done -> done(run.report)
    }

    private fun done(r: BoostReport): BoosterUiModel {
        val freed = r.freedBytes.coerceAtLeast(0L)
        val rows = r.results.map { UiRow(it.app.label, it.outcome.ar, it.outcome == Outcome.CONFIRMED_STOPPED) }
        val confirmed = r.count(Outcome.CONFIRMED_STOPPED)
        val head = if (r.verified) "اتقفل $confirmed تطبيق، والرام رجع ${BoostPlanner.formatMb(freed)} ميجا"
        else "اتبعت طلب قفل ${r.results.size} تطبيق، والرام المتاح زاد ${BoostPlanner.formatMb(freed)} ميجا"
        return BoosterUiModel(
            head,
            UiNumbers(BoostPlanner.formatMb(freed), BoostPlanner.formatMb(r.before.availBytes), BoostPlanner.formatMb(r.after.availBytes), BoostPlanner.formatMb(r.after.totalBytes)),
            rows,
            r.skipped.map { UiRow(it.app.label, it.reason.ar, false) },
            if (r.verified) null else "أندرويد مش بيسمح أشوف العمليات، فمقدرتش أتأكد تطبيق تطبيق. الرقم محسوب من قراءة الرام قبل وبعد.",
        )
    }
}
