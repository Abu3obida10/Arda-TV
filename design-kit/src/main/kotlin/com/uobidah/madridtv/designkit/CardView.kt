package com.uobidah.madridtv.designkit

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.widget.FrameLayout

/**
 * A rounded card: a gradient fill from a token, a 1dp hairline, RTL. Focusable when it takes D-pad
 * input; wrap it in a FocusFrame for the ring. [art] swaps the fill to a shape and gradient token;
 * the plain constructor keeps the neutral card look for scaffolding.
 */
class CardView(context: Context, strong: Boolean = false, focusableCard: Boolean = false) : FrameLayout(context) {
    var shape: CardShape? = null
        private set

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        background = GradientDrawable().apply {
            cornerRadius = context.dp(Radius.CARD).toFloat()
            setColor(if (strong) Palette.cardStrong else Palette.card)
            setStroke(context.dp(1f), Palette.stroke)
        }
        isFocusable = focusableCard
        isFocusableInTouchMode = false
        val p = context.dp(Space.L)
        setPadding(p, p, p, p)
    }

    /** Draw the card with a shape and a gradient token. Focused cards should pass Gradients.cardFocused. */
    fun art(shape: CardShape, gradient: Gradient, strokeColor: Int = Palette.stroke) {
        this.shape = shape
        background = if (shape == CardShape.PILL) {
            CardArt.capsule(context, gradient, heightDp = 44f, strokeColor = strokeColor)
        } else {
            CardArt.fill(context, gradient, shape.radiusDp, strokeColor)
        }
    }

    /** Draw the card with the active theme's corner language: rounded, or chamfered in the navy theme. */
    fun themeArt(shape: CardShape, gradient: Gradient, strokeColor: Int = Palette.stroke) {
        this.shape = shape
        background = ThemeArtwork.surface(context, gradient, shape.radiusDp, strokeColor)
    }

    /** The card while it holds D-pad focus. */
    fun artFocused() {
        val s = shape ?: CardShape.MATCH
        art(s, Gradients.cardFocused, Palette.gold600)
    }

    /** Back to rest. */
    fun artRest(strong: Boolean = false) {
        val s = shape ?: CardShape.MATCH
        art(s, if (strong) Gradients.cardStrong else Gradients.card)
    }
}
