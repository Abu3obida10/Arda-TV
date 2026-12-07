package com.uobidah.madridlauncher.ui.theme

import android.content.Context

/** Remembers the chosen palette across launches. */
object ThemeStore {

    private const val FILE = "arda-theme"
    private const val KEY = "palette_id"

    fun current(context: Context): Palette {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return Palettes.byId(prefs.getString(KEY, null))
    }

    fun save(context: Context, palette: Palette) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, palette.id)
            .apply()
    }
}
