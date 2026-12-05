package com.uobidah.madridtv.tvinput

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette

/**
 * The HDMI 1 / HDMI 2 buttons for the top bar. A button is added only when [InputSwitcher.canSwitch] says something is
 * behind it, and each one has exactly one handler: switch to its own port. With no TV input service, no button is drawn
 * and [notice] says so. The host places the view; the module owns what is in it.
 */
class HdmiChips(context: Context, private val switcher: InputSwitcher, private val roomy: Boolean = true, private val onReport: (SwitchReport) -> Unit = {}) : LinearLayout(context) {
    val chips = LinkedHashMap<Int, TextView>()
    private val noService = TextView(context).apply {
        text = Strings.NO_SERVICE; textSize = 13f; setTextColor(Palette.textSecondary); visibility = View.GONE; isFocusable = false
    }
    private val status = TextView(context).apply { textSize = 12f; setTextColor(Palette.textSecondary); visibility = View.GONE; isFocusable = false }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR // ports read 1, 2 left to right; the host decides where the group sits
        refresh()
    }

    /** True when the notice that the device has no TV input service is showing. */
    val notice: Boolean get() = noService.visibility == View.VISIBLE
    val statusText: String get() = status.text.toString()

    /** Re-reads the inventory and rebuilds the buttons. */
    fun refresh() {
        removeAllViews(); chips.clear()
        val none = switcher.resolutions().values.all { (it as? Resolution.Unresolved)?.reason == "no TV input service" }
        for (p in PortResolver.PORTS) if (switcher.canSwitch(p)) {
            val c = chip(p); chips[p] = c; addView(c, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = 12 })
        }
        noService.visibility = if (none) View.VISIBLE else View.GONE
        if (none) addView(noService)
        addView(status)
    }

    private fun chip(port: Int) = TextView(context).apply {
        tag = port; text = "HDMI $port"; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Palette.textPrimary)
        setBackgroundColor(Palette.card); setPadding(28, 12, 28, 12); gravity = Gravity.CENTER
        isFocusable = true; isClickable = true
        setOnFocusChangeListener { v, f -> v.setBackgroundColor(if (f) Palette.focus else Palette.card); (v as TextView).setTextColor(if (f) Color.BLACK else Palette.textPrimary) }
        setOnClickListener { switcher.switchTo(port) { r -> show(r); onReport(r) } }
    }

    private fun show(r: SwitchReport) {
        status.text = Strings.forReport(r, roomy, switcher.hasInputsApp)
        status.visibility = View.VISIBLE
    }

    companion object { const val NO_SERVICE_AR = Strings.NO_SERVICE }
}
