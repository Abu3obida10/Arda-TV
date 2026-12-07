package com.uobidah.madridlauncher.feature.audio

/**
 * The three notification slots. They are independent: changing one never touches another.
 *
 * BEFORE_PRAYER fires ten minutes before the prayer, on the same constant the adhan card reads
 * ([com.uobidah.madridlauncher.feature.prayer.AdhanSchedule.LEAD]), so the card and the reminder
 * cannot drift apart.
 */
enum class AlertSlot(val key: String) {
    BEFORE_PRAYER("before"),
    ADHAN("adhan"),
    IQAMA("iqama"),

    /**
     * The two daily reminders. No prayer owns them, so they carry a default sound and nothing
     * else: there is nothing to override them per prayer.
     */
    MORNING_ADHKAR("adhkar_morning"),
    EVENING_ADHKAR("adhkar_evening");

    companion object {
        fun fromKey(key: String): AlertSlot? = entries.firstOrNull { it.key == key }
    }
}

/** The five prayers, in the order the launcher schedules them. */
enum class PrayerName(val key: String, val arabic: String) {
    FAJR("fajr", "الفجر"),
    DHUHR("dhuhr", "الظهر"),
    ASR("asr", "العصر"),
    MAGHRIB("maghrib", "المغرب"),
    ISHA("isha", "العشاء");

    companion object {
        fun fromKey(key: String): PrayerName? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Where a slot's sound comes from.
 *
 * [BuiltIn] is the app's own sound, which the caller plays: only the caller knows what it is.
 * [Resource] is a sound packaged in the build, played as `R.raw.<name>`. [File] is a file the user
 * put on the device and chose in the settings, read through the content resolver with a grant that
 * outlives a restart. The two sources are kept apart here so nothing has to guess which one it has.
 */
sealed interface AlertSound {

    data object BuiltIn : AlertSound

    data class Resource(val name: String) : AlertSound

    data class File(val uri: String) : AlertSound

    companion object {
        private const val RESOURCE_PREFIX = "res:"
        private const val FILE_PREFIX = "uri:"

        /**
         * The stored form. The built-in sound is not stored at all: writing it means the key goes
         * away, so a cleared choice and a choice never made are the same state.
         */
        fun encode(sound: AlertSound): String? = when (sound) {
            AlertSound.BuiltIn -> null
            is AlertSound.Resource -> RESOURCE_PREFIX + sound.name
            is AlertSound.File -> FILE_PREFIX + sound.uri
        }

        /**
         * A stored value back to a sound. A value with no prefix is a bare resource name written
         * by an older build, and reads as one; a value that parses to nothing is null, which
         * leaves that setting unset rather than guessed at.
         */
        fun decode(stored: String): AlertSound? {
            if (stored.isBlank()) return null
            return when {
                stored.startsWith(FILE_PREFIX) ->
                    stored.removePrefix(FILE_PREFIX).takeIf { it.isNotBlank() }?.let { AlertSound.File(it) }
                stored.startsWith(RESOURCE_PREFIX) ->
                    stored.removePrefix(RESOURCE_PREFIX).takeIf { it.isNotBlank() }?.let { AlertSound.Resource(it) }
                else -> AlertSound.Resource(stored)
            }
        }
    }
}
