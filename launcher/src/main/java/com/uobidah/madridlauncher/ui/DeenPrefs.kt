package com.uobidah.madridlauncher.ui

import android.content.Context
import com.uobidah.madridlauncher.feature.deen.ui.DeenFonts
import com.uobidah.madridlauncher.feature.deen.ui.DeenReaderPreferences
import com.uobidah.madridlauncher.feature.deen.ui.DeenThemeMode

/**
 * The deen reader's font, theme and page-number choice, kept across launches.
 *
 * The section ships an in-memory implementation; this is the app-lane one the
 * section's README asks for, so the reader opens in the theme he left it in.
 */
class DeenPrefs(context: Context) : DeenReaderPreferences {

    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun fontId(): String = prefs.getString(KEY_FONT, null) ?: DeenFonts.DEFAULT_ID

    override fun setFontId(fontId: String) {
        prefs.edit().putString(KEY_FONT, fontId).apply()
    }

    override fun themeMode(): DeenThemeMode =
        if (prefs.getString(KEY_MODE, null) == DeenThemeMode.NIGHT.name) {
            DeenThemeMode.NIGHT
        } else {
            DeenThemeMode.PAPER
        }

    override fun setThemeMode(mode: DeenThemeMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    override fun showPageNumber(): Boolean = prefs.getBoolean(KEY_PAGE_NUMBER, false)

    override fun setShowPageNumber(show: Boolean) {
        prefs.edit().putBoolean(KEY_PAGE_NUMBER, show).apply()
    }

    private companion object {
        const val FILE = "deen-reader"
        const val KEY_FONT = "font_id"
        const val KEY_MODE = "theme_mode"
        const val KEY_PAGE_NUMBER = "show_page_number"
    }
}
