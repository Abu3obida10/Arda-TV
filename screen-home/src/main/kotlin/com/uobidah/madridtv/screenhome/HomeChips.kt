package com.uobidah.madridtv.screenhome

import android.content.Context
import android.view.View
import android.widget.FrameLayout

/**
 * The one way a top-bar chip is built, for every bar that draws one.
 *
 * A chip is one focus stop: the frame takes the D-pad and the press, and whatever sits inside it stays inert. That rule
 * lived in two files and had drifted - the settings chip was built three different ways depending on which path ran, and
 * the menu chip put its name on the stop itself - so the two bars disagreed about what a chip is, and a press could be
 * swallowed by a child. There is now one builder, and both bars call it.
 */
internal object HomeChips {
    /**
     * Wraps [inner] in a chip. [name] is the description a test and a screen reader look for: it goes on the inner view,
     * which stays inert, so the name never lands on the focus stop itself.
     *
     * [filled] is false for the tiles inside the bar's container, which carry the container's fill rather than their own.
     */
    fun build(
        c: Context,
        h: Float,
        skin: HomeSkin,
        name: String?,
        inner: View,
        filled: Boolean = true,
        radius: Float = h / 2f,
        action: (() -> Unit)? = null
    ): View {
        if (name != null) inner.contentDescription = name
        inner.isFocusable = false
        inner.isClickable = false
        val f = FrameLayout(c)
        if (filled) f.background = HV.round(HV.withAlpha(skin.ink, 0.10f), radius, c, HV.withAlpha(skin.cardStroke, 0.5f))
        f.addView(inner, FrameLayout.LayoutParams(-1, -1))
        HV.focusable(f, skin, radius)
        if (action != null) f.setOnClickListener { action() }
        return f
    }
}
