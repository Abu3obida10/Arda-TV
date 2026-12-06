package com.uobidah.madridtv.adhkarui

import android.content.Context
import com.uobidah.madridtv.adhkar.AdhkarSettings
import com.uobidah.madridtv.adhkar.AdhkarShownLog

/**
 * The reminder's state, on the TV and nowhere else: the switch, the two minute values and the log of windows that were
 * opened, dismissed or put on screen. No server is read, so a server outage cannot produce a wrong-time reminder.
 * Keys older than [KEEP] entries are dropped so the file never grows.
 */
class AdhkarPrefs(context: Context) : AdhkarShownLog {
    private val prefs = context.applicationContext.getSharedPreferences("madrid_adhkar", Context.MODE_PRIVATE)

    fun settings(): AdhkarSettings = AdhkarSettings(
        enabled = prefs.getBoolean(K_ON, true),
        morningAfterFajrMin = prefs.getInt(K_MORNING, AdhkarSettings.DEFAULT_MORNING_AFTER_FAJR),
        eveningBeforeMaghribMin = prefs.getInt(K_EVENING, AdhkarSettings.DEFAULT_EVENING_BEFORE_MAGHRIB),
    ).clamped()

    fun save(s: AdhkarSettings) {
        val c = s.clamped()
        prefs.edit().putBoolean(K_ON, c.enabled).putInt(K_MORNING, c.morningAfterFajrMin).putInt(K_EVENING, c.eveningBeforeMaghribMin).apply()
    }

    override fun done(key: String) = key in set(K_DONE)
    override fun mark(key: String) = add(K_DONE, key)
    override fun seen(key: String) = key in set(K_SEEN)
    override fun markSeen(key: String) = add(K_SEEN, key)

    private fun set(k: String): Set<String> = prefs.getStringSet(k, null) ?: emptySet()

    private fun add(k: String, key: String) {
        // Keys start with the ISO date, so the sort is chronological and the newest KEEP survive.
        val next = (set(k) + key).sorted().takeLast(KEEP).toSet()
        prefs.edit().putStringSet(k, next).apply()
    }

    companion object {
        const val STEP = 5
        const val KEEP = 12
        private const val K_ON = "enabled"
        private const val K_MORNING = "morning_after_fajr"
        private const val K_EVENING = "evening_before_maghrib"
        private const val K_DONE = "done"
        private const val K_SEEN = "seen"
    }
}
