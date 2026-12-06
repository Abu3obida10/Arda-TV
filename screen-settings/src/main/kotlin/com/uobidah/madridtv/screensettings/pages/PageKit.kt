package com.uobidah.madridtv.screensettings.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.uobidah.madridtv.designkit.ArdaText
import com.uobidah.madridtv.designkit.FocusFrame
import com.uobidah.madridtv.designkit.IconArt
import com.uobidah.madridtv.designkit.Icons
import com.uobidah.madridtv.designkit.Radius
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.screensettings.Backdrop
import com.uobidah.madridtv.screensettings.Scheme
import com.uobidah.madridtv.screensettings.Schemes

/** The one word that stands in for a value the host does not have. */
internal const val ABSENT = "غير متاح"

internal fun Context.px(dp: Float): Int = (dp * resources.displayMetrics.density).toInt()

/**
 * Text at an explicit size. The kit floor is 16sp; these data pages are allowed down to 12sp for minutes and timestamps,
 * so the floor is lowered first and then the size is set. Nothing anywhere goes under 12sp.
 */
internal fun textOf(ctx: Context, s: String, sp: Float, color: Int, bold: Boolean = false, lines: Int = 8): TextView {
    val size = sp.coerceAtLeast(12f)
    val v = Txt.make(ctx, s, size.coerceAtLeast(Type.MIN), color, bold, maxLines = lines)
    (v as ArdaText).floor = size
    v.size(size)
    Txt.fit(v, size)
    return v
}

internal fun iconOf(ctx: Context, i: Icons.Icon, tint: Int, sizeDp: Float = 24f): ImageView = ImageView(ctx).apply {
    setImageDrawable(IconArt.drawable(ctx, i, tint))
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    layoutParams = LinearLayout.LayoutParams(ctx.px(sizeDp), ctx.px(sizeDp))
}

internal fun frameOf(ctx: Context, scheme: Scheme, inner: View, corner: Float = Radius.CARD_S): FocusFrame = FocusFrame(ctx).apply {
    cornerDp = corner
    ringColor = scheme.accent
    glowColor = scheme.accent
    separationColor = scheme.bg
    addView(inner, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
}

internal fun cardBg(ctx: Context, scheme: Scheme, radius: Float = Radius.CARD_S): StateListDrawable {
    val rest = GradientDrawable().apply { setColor(scheme.card); cornerRadius = ctx.px(radius).toFloat() }
    val hot = GradientDrawable().apply {
        setColor(scheme.cardStrong)
        cornerRadius = ctx.px(radius).toFloat()
        setStroke(ctx.px(2f), scheme.accent)
    }
    return StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), hot)
        addState(intArrayOf(android.R.attr.state_pressed), hot)
        addState(intArrayOf(), rest)
    }
}

internal fun hairline(ctx: Context, scheme: Scheme, startPad: Int = 0): View = View(ctx).apply {
    setBackgroundColor(scheme.line)
    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1.coerceAtLeast(ctx.px(1f))).apply {
        marginStart = startPad
        marginEnd = startPad
    }
}

/** A focusable row: 48dp tall at minimum, one description, one click handler. */
internal fun rowOf(ctx: Context, scheme: Scheme, desc: String, onClick: () -> Unit, build: (LinearLayout) -> Unit): FrameLayout {
    val row = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isClickable = true
        minimumHeight = ctx.px(48f)
        setPadding(ctx.px(16f), ctx.px(5f), ctx.px(16f), ctx.px(5f))
        contentDescription = desc
        background = cardBg(ctx, scheme)
        setOnClickListener { onClick() }
    }
    build(row)
    return frameOf(ctx, scheme, row)
}

/** A counted noun after «قبل»: singular, the dual, the 3..10 plural, then the singular again from 11 up. */
private fun agoAr(n: Int, one: String, two: String, few: String): String = when {
    n <= 1 -> one
    n == 2 -> two
    n in 3..10 -> "$n $few"
    else -> "$n $one"
}

internal fun ageAr(now: Long, then: Long?): String {
    if (then == null) return ABSENT
    val s = (now - then) / 1000
    return when {
        s < 60 -> "قبل لحظات"
        s < 3600 -> "قبل " + agoAr((s / 60).toInt(), "دقيقة", "دقيقتين", "دقائق")
        s < 86400 -> "قبل " + agoAr((s / 3600).toInt(), "ساعة", "ساعتين", "ساعات")
        else -> "قبل " + agoAr((s / 86400).toInt(), "يوم", "يومين", "أيام")
    }
}

internal fun clockAr(ms: Long): String =
    java.text.SimpleDateFormat("d/M HH:mm", java.util.Locale.US).format(java.util.Date(ms))

internal fun countAr(v: Int?): String = v?.toString() ?: ABSENT

internal fun copyToClipboard(ctx: Context, label: String, value: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
}
