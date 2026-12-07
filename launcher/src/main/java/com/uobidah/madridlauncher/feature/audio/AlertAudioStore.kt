package com.uobidah.madridlauncher.feature.audio

import android.content.Context

/**
 * Where the settings live between runs: one preference file, written whole.
 *
 * The settings object is small, so the store writes the resolved map and clears what is no
 * longer there. Clearing first is what makes a removed override actually go away instead of
 * staying behind in the file.
 */
class AlertAudioStore(context: Context) {

    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun read(): AlertAudioSettings =
        AlertAudioSettings.fromPrefs(prefs.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap())

    fun write(settings: AlertAudioSettings) {
        val editor = prefs.edit().clear()
        for ((key, value) in settings.toPrefs()) editor.putString(key, value)
        editor.apply()
    }

    private companion object {
        const val FILE = "alert_audio_settings"
    }
}
