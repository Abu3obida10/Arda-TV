package com.uobidah.madridtv.tvinput

import android.content.Context
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette

/**
 * The entry point for a menu row "مدخل الشاشة". The host asks [visible] and draws the row only when it is true, so the row
 * is never dead. Pressing the row calls [screen] and shows the returned view full screen; its Back closes it.
 */
object HdmiEntry {
    const val TITLE = "مدخل الشاشة"

    /** False when nothing could switch (no input service, no resolved port, no saved inputs app): do not draw the row. */
    fun visible(switcher: InputSwitcher): Boolean = PortResolver.PORTS.any { switcher.canSwitch(it) }

    fun screen(ctx: Context, switcher: InputSwitcher, onClose: () -> Unit): View = EntryScreen(ctx, switcher, onClose)

    private class EntryScreen(ctx: Context, switcher: InputSwitcher, private val onClose: () -> Unit) : LinearLayout(ctx) {
        init {
            orientation = VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Palette.bgDeep)
            addView(TextView(ctx).apply { text = TITLE; textSize = 24f; setTextColor(Palette.gold400); gravity = Gravity.CENTER; isFocusable = false })
            val chips = HdmiChips(ctx, switcher, true)
            addView(chips, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = 32 })
            chips.chips.values.firstOrNull()?.requestFocus()
        }
        override fun dispatchKeyEvent(e: KeyEvent): Boolean {
            if (e.keyCode == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP) onClose(); return true }
            return super.dispatchKeyEvent(e)
        }
    }
}
