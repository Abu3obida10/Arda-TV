package com.uobidah.madridtv.screensettings.pages

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.uobidah.madridtv.designkit.Icons
import com.uobidah.madridtv.screensettings.Scheme

/**
 * Which sources feed the scores, and which of them are answering right now. A row is focusable and clicking it asks the
 * host to re-query that one source; the header row asks for all of them.
 */
class ScoreSourcesPage(
    context: Context,
    sources: List<SourceRow>,
    nowEpochMs: Long,
    private val onRefreshSource: (String) -> Unit,
    private val onRefreshAll: () -> Unit,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val page = PageFrame(context, "مصادر النتائج", "أي مصدر يرد الآن، وأيها قديم")
    private val s: Scheme get() = page.scheme

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        addView(page, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val live = sources.count { it.state == SourceState.LIVE }
        page.body.addView(
            textOf(context, "$live من ${sources.size} مصادر ترد الآن", 18f, s.text, bold = true, lines = 2),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(4f) }
        )
        if (sources.isEmpty()) {
            page.body.addView(textOf(context, "لا يوجد مصدر مضبوط", 16f, s.muted, lines = 2),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(8f) })
        }
        sources.forEach { src ->
            page.body.addView(sourceRow(src, nowEpochMs),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(6f) })
        }
        page.body.addView(refreshRow(),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(10f) })
        post { firstTarget()?.requestFocus() }
    }

    fun handleBack(): Boolean { onBack(); return true }

    private fun firstTarget(): View? {
        var found: View? = null
        fun walk(v: View) {
            if (found != null) return
            if (v.isFocusable && v.isClickable) { found = v; return }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(page)
        return found
    }

    private fun stateWord(st: SourceState) = when (st) {
        SourceState.LIVE -> "يرد الآن"
        SourceState.STALE -> "قديم"
        SourceState.DOWN -> "متوقف"
        SourceState.NEVER -> "لم يُجرَّب بعد"
    }

    private fun sourceRow(src: SourceRow, now: Long): View = rowOf(context, s, "المصدر ${src.nameAr}", { onRefreshSource(src.id) }) { row ->
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(textOf(context, src.nameAr.ifBlank { ABSENT }, 16f, s.text, bold = true, lines = 1),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(textOf(context, if (src.kind == "telegram") "تلغرام" else "موقع", 12f, s.muted, lines = 1),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = context.px(8f) })
        top.addView(textOf(context, stateWord(src.state), 14f, if (src.state == SourceState.LIVE) s.accent else s.muted, bold = true, lines = 1),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = context.px(10f) })
        col.addView(top)
        col.addView(textOf(context, "آخر إجابة " + ageAr(now, src.lastOkEpochMs), 14f, s.muted, lines = 1),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(2f) })
        col.addView(textOf(context, "الاستجابة " + (src.lastLatencyMs?.let { "$it مللي" } ?: ABSENT), 12f, s.muted, lines = 1))
        col.addView(textOf(context, "اليوم: ${src.answersToday} إجابة و ${src.misses} غياب", 12f, s.muted, lines = 1))
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(iconOf(context, Icons.Icon.REFRESH, s.muted, 20f))
    }

    private fun refreshRow(): View = rowOf(context, s, "تحديث كل المصادر", { onRefreshAll() }) { row ->
        row.addView(iconOf(context, Icons.Icon.REFRESH, s.accent, 22f))
        row.addView(textOf(context, "تحديث كل المصادر", 18f, s.text, bold = true, lines = 1),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = context.px(10f) })
    }
}
