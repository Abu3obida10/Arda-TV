package com.uobidah.madridtv.dataprayerweather

import android.content.Context

/**
 * Where the owner's prayer settings live. The screen writes through it and the host reads through it, so the value a
 * control shows and the value an alarm is planned from are the same value.
 */
interface PrayerSettingsStore {
    fun read(): PrayerSettings
    fun write(settings: PrayerSettings)
}

class MemoryPrayerSettingsStore(private var current: PrayerSettings = PrayerSettings.DEFAULT) : PrayerSettingsStore {
    override fun read(): PrayerSettings = current
    override fun write(settings: PrayerSettings) { current = settings }
}

/**
 * The stored text of the settings. One key per value, so a host can write or read a single setting without knowing
 * the others. Anything unreadable answers the default instead of a guess: a blank, a word where a number belongs, or
 * a number out of range is absent.
 */
object PrayerSettingsCodec {
    const val KEY_ADHAN_OFF = "prayer.adhan_off"
    const val KEY_LEAD = "prayer.lead_minutes"
    const val KEY_IQAMA = "prayer.iqama_minutes"
    const val KEY_VOICE = "prayer.adhan_voice"

    /** An off value is written as 0, so "off" and "never written" are different states and both survive a round trip. */
    fun encode(s: PrayerSettings): Map<String, String> = mapOf(
        KEY_ADHAN_OFF to s.adhanOff.sortedBy { it.ordinal }.joinToString(",") { it.name },
        KEY_LEAD to (s.leadMinutes?.toString() ?: "0"),
        KEY_IQAMA to (s.iqamaMinutes?.toString() ?: "0"),
        KEY_VOICE to s.adhanVoice,
    )

    fun decode(get: (String) -> String?): PrayerSettings {
        val off = (get(KEY_ADHAN_OFF) ?: "").split(',')
            .mapNotNull { name -> Prayer.values().firstOrNull { it.name == name.trim().uppercase() } }
            .toSet()
        return PrayerSettings(
            adhanOff = off,
            leadMinutes = minutes(get(KEY_LEAD), PrayerSettings.DEFAULT_LEAD_MINUTES, PrayerSettings.LEAD_MAX),
            iqamaMinutes = minutes(get(KEY_IQAMA), PrayerSettings.DEFAULT_IQAMA_MINUTES, PrayerSettings.IQAMA_MAX),
            // A voice nothing ships under is absent, and absent is the bundled default: the adhan is never silence.
            adhanVoice = PrayerAudioCatalog.voices.firstOrNull { it.id == get(KEY_VOICE)?.trim() }?.id
                ?: PrayerAudioCatalog.DEFAULT_ID,
        )
    }

    /** 0 is off. Above the cap, or not a number, is the fallback: the store never invents a value. */
    private fun minutes(raw: String?, fallback: Int?, max: Int): Int? {
        val text = raw?.trim()
        if (text.isNullOrEmpty()) return fallback
        val n = text.toIntOrNull() ?: return fallback
        return when {
            n <= 0 -> null
            n > max -> fallback
            else -> n
        }
    }
}

/** The real store, in the app's own preferences so it survives a reboot and is readable from a receiver. */
class PrefsPrayerSettingsStore(context: Context) : PrayerSettingsStore {
    private val prefs = context.applicationContext.getSharedPreferences("madrid_prayer_settings", Context.MODE_PRIVATE)

    override fun read(): PrayerSettings = PrayerSettingsCodec.decode { key -> prefs.getString(key, null) }

    override fun write(settings: PrayerSettings) {
        val e = prefs.edit()
        PrayerSettingsCodec.encode(settings).forEach { (key, value) -> e.putString(key, value) }
        e.apply()
    }
}
