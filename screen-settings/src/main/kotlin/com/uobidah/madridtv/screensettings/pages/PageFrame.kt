package com.uobidah.madridtv.screensettings.pages

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.screensettings.Backdrop
import com.uobidah.madridtv.screensettings.Scheme
import com.uobidah.madridtv.screensettings.Schemes

/** Backdrop, header and the scrolling body every page in this package sits in. Same shell as the settings screen. */
internal class PageFrame(context: Context, titleAr: String, subtitleAr: String) : FrameLayout(context) {
    val scheme: Scheme = Schemes.of("royal")
    val body: LinearLayout

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        val backdrop = Backdrop(context)
        backdrop.scheme = scheme
        addView(backdrop, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.addView(header(titleAr, subtitleAr), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        column.addView(View(context).apply { setBackgroundColor(scheme.accent and 0x00FFFFFF or 0x66000000) },
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 1.coerceAtLeast(context.px(1f))))
        body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.px(24f), context.px(12f), context.px(24f), context.px(16f))
        }
        column.addView(ScrollView(context).apply { isFillViewport = true; addView(body) },
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun header(title: String, sub: String): View {
        val pad = context.px(40f)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, context.px(12f), pad, context.px(12f))
        }
        val titles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(textOf(context, title, 34f, scheme.accent, bold = true, lines = 2))
        titles.addView(textOf(context, sub, 18f, scheme.muted, lines = 2))
        row.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val brand = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_LTR
        }
        brand.addView(Txt.display(context, "Madrid TV", 26f, scheme.accent, maxLines = 1).also {
            it.letterSpacing = 0f
            it.setPadding(context.px(6f), context.px(2f), context.px(6f), context.px(2f))
            it.layoutDirection = LAYOUT_DIRECTION_LTR
            it.textDirection = TEXT_DIRECTION_LTR
        })
        brand.addView(textOf(context, "ULTIMATE LAUNCHER", 14f, scheme.muted, lines = 1).also {
            it.letterSpacing = 0.12f
            it.layoutDirection = LAYOUT_DIRECTION_LTR
            it.textDirection = TEXT_DIRECTION_LTR
        })
        row.addView(brand, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return row
    }
}
