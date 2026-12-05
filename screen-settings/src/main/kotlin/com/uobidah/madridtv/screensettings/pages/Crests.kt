package com.uobidah.madridtv.screensettings.pages

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.uobidah.madridtv.screensettings.Scheme

/** A crest or player photo, or the initials in a circle when the host has no bitmap. Never an empty hole. */
internal fun crest(ctx: Context, bmp: Bitmap?, nameAr: String, sizeDp: Float, scheme: Scheme): FrameLayout {
    val box = FrameLayout(ctx).apply { layoutParams = FrameLayout.LayoutParams(ctx.px(sizeDp), ctx.px(sizeDp)) }
    val round = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(scheme.cardStrong)
        setStroke(ctx.px(1f), scheme.line)
    }
    if (bmp != null) {
        box.addView(ImageView(ctx).apply {
            setImageDrawable(BitmapDrawable(ctx.resources, bmp))
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = round
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    } else {
        val initials = nameAr.trim().split(" ").firstOrNull { it.isNotEmpty() }?.take(1) ?: ""
        box.addView(TextView(ctx).apply {
            text = initials.ifEmpty { "?" }
            setTextColor(scheme.muted)
            textSize = 12f
            gravity = Gravity.CENTER
            background = round
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }
    return box
}

internal val NO_TINT = Color.TRANSPARENT
