package com.uobidah.madridtv.designkit

import android.content.Context
import android.graphics.drawable.GradientDrawable

/** Turns a gradient token into the rounded, hairlined background a card actually draws. */
object CardArt {
    private fun orientation(angle: Int): GradientDrawable.Orientation = when (angle) {
        0 -> GradientDrawable.Orientation.LEFT_RIGHT
        45 -> GradientDrawable.Orientation.TL_BR
        90 -> GradientDrawable.Orientation.TOP_BOTTOM
        135 -> GradientDrawable.Orientation.TR_BL
        180 -> GradientDrawable.Orientation.RIGHT_LEFT
        225 -> GradientDrawable.Orientation.BR_TL
        270 -> GradientDrawable.Orientation.BOTTOM_TOP
        else -> GradientDrawable.Orientation.BL_TR
    }

    /**
     * A rounded gradient card. cornerDp of Radius.PILL gives a capsule whatever the height is.
     * strokeColor of 0 draws no hairline.
     */
    fun fill(
        c: Context,
        g: Gradient,
        cornerDp: Float = Radius.CARD,
        strokeColor: Int = Palette.stroke,
        strokeDp: Float = 1f
    ): GradientDrawable = GradientDrawable(orientation(g.angleDeg), g.colors()).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = if (cornerDp >= Radius.PILL) c.dp(1000f).toFloat() else c.dp(cornerDp).toFloat()
        gradientType = GradientDrawable.LINEAR_GRADIENT
        if (strokeColor != 0) setStroke(c.dp(strokeDp).coerceAtLeast(1), strokeColor)
    }

    /** A capsule: radius is always half the height, so a pill never gets square corners. */
    fun capsule(c: Context, g: Gradient, heightDp: Float, strokeColor: Int = Palette.stroke): GradientDrawable =
        GradientDrawable(orientation(g.angleDeg), g.colors()).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = c.dp(heightDp / 2f).toFloat()
            if (strokeColor != 0) setStroke(c.dp(1f).coerceAtLeast(1), strokeColor)
        }

    /** Solid rounded background, for chips and badges that sit on a gradient. */
    fun solid(c: Context, color: Int, cornerDp: Float = Radius.CHIP, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = if (cornerDp >= Radius.PILL) c.dp(1000f).toFloat() else c.dp(cornerDp).toFloat()
            if (strokeColor != 0) setStroke(c.dp(1f).coerceAtLeast(1), strokeColor)
        }
}
