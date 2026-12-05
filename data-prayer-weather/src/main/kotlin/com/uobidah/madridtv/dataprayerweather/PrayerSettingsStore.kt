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
 * the others. Anything unreadable answers the default instead of a guess: a blank, a word where a number belongs, a
 * number out of range, or a sound nothing ships under is absent. A prayer's own sound is one key per slot, and a key
 * that is not there is how "this prayer follows the default" is stored.
 */
object PrayerSettingsCodec {
    const val KEY_ADHAN_OFF = "prayer.adhan_off"
    const val KEY_LEAD = "prayer.lead_minutes"
    const val KEY_IQAMA = "prayer.iqama_minutes"
    /** The adhan default, under the name the first build wrote it: read as the adhan default when the new key is absent. */
    const val KEY_VOICE = "prayer.adhan_voice"
    const val KEY_ALERT_SOUND = "prayer.sound.alert"
    const val KEY_ADHAN_SOUND = "prayer.sound.adhan"
    const val KEY_IQAMA_SOUND = "prayer.sound.iqama"

    /** The key holding one prayer's own file for one slot. Absent means that prayer follows the default. */
    fun overrideKey(slot: PrayerSoundSlot, p: Prayer): String = "prayer.sound." + slot.id + "." + p.name

    /** The key holding one prayer's own minutes for one slot. Absent means that prayer follows the default. */
    fun minuteOverrideKey(slot: PrayerMinuteSlot, p: Prayer): String = "prayer." + slot.id + "_minutes." + p.name

    /** An off value is written as 0, so "off" and "never written" are different states and both survive a round trip. */
    fun encode(s: PrayerSettings): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        m[KEY_ADHAN_OFF] = s.adhanOff.sortedBy { it.ordinal }.joinToString(",") { it.name }
        m[KEY_LEAD] = s.leadMinutes?.toString() ?: "0"
        m[KEY_IQAMA] = s.iqamaMinutes?.toString() ?: "0"
        // Still written: a build from before the slots existed reads this key for the adhan, and it costs one line.
        m[KEY_VOICE] = s.adhanVoice
        m[KEY_ALERT_SOUND] = s.alertSound
        m[KEY_ADHAN_SOUND] = s.adhanVoice
        m[KEY_IQAMA_SOUND] = s.iqamaSound
        s.soundOverrides.entries.sortedBy { it.key.ordinal }.forEach { (p, own) ->
            PrayerSoundSlot.values().forEach { slot -> own[slot]?.let { m[overrideKey(slot, p)] = it } }
        }
        s.minuteOverrides.entries.sortedBy { it.key.ordinal }.forEach { (p, own) ->
            // 0 is off, as it is for the two defaults, so "his own off" and "follows the default" stay different keys.
            PrayerMinuteSlot.values().forEach { slot ->
                if (own.containsKey(slot)) m[minuteOverrideKey(slot, p)] = own[slot]?.toString() ?: "0"
            }
        }
        return m
    }

    fun decode(get: (String) -> String?): PrayerSettings {
        val off = (get(KEY_ADHAN_OFF) ?: "").split(',')
            .mapNotNull { name -> Prayer.values().firstOrNull { it.name == name.trim().uppercase() } }
            .toSet()
        // The adhan default is read from its own key, and from the key the first build wrote when that one is missing,
        // so a store written before the slots existed keeps the recording he chose.
        val adhan = sound(PrayerSoundSlot.ADHAN, get(KEY_ADHAN_SOUND)?.trim()?.takeIf { it.isNotEmpty() } ?: get(KEY_VOICE))
        val overrides = LinkedHashMap<Prayer, Map<PrayerSoundSlot, String>>()
        Prayer.values().forEach { p ->
            val own = LinkedHashMap<PrayerSoundSlot, String>()
            PrayerSoundSlot.values().forEach { slot ->
                // A key that names a file this slot may not play is not an override: the prayer keeps following the
                // default, rather than an adhan quietly becoming the iqama sound.
                val raw = get(overrideKey(slot, p))
                if (PrayerSoundCatalog.allows(slot, raw)) own[slot] = PrayerSoundCatalog.byId(raw)!!.id
            }
            if (own.isNotEmpty()) overrides[p] = own
        }
        val minutes = LinkedHashMap<Prayer, Map<PrayerMinuteSlot, Int?>>()
        Prayer.values().forEach { p ->
            val own = LinkedHashMap<PrayerMinuteSlot, Int?>()
            PrayerMinuteSlot.values().forEach { slot ->
                val raw = get(minuteOverrideKey(slot, p))?.trim()
                if (!raw.isNullOrEmpty()) {
                    val n = raw.toIntOrNull()
                    val max = if (slot == PrayerMinuteSlot.ALERT) PrayerSettings.LEAD_MAX else PrayerSettings.IQAMA_MAX
                    // Unreadable or above the ceiling is absent: the prayer follows the default rather than a clamped
                    // number nobody asked for. Zero is off, and off is a real override.
                    when {
                        n == null -> Unit
                        n <= 0 -> own[slot] = null
                        n > max -> Unit
                        else -> own[slot] = n
                    }
                }
            }
            if (own.isNotEmpty()) minutes[p] = own
        }
        return PrayerSettings(
            adhanOff = off,
            leadMinutes = minutes(get(KEY_LEAD), PrayerSettings.DEFAULT_LEAD_MINUTES, PrayerSettings.LEAD_MAX),
            iqamaMinutes = minutes(get(KEY_IQAMA), PrayerSettings.DEFAULT_IQAMA_MINUTES, PrayerSettings.IQAMA_MAX),
            adhanVoice = adhan,
            alertSound = sound(PrayerSoundSlot.ALERT, get(KEY_ALERT_SOUND)),
            iqamaSound = sound(PrayerSoundSlot.IQAMA, get(KEY_IQAMA_SOUND)),
            soundOverrides = overrides,
            minuteOverrides = minutes,
        )
    }

    /** A stored sound id, or the slot's default when the text names nothing this slot may play. */
    private fun sound(slot: PrayerSoundSlot, raw: String?): String = PrayerSoundCatalog.resolve(slot, raw).id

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
        // A prayer that is back on the default must not leave its old key behind, or the next reader would still see
        // the file he put there before.
        Prayer.values().forEach { p ->
            PrayerSoundSlot.values().forEach { slot -> e.remove(PrayerSettingsCodec.overrideKey(slot, p)) }
            PrayerMinuteSlot.values().forEach { slot -> e.remove(PrayerSettingsCodec.minuteOverrideKey(slot, p)) }
        }
        PrayerSettingsCodec.encode(settings).forEach { (key, value) -> e.putString(key, value) }
        e.apply()
    }
}
