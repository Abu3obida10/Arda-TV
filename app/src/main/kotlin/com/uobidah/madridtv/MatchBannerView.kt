package com.uobidah.madridtv

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type

/**
 * The match start/end alert, in the same one-row shape as the adhkar bar: title at the right edge («بدأت» or «انتهت»),
 * the match in the middle, a hint at the left. Text wraps (up to three lines for the body) and is never ellipsized, 16 sp
 * or larger through the design kit's own sizes. It takes no focus and has no press: BACK dismisses it. GONE when idle.
 */
class MatchBannerView(context: Context) : FrameLayout(context) {
    val title: TextView = Txt.display(context, "", sp = Type.TITLE, color = Palette.accent200, maxLines = 2)
    val body: TextView = Txt.make(context, "", sp = Type.BODY, color = Palette.textPrimary, maxLines = 3)
    val hint: TextView = Txt.make(context, "رجوع للإخفاء", sp = Type.CAPTION, color = Palette.accent300, maxLines = 2)

    init {
        visibility = View.GONE
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        isFocusable = false
        isClickable = false
        val d = resources.displayMetrics.density
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            val pad = (16 * d).toInt()
            setPadding(pad * 2, pad, pad * 2, pad)
            val gap = (20 * d).toInt()
            addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = gap })
            addView(body, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = gap })
            addView(hint, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        background = GradientDrawable().apply {
            cornerRadius = 16 * d
            setColor(Palette.cardStrong)
            setStroke((2 * d).toInt(), Palette.accent400)
        }
    }

    fun show(titleAr: String, bodyAr: String) { title.text = titleAr; body.text = bodyAr; visibility = View.VISIBLE }
    fun hide() { visibility = View.GONE }
    val showing: Boolean get() = visibility == View.VISIBLE
}
