package com.uobidah.madridtv.tvinput

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.media.tv.TvContract
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette

/** Facts the screen cannot get from the inventory. A null answer is shown as "غير معروف". */
interface Probes {
    /** "package/activity" of the app that would handle the passthrough URI of [inputId]; null when none does. */
    fun passthroughHandler(inputId: String): String?
    /** Whether the device declares android.software.live_tv; null when it could not be read. */
    fun liveTvFeature(): Boolean?
    /** The video decoders MediaCodec lists for [mime]; null when the platform would not list codecs. */
    fun videoDecoders(mime: String): List<DecoderEntry>?
    /** Total RAM the platform reports, in bytes; null when it could not be read. */
    fun totalRamBytes(): Long?
}

/** [hardware] and [maxInstances] are null when the platform does not say (hardware flag needs Android 10, instances Android 6). */
data class DecoderEntry(val name: String, val hardware: Boolean?, val maxInstances: Int?)

class AndroidProbes(private val ctx: Context) : Probes {
    override fun passthroughHandler(inputId: String): String? = try {
        val i = Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(inputId))
        ctx.packageManager.resolveActivity(i, 0)?.activityInfo?.let { it.packageName + "/" + it.name }
    } catch (e: Exception) { null }
    override fun liveTvFeature(): Boolean? = try { ctx.packageManager.hasSystemFeature("android.software.live_tv") } catch (e: Exception) { null }

    override fun videoDecoders(mime: String): List<DecoderEntry>? = try {
        android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { !it.isEncoder && it.supportedTypes.any { t -> t.equals(mime, ignoreCase = true) } }
            .map { ci ->
                val hw = if (android.os.Build.VERSION.SDK_INT >= 29) ci.isHardwareAccelerated else null
                val max = try { ci.getCapabilitiesForType(mime).maxSupportedInstances } catch (e: Exception) { null }
                DecoderEntry(ci.name, hw, max)
            }
    } catch (e: Exception) { null }

    override fun totalRamBytes(): Long? = try {
        val mi = android.app.ActivityManager.MemoryInfo()
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(mi)
        if (mi.totalMem > 0) mi.totalMem else null
    } catch (e: Exception) { null }
}

/** One answer line: a plain Arabic label and the raw value next to it. */
data class Answer(val label: String, val value: String)

object SummaryFacts {
    const val UNKNOWN = "غير معروف"

    fun answers(switcher: InputSwitcher, prefs: InputPrefs, probes: Probes): List<Answer> {
        val inv = switcher.inventory()
        val res = switcher.resolutions()
        val service = when (inv) {
            Inventory.NoService -> "لا (مفيش TvInputManager)"
            is Inventory.Present -> "نعم، ${inv.inputs.size} مدخل"
        }
        val ports = PortResolver.PORTS.joinToString("  ") { p ->
            when (val r = res[p]) { is Resolution.Found -> "HDMI $p = ${r.input.id.substringAfterLast('/')}"; else -> "HDMI $p = $UNKNOWN" }
        }
        val first = res.values.filterIsInstance<Resolution.Found>().firstOrNull()
        val handler = if (first == null) UNKNOWN else probes.passthroughHandler(first.input.id)?.let { "نعم: $it" } ?: "لا، مفيش تطبيق بيفتحه"
        val feat = probes.liveTvFeature()?.let { "live_tv = $it" } ?: UNKNOWN
        val tune = switcher.log.entries.flatMap { it.attempts }.lastOrNull { it.approach == ApproachId.TV_VIEW_TUNE && it.outcome != Outcome.SKIPPED }
        val tuneText = tune?.let { "${it.outcome}" } ?: "لسه ماجرّبتش"
        val app = prefs.inputsApp ?: "مفيش تطبيق متخزّن"
        val ram = probes.totalRamBytes()?.let { "${it / 1048576} ميجا" } ?: UNKNOWN
        return listOf(
            Answer("فيه خدمة مدخلات؟", service),
            Answer("أرقام المنافذ", ports),
            Answer("الأمر بيلاقي تطبيق يفتحه؟", handler),
            Answer("الجهاز بيدعم التلفزيون المباشر؟", feat),
            Answer("نتيجة آخر تجربة TvView.tune", tuneText),
            Answer("تطبيق المدخلات المتخزّن", app)
        ) + decoderRows(probes) + Answer("إجمالي الرام اللي الجهاز بيقوله", ram)
    }

    /** Hardware decoder facts for the two-stream question. A flag the platform will not give reads غير معروف, never a zero. */
    fun decoderRows(probes: Probes): List<Answer> = listOf("video/avc" to "avc", "video/hevc" to "hevc").flatMap { (mime, tag) ->
        val l = probes.videoDecoders(mime)
        val count = when {
            l == null -> UNKNOWN
            l.isEmpty() -> "مفيش مفكّك"
            else -> {
                val hw = l.filter { it.hardware == true }.size
                val unk = l.count { it.hardware == null }
                "الكل ${l.size}، عتاد $hw" + if (unk > 0) "، $unk غير معروف" else ""
            }
        }
        val max = when {
            l == null -> UNKNOWN
            l.isEmpty() -> "مفيش مفكّك"
            else -> l.filter { it.hardware != false }.joinToString("  ") { "${it.name.take(40)} = ${it.maxInstances?.toString() ?: UNKNOWN}" }.ifEmpty { "مفيش مفكّك عتاد" }
        }
        listOf(Answer("مفكّكات $tag", count), Answer("أقصى تشغيل متزامن $tag", max))
    }
}

/** The page to photograph: five answers in large type, no scrolling. */
class DiagnosticsSummary(
    context: Context,
    private val switcher: InputSwitcher,
    private val prefs: InputPrefs,
    private val probes: Probes,
    private val onDetails: () -> Unit,
    private val onClose: () -> Unit
) : LinearLayout(context) {
    val controls = ArrayList<View>()

    init {
        orientation = VERTICAL; layoutDirection = LAYOUT_DIRECTION_LTR
        setBackgroundColor(Palette.bgDeep); setPadding(48, 16, 48, 12)
        refresh()
    }

    fun refresh() {
        removeAllViews(); controls.clear()
        addView(TextView(context).apply {
            text = "صوّر الشاشة دي كلها وابعتها"; textSize = 26f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Palette.gold400)
            gravity = Gravity.CENTER; isFocusable = false
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8 })
        for (a in SummaryFacts.answers(switcher, prefs, probes)) addView(row(a), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = 4 })
        val bar = LinearLayout(context).apply { orientation = HORIZONTAL; layoutDirection = LAYOUT_DIRECTION_LTR }
        bar.addView(button("تفاصيل وتجربة", onDetails), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 12 })
        bar.addView(button("إغلاق", onClose), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = 10 })
        controls[0].requestFocus()
    }

    private fun row(a: Answer): View = LinearLayout(context).apply {
        orientation = HORIZONTAL; layoutDirection = LAYOUT_DIRECTION_LTR; setBackgroundColor(Palette.card); setPadding(20, 4, 20, 4)
        addView(TextView(context).apply {
            text = a.value; textSize = 17f; setTextColor(if (a.value.contains(SummaryFacts.UNKNOWN)) Palette.amber else Palette.textPrimary)
            maxLines = 2; gravity = Gravity.CENTER_VERTICAL or Gravity.START; textDirection = TEXT_DIRECTION_FIRST_STRONG
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(context).apply {
            text = a.label; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Palette.textSecondary)
            gravity = Gravity.CENTER_VERTICAL or Gravity.END; textDirection = TEXT_DIRECTION_RTL; maxLines = 1
        }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = 20 })
    }

    private fun button(label: String, h: () -> Unit) = TextView(context).apply {
        text = label; textSize = 18f; gravity = Gravity.CENTER; setTextColor(Palette.textPrimary); setBackgroundColor(Palette.cardStrong); setPadding(16, 8, 16, 8)
        isFocusable = true; isClickable = true
        setOnFocusChangeListener { v, f -> v.setBackgroundColor(if (f) Palette.focus else Palette.cardStrong); (v as TextView).setTextColor(if (f) Color.BLACK else Palette.textPrimary) }
        setOnClickListener { h() }
        controls.add(this)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP) onClose(); return true }
        return super.dispatchKeyEvent(e)
    }
}

/** What the gate opens: the photo page first, details one press away, Back from details returns to the photo page. */
class DiagnosticsHost(
    context: Context,
    private val switcher: InputSwitcher,
    private val prefs: InputPrefs,
    private val apps: AppLister,
    private val probes: Probes,
    private val onClose: () -> Unit
) : FrameLayout(context) {
    var showingDetails = false; private set
    var current: View? = null; private set

    init { showSummary() }

    fun showSummary() {
        showingDetails = false
        swap(DiagnosticsSummary(context, switcher, prefs, probes, { showDetails() }, onClose))
    }

    fun showDetails() {
        showingDetails = true
        swap(DiagnosticsScreen(context, switcher, prefs, apps) { showSummary() })
    }

    private fun swap(v: View) { removeAllViews(); current = v; addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }
}
