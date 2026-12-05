package com.uobidah.madridtv.screensettings.pages

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.uobidah.madridtv.designkit.Icons
import com.uobidah.madridtv.screensettings.Scheme

/**
 * What the app knows about the device, the published data feeds it reads, the network, and the last faults.
 * Every row is focusable; clicking one copies "label: value" so he can paste it to us instead of screenshotting.
 */
class DeviceDiagnosticsPage(
    context: Context,
    device: DeviceFacts,
    feeds: List<FeedRow>,
    network: NetworkFacts,
    faults: List<Fault>,
    nowEpochMs: Long,
    private val onRefresh: () -> Unit,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val page = PageFrame(context, "تشخيص الجهاز", "الجهاز، خلاصة البيانات، الشبكة، آخر الأخطاء")
    private val s: Scheme get() = page.scheme
    private val now = nowEpochMs

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        addView(page, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        section("خلاصة البيانات")
        if (feeds.isEmpty()) note("لا توجد خلاصة مسجلة")
        feeds.forEach { feedRow(it) }

        section("الشبكة")
        kv("الاتصال", if (network.connected) "متصل" else "غير متصل")
        kv("النوع", network.type)
        kv("العنوان المحلي", network.localIp)
        kv("الاستجابة", network.latencyMs?.let { "$it مللي" })
        kv("آخر فحص", ageAr(now, network.checkedAtEpochMs))

        section("آخر الأخطاء")
        if (faults.isEmpty()) note("لا يوجد خطأ مسجل")
        faults.take(6).forEach { faultRow(it) }

        section("الجهاز")
        kv("الطراز", device.model)
        kv("الشركة", device.manufacturer)
        kv("أندرويد", device.androidRelease)
        kv("إصدار النظام", device.sdkInt?.toString())
        kv("الذاكرة", device.ramMb?.let { "$it ميجابايت" })
        kv("المساحة الحرة", device.storageFreeMb?.let { "$it ميجابايت" })
        kv("الشاشة", device.screen)
        kv("إصدار التطبيق", device.appVersion?.let { v -> device.versionCode?.let { "$v ($it)" } ?: v })
        kv("مدة التشغيل", device.uptimeHours?.let { "$it ساعة" })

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

    private fun section(title: String) {
        page.body.addView(textOf(context, title, 20f, s.accent, bold = true, lines = 1),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.px(12f)
                bottomMargin = context.px(4f)
            })
    }

    private fun note(text: String) {
        page.body.addView(textOf(context, text, 16f, s.muted, lines = 2),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(4f) })
    }

    private fun kv(label: String, value: String?) {
        val shown = value?.takeIf { it.isNotBlank() } ?: ABSENT
        page.body.addView(rowOf(context, s, "$label: $shown", { copyToClipboard(context, label, shown) }) { row ->
            row.addView(textOf(context, label, 14f, s.muted, lines = 1),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            row.addView(textOf(context, shown, 16f, s.text, bold = true, lines = 2),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = context.px(12f) })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(4f) })
    }

    private fun feedRow(f: FeedRow) {
        val old = f.generatedAtEpochMs != null && now - f.generatedAtEpochMs > 2 * 3_600_000L
        val state = when {
            !f.parsed -> "لم تُقرأ"
            f.rows == 0 -> "قُرئت بلا صفوف"
            old -> "قديمة"
            else -> "قُرئت"
        }
        val desc = "${f.nameAr}: $state"
        page.body.addView(rowOf(context, s, desc, { copyToClipboard(context, f.nameAr, state) }) { row ->
            val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(textOf(context, f.nameAr.ifBlank { ABSENT }, 16f, s.text, bold = true, lines = 2),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(textOf(context, state, 14f, if (f.parsed) s.accent else s.muted, bold = true, lines = 1),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = context.px(10f) })
            col.addView(top)
            // The detail line names the real problem. A feed that was read fine is never reported as a missing part of the file.
            if (f.generatedAtEpochMs == null) {
                col.addView(textOf(context, "وقت التوليد غير متاح", 12f, s.muted, lines = 1))
            } else {
                col.addView(textOf(context, "آخر توليد " + ageAr(now, f.generatedAtEpochMs), 12f, s.muted, lines = 1))
            }
            if (old) col.addView(textOf(context, "البيانات قديمة، تحتاج تحديثا", 12f, s.accent, bold = true, lines = 2))
            if (f.rows != null) col.addView(textOf(context, "عدد الصفوف " + f.rows, 12f, s.muted, lines = 1))
            f.lastFaultAr?.takeIf { it.isNotBlank() }?.let { col.addView(textOf(context, it, 12f, s.muted, lines = 4)) }
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(iconOf(context, Icons.Icon.CLOUD, s.muted, 20f))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(6f) })
    }

    private fun faultRow(f: Fault) {
        val desc = "${f.tag}: ${f.message}"
        page.body.addView(rowOf(context, s, desc, { copyToClipboard(context, f.tag, f.message) }) { row ->
            val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            col.addView(textOf(context, "${f.tag} — ${ageAr(now, f.atEpochMs)}", 14f, s.text, bold = true, lines = 2))
            col.addView(textOf(context, f.message.ifBlank { ABSENT }, 12f, s.muted, lines = 6))
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(6f) })
    }

    private fun refreshRow(): View = rowOf(context, s, "تحديث التشخيص", { onRefresh() }) { row ->
        row.addView(iconOf(context, Icons.Icon.REFRESH, s.accent, 22f))
        row.addView(textOf(context, "تحديث التشخيص", 18f, s.text, bold = true, lines = 1),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = context.px(10f) })
    }
}
