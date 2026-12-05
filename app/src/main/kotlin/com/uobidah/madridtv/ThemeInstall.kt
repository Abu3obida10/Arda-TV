package com.uobidah.madridtv

import com.uobidah.madridtv.designkit.Themes

/**
 * Installs the active theme before any view is built. The approved design is the royal theme, so the whole app reads
 * one palette: a screen asks the kit for a slot and never carries a colour of its own.
 */
object ThemeInstall {
    fun install() {
        Themes.current = Themes.ROYAL
    }
}
