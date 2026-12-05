package com.uobidah.madridtv.browserplayer

import android.content.Context

/** Remembers the chosen display size, aspect and split for the next session. */
class PlayerPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    var aspect: AspectMode
        get() = runCatching { AspectMode.valueOf(prefs.getString(KEY_ASPECT, null) ?: "") }.getOrDefault(AspectMode.FILL)
        set(v) = prefs.edit().putString(KEY_ASPECT, v.name).apply()

    var split: SplitMode
        get() = runCatching { SplitMode.valueOf(prefs.getString(KEY_SPLIT, null) ?: "") }.getOrDefault(SplitMode.FULL)
        set(v) = prefs.edit().putString(KEY_SPLIT, v.name).apply()

    /** The player always opens full screen; a smaller size is a choice he made last time, not the default. */
    var display: PlayerDisplay
        get() = runCatching { PlayerDisplay.valueOf(prefs.getString(KEY_DISPLAY, null) ?: "") }.getOrDefault(PlayerDisplay.FULL)
        set(v) = prefs.edit().putString(KEY_DISPLAY, v.name).apply()

    private companion object {
        const val NAME = "madridtv_browserplayer"
        const val KEY_ASPECT = "aspect"
        const val KEY_SPLIT = "split"
        const val KEY_DISPLAY = "display"
    }
}
