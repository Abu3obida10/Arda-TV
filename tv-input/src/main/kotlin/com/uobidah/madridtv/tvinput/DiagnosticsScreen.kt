package com.uobidah.madridtv.tvinput

import android.content.Context
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette

/**
 * Hidden diagnostics: every TV input the device reports, how each port resolved, every approach's last result, and
 * buttons to run each approach alone. One screenshot of this settles what the owner's TV allows. Left column: controls.
 * Right column: facts. Every focusable row has a handler; the facts are plain text with no focus stop.
 */
class DiagnosticsScreen(
    context: Context,
    private val switcher: InputSwitcher,
    private val prefs: InputPrefs,
    private val apps: AppLister,
    private val onClose: () -> Unit
) : LinearLayout(context) {

    private val left = LinearLayout(context).apply { orientation = VERTICAL }
    private val right = LinearLayout(context).apply { orientation = VERTICAL }
    private var focusIndex = 0

    init {
        orientation = HORIZONTAL
        layoutDirection = LAYOUT_DIRECTION_LTR // technical screen: ids and logs read left to right
        setBackgroundColor(Palette.bgDeep)
        setPadding(40, 28, 40, 20)
        addView(left, LayoutParams(0, LayoutParams.MATCH_PARENT, 0.42f))
        addView(right, LayoutParams(0, LayoutParams.MATCH_PARENT, 0.58f).apply { marginStart = 28 })
        refresh()
    }

    /** Every control drawn, in focus order. Tests press each one. */
    val controls: List<View> get() = collect(left)

    private fun collect(g: LinearLayout): List<View> = (0 until g.childCount).map { g.getChildAt(it) }.filter { it.isFocusable }

    fun refresh() {
        focusIndex = controls.indexOfFirst { it.hasFocus() }.coerceAtLeast(0)
        left.removeAllViews(); right.removeAllViews()
        text(left, "TV input diagnostics", 20f, Palette.gold400, true)
        text(left, "Hidden screen. Back closes it.", 11f, Palette.textMuted)
        for (p in PortResolver.PORTS) {
            text(left, "Try HDMI $p", 13f, Palette.textSecondary, true)
            for (a in ApproachId.values()) button(left, "  ${a.title}") { switcher.tryOne(p, a) { refresh() } }
        }
        text(left, "Try first when a button is pressed", 13f, Palette.textSecondary, true)
        for (a in ApproachId.values()) button(left, (if (prefs.preferred == a) "● " else "○ ") + a.title) { prefs.preferred = a; refresh() }
        val cands = apps.candidates().take(3)
        text(left, "TV inputs app: ${prefs.inputsApp ?: "none saved"}", 13f, Palette.textSecondary, true)
        if (cands.isEmpty()) text(left, "No launchable app mentions input, source or HDMI.", 11f, Palette.textMuted)
        for (c in cands) button(left, "Use ${c.label} (${c.pkg})") { prefs.inputsApp = c.pkg; refresh() }
        button(left, "Close") { onClose() }

        facts()
        val cs = controls
        if (cs.isNotEmpty()) cs[focusIndex.coerceAtMost(cs.size - 1)].requestFocus()
    }

    private fun facts() {
        val inv = switcher.resolutions()
        val invSrc = switcher.inventory()
        text(right, "Resolution", 13f, Palette.textSecondary, true)
        for (p in PortResolver.PORTS) text(right, when (val r = inv[p]) {
            is Resolution.Found -> "HDMI $p -> ${r.input.id} (${r.by})"
            is Resolution.Unresolved -> "HDMI $p unresolved: ${r.reason}"
            null -> "HDMI $p -"
        }, 11f, Palette.textPrimary)
        text(right, "Inputs reported", 13f, Palette.textSecondary, true)
        when (invSrc) {
            Inventory.NoService -> text(right, "No TV input service on this device.", 11f, Palette.error)
            is Inventory.Present -> {
                if (invSrc.inputs.isEmpty()) text(right, "The service reports zero inputs.", 11f, Palette.error)
                invSrc.inputs.take(9).forEach {
                    text(right, "${it.id}", 10f, Palette.textPrimary)
                    text(right, "   type ${it.type}  \"${it.label}\"  port ${it.portId ?: "?"} (${it.portSource})  ${it.state}" +
                        (if (it.passthrough) "  passthrough" else "") + (it.parentId?.let { p -> "  parent $p" } ?: ""), 10f, Palette.textMuted)
                }
                if (invSrc.inputs.size > 9) text(right, "+ ${invSrc.inputs.size - 9} more not shown", 10f, Palette.textMuted)
            }
        }
        text(right, "Attempts (newest last)", 13f, Palette.textSecondary, true)
        val rows = switcher.log.entries.flatMap { r -> r.attempts.map { "HDMI ${r.port}  ${it.approach.title}: ${it.outcome}  ${it.detail}" } }
        if (rows.isEmpty()) text(right, "Nothing tried yet.", 11f, Palette.textMuted)
        rows.takeLast(7).forEach { text(right, it, 10f, if (it.contains(Outcome.FAILED.name)) Palette.error else Palette.textPrimary) }
        text(right, "SWITCHED = the TV said video is showing. LAUNCHED = no error, screen change unreported. OPENED_PICKER = inputs app opened, port not chosen.", 9f, Palette.textMuted)
    }


    private fun text(g: LinearLayout, s: String, sp: Float, color: Int, bold: Boolean = false) {
        g.addView(TextView(context).apply {
            text = s; textSize = sp; setTextColor(color); isFocusable = false
            if (bold) typeface = Typeface.DEFAULT_BOLD
            maxLines = 2; setPadding(0, if (bold) 8 else 1, 0, 1)
        })
    }

    private fun button(g: LinearLayout, label: String, handler: () -> Unit) {
        g.addView(TextView(context).apply {
            text = label; textSize = 12f; setTextColor(Palette.textPrimary); setBackgroundColor(Palette.card)
            setPadding(16, 6, 16, 6); maxLines = 1
            isFocusable = true; isClickable = true
            setOnFocusChangeListener { v, f -> v.setBackgroundColor(if (f) Palette.focus else Palette.card); (v as TextView).setTextColor(if (f) android.graphics.Color.BLACK else Palette.textPrimary) }
            setOnClickListener { handler() }
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = 3 })
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP) onClose(); return true }
        return super.dispatchKeyEvent(e)
    }
}
