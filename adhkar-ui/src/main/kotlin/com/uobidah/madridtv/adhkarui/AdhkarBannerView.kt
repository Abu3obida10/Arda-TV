package com.uobidah.madridtv.adhkarui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type

/**
 * The on-screen reminder: a one-row bar with a title and a body that wraps rather than clips (up to three lines,
 * never ellipsized), 16 sp or larger. Silent: it makes no sound. OK/ENTER on it opens the adhkar screen; BACK is handled by
 * the host through [AdhkarController.back], which dismisses it. It is GONE until there is something to say, so it
 * costs no layout when idle.
 */
class AdhkarBannerView(context: Context) : FrameLayout(context) {
    val title: TextView = Txt.display(context, "", sp = Type.TITLE, color = Palette.accent200, maxLines = 2)
    val body: TextView = Txt.make(context, "", sp = Type.BODY, color = Palette.textPrimary, maxLines = 3)
    val hint: TextView = Txt.make(context, "موافق للفتح  ·  رجوع للإخفاء", sp = Type.CAPTION, color = Palette.accent300, maxLines = 2)
    /** Set by the controller: the one action pressing the card does. */
    var onPress: (() -> Unit)? = null

    init {
        visibility = View.GONE
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        isFocusable = true
        isClickable = true
        // One row across the bottom, over the ayah and ticker strips (text only, no focus stop), so no dock tile or match
        // card is covered. RTL: the title sits at the right edge, the hint at the left. The body takes the slack and wraps.
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad * 2, pad, pad * 2, pad)
            val gap = (20 * resources.displayMetrics.density).toInt()
            addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = gap })
            addView(body, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = gap })
            addView(hint, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        addView(col, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        background = GradientDrawable().apply {
            cornerRadius = 16 * resources.displayMetrics.density
            setColor(Palette.cardStrong)
            setStroke((2 * resources.displayMetrics.density).toInt(), Palette.accent400)
        }
        setOnClickListener { onPress?.invoke() }
    }

    fun show(titleAr: String, bodyAr: String) {
        title.text = titleAr
        body.text = bodyAr
        visibility = View.VISIBLE
        requestFocus()
    }

    fun hide() { visibility = View.GONE }

    val showing: Boolean get() = visibility == View.VISIBLE

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) { onPress?.invoke(); return true }
        return super.onKeyUp(keyCode, event)
    }

    /** Bottom, full width inside the home's own side margins, so wrapping is real and nothing interactive is under it. */
    fun params(): LayoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
        val d = resources.displayMetrics.density
        gravity = Gravity.BOTTOM
        marginStart = (30 * d).toInt(); marginEnd = (30 * d).toInt(); bottomMargin = (12 * d).toInt()
    }
}
