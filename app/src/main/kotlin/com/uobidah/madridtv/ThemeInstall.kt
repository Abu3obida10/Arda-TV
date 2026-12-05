package com.uobidah.madridtv

import com.uobidah.madridtv.designkit.Themes
import com.uobidah.madridtv.screensettings.Schemes

/**
 * Installs the active theme before any view is built.
 *
 * Royal is what a fresh install starts on, but the look is his to pick: the settings row stores one of six ids, and every
 * screen asks the kit for a slot and never carries a colour of its own, so installing the stored theme here is the whole
 * of what makes that choice real outside the settings screen. An id nobody offers installs royal, never something unseen.
 */
object ThemeInstall {
    fun install(schemeId: String? = null) {
        Themes.current = Schemes.of(schemeId.orEmpty()).theme
    }
}
