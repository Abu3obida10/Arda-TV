package com.uobidah.madridlauncher.feature.audio

import java.time.LocalDateTime

/**
 * The notification-sound settings, and the one rule that resolves them:
 *
 *     the prayer's own override  ->  the default for the slot  ->  the app's built-in sound
 *
 * The first one that exists wins. A null at every level is not a gap: it means the built-in
 * sound, which is the state the app ships in. Nothing here invents a sound name.
 *
 * [iqamaDelayMinutes] is the whole iqama timing: there is no iqama time in the prayer data, so
 * until this is set the iqama event does not exist and its slot cannot play.
 */
data class AlertAudioSettings(
    val defaults: Map<AlertSlot, AlertSound?> = emptyMap(),
    val overrides: Map<PrayerName, Map<AlertSlot, AlertSound?>> = emptyMap(),
    val iqamaDelayMinutes: Int? = null
) {

    /** True when this slot has something to play at all. */
    fun isEnabled(slot: AlertSlot): Boolean = slot != AlertSlot.IQAMA || iqamaDelayMinutes != null

    fun defaultSound(slot: AlertSlot): AlertSound? = defaults[slot]

    fun overrideSound(prayer: PrayerName, slot: AlertSlot): AlertSound? = overrides[prayer]?.get(slot)

    /** The sound for one prayer and one slot, by the precedence above. */
    fun soundFor(prayer: PrayerName, slot: AlertSlot): AlertSound {
        if (!isEnabled(slot)) return AlertSound.BuiltIn
        return overrideSound(prayer, slot) ?: defaultSound(slot) ?: AlertSound.BuiltIn
    }

    /** Where the iqama falls for a given adhan, or null while the delay is unset. */
    fun iqamaAt(adhan: LocalDateTime): LocalDateTime? =
        iqamaDelayMinutes?.let { adhan.plusMinutes(it.toLong()) }

    /** Setting one slot leaves every other slot and every other prayer exactly as it was. */
    fun withDefault(slot: AlertSlot, sound: AlertSound?): AlertAudioSettings =
        copy(defaults = defaults + (slot to sound))

    fun withOverride(prayer: PrayerName, slot: AlertSlot, sound: AlertSound?): AlertAudioSettings {
        val forPrayer = (overrides[prayer] ?: emptyMap()) + (slot to sound)
        return copy(overrides = overrides + (prayer to forPrayer))
    }

    fun withoutOverride(prayer: PrayerName, slot: AlertSlot): AlertAudioSettings {
        val forPrayer = (overrides[prayer] ?: return this) - slot
        return copy(overrides = if (forPrayer.isEmpty()) overrides - prayer else overrides + (prayer to forPrayer))
    }

    fun withIqamaDelay(minutes: Int?): AlertAudioSettings =
        copy(iqamaDelayMinutes = minutes?.takeIf { it > 0 })

    /** Flat key/value form, so the store stays a plain preference map. */
    fun toPrefs(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((slot, sound) in defaults) {
            val stored = sound?.let { AlertSound.encode(it) } ?: continue
            out[keyDefault(slot)] = stored
        }
        for ((prayer, slots) in overrides) {
            for ((slot, sound) in slots) {
                val stored = sound?.let { AlertSound.encode(it) } ?: continue
                out[keyOverride(prayer, slot)] = stored
            }
        }
        iqamaDelayMinutes?.let { out[KEY_IQAMA_DELAY] = it.toString() }
        return out
    }

    companion object {
        const val KEY_IQAMA_DELAY = "alert.iqama.delay"
        fun keyDefault(slot: AlertSlot) = "alert.default.${slot.key}"
        fun keyOverride(prayer: PrayerName, slot: AlertSlot) = "alert.prayer.${prayer.key}.${slot.key}"

        /**
         * Reads the settings back. A key it cannot parse is dropped, not guessed at: an unknown
         * prayer, an unknown slot, a value that decodes to nothing or a delay that is not a
         * positive number leaves that setting unset, which is the same state as never having
         * chosen it.
         */
        fun fromPrefs(prefs: Map<String, String>): AlertAudioSettings {
            val defaults = LinkedHashMap<AlertSlot, AlertSound?>()
            val overrides = LinkedHashMap<PrayerName, MutableMap<AlertSlot, AlertSound?>>()
            for ((key, value) in prefs) {
                if (value.isBlank()) continue
                when {
                    key == KEY_IQAMA_DELAY -> Unit
                    key.startsWith("alert.default.") -> {
                        val slot = AlertSlot.fromKey(key.removePrefix("alert.default.")) ?: continue
                        defaults[slot] = AlertSound.decode(value) ?: continue
                    }
                    key.startsWith("alert.prayer.") -> {
                        val parts = key.removePrefix("alert.prayer.").split('.')
                        if (parts.size != 2) continue
                        val prayer = PrayerName.fromKey(parts[0]) ?: continue
                        val slot = AlertSlot.fromKey(parts[1]) ?: continue
                        val sound = AlertSound.decode(value) ?: continue
                        overrides.getOrPut(prayer) { LinkedHashMap() }[slot] = sound
                    }
                }
            }
            val delay = prefs[KEY_IQAMA_DELAY]?.toIntOrNull()?.takeIf { it > 0 }
            return AlertAudioSettings(defaults, overrides, delay)
        }
    }
}
