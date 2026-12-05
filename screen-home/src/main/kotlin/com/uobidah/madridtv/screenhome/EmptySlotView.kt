package com.uobidah.madridtv.screenhome

import android.content.Context
import android.widget.FrameLayout

/**
 * A column with no match in it. It is not a card: it is the held place of a club that is not configured, and it says so.
 *
 * The home always lays out three columns, so with two clubs there is a third slot. A card-sized frame with nothing in it
 * reads as a card that failed to load, which is worse than showing nothing, so this draws a deliberate invitation - a
 * dimmed surface, a small plus and one quiet line - in the same shape as the cards beside it. It is kept out of the
 * home's card list, so counting the cards on this home counts the matches.
 *
 * It takes focus only when it has something to do: a focusable that does nothing is a dead control, and the D-pad should
 * pass over an invitation rather than stop on one that cannot be pressed.
 */
internal class EmptySlotView(context: Context) : FrameLayout(context) {

    fun bind(skin: HomeSkin, w: Float, h: Float, onPress: (() -> Unit)?) {
        removeAllViews()
        background = HV.round(HV.withAlpha(skin.ink, 0.035f), 18f, context)
        contentDescription = HomeText.ADD_TEAM
        val dens = context.resources.displayMetrics.density
        val plus = HV.text(context, "+", 26f, HV.withAlpha(skin.accentSoft, 0.7f), bold = true)
        val label = HV.text(context, HomeText.ADD_TEAM, 16f, HV.withAlpha(skin.inkSoft, 0.75f))
        val labelW = (w - 2 * PAD).coerceAtLeast(40f)
        val labelH = HV.heightAt(label, (labelW * dens).toInt()) / dens
        val plusH = HV.heightAt(plus, (80f * dens).toInt()) / dens
        val gap = 8f
        val top = ((h - (plusH + gap + labelH)) / 2f).coerceAtLeast(0f)
        HV.put(this, plus, (w - 80f) / 2f, top, 80f, plusH)
        HV.put(this, label, PAD, top + plusH + gap, labelW, labelH)
        if (onPress != null) {
            HV.focusable(this, skin, 18f)
            setOnClickListener { onPress() }
        } else {
            isFocusable = false
            isClickable = false
        }
    }

    private companion object {
        const val PAD = 14f
    }
}
