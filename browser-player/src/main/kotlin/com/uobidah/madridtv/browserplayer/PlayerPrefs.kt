package com.uobidah.madridtv.browserplayer

import android.content.Context

/** Remembers the chosen display size and split for the next session. */
class PlayerPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    var aspect: AspectMode
        get() = runCatching { AspectMode.valueOf(prefs.getString(KEY_ASPECT, null) ?: "") }.getOrDefault(AspectMode.FIT)
        set(v) = prefs.edit().putString(KEY_ASPECT, v.name).apply()

    var split: SplitMode
        get() = runCatching { SplitMode.valueOf(prefs.getString(KEY_SPLIT, null) ?: "") }.getOrDefault(SplitMode.FULL)
        set(v) = prefs.edit().putString(KEY_SPLIT, v.name).apply()

    private companion object {
        const val NAME = "madridtv_browserplayer"
        const val KEY_ASPECT = "aspect"
        const val KEY_SPLIT = "split"
    }
}
