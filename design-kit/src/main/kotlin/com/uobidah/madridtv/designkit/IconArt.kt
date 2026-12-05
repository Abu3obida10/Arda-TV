package com.uobidah.madridtv.designkit

import android.content.Context
import android.graphics.drawable.Drawable

/** Loads a kit icon as a tinted vector drawable at a token size. */
object IconArt {
    fun drawable(c: Context, icon: Icons.Icon, tint: Int = Palette.textPrimary, sizeDp: Float = IconSize.LG): Drawable? {
        val id = c.resources.getIdentifier(icon.resName, "drawable", c.packageName)
        if (id == 0) return null
        val d = c.getDrawable(id)?.mutate() ?: return null
        d.setTint(tint)
        val px = c.dp(sizeDp)
        d.setBounds(0, 0, px, px)
        return d
    }
}
