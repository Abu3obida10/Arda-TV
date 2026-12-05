package com.uobidah.madridtv.dataprayerweather

/**
 * The two minute values a prayer can be given of its own, alongside the sounds.
 */
enum class PrayerMinuteSlot(val id: String, val labelAr: String) {
    // Named as the time each one sets, so a prayer's page never shows two rows with the same name: the sound rows
    // carry the alert's name, these carry the time it happens at.
    ALERT("lead", "وقت التنبيه"),
    IQAMA("iqama", "وقت الإقامة");

    companion object {
        /** A minute slot by its stored id, or null when the text names none. */
        fun ofId(id: String?): PrayerMinuteSlot? = values().firstOrNull { it.id == id?.trim() }
    }
}

/**
 * What the owner sets for the prayer alerts: one lead time before the adhan, one adhan switch per prayer, one iqama
 * delay after it, and three sounds. Each sound has a default every prayer follows and, when he wants one prayer
 * different, that prayer's own file. This is the shape the settings screen edits and the store persists; [effective] is
 * the shape the planner reads, so there is one place where a stored value turns into a scheduled alarm.
 */
data class PrayerSettings(
    /** Prayers whose adhan is switched off. Empty is the app's existing default: every adhan on. */
    val adhanOff: Set<Prayer> = emptySet(),
    /** Minutes before the adhan the reminder fires. Null means the reminder is off. */
    val leadMinutes: Int? = DEFAULT_LEAD_MINUTES,
    /** Minutes after the adhan the iqama fires. Null means the iqama alert is off. */
    val iqamaMinutes: Int? = DEFAULT_IQAMA_MINUTES,
    /** The default adhan recording. Every prayer follows it until it is given one of its own. */
    val adhanVoice: String = PrayerSoundCatalog.DEFAULT_ADHAN,
    /** The default sound of the alert before the adhan. */
    val alertSound: String = PrayerSoundCatalog.DEFAULT_ALERT,
    /** The default sound of the iqama. */
    val iqamaSound: String = PrayerSoundCatalog.DEFAULT_IQAMA,
    /**
     * A prayer's own file for one slot. A slot that is absent follows the default, so "no override" and "an override
     * that happens to equal the default" are not two states: there is one word for it and one way back.
     */
    val soundOverrides: Map<Prayer, Map<PrayerSoundSlot, String>> = emptyMap(),
    /**
     * A prayer's own minutes for one slot. The value is nullable because "off" is a real choice: a slot that is absent
     * from this map follows the default, a slot present with a null value is switched off for that prayer alone.
     */
    val minuteOverrides: Map<Prayer, Map<PrayerMinuteSlot, Int?>> = emptyMap(),
) {
    fun adhanOn(p: Prayer): Boolean = p !in adhanOff

    fun withAdhan(p: Prayer, on: Boolean): PrayerSettings =
        copy(adhanOff = if (on) adhanOff - p else adhanOff + p)

    /** The sound every prayer follows for [slot], unless a prayer has one of its own. */
    fun defaultSound(slot: PrayerSoundSlot): String = when (slot) {
        PrayerSoundSlot.ALERT -> alertSound
        PrayerSoundSlot.ADHAN -> adhanVoice
        PrayerSoundSlot.IQAMA -> iqamaSound
    }

    /** The file that will actually play for [p] and [slot]: his own choice, or the default it follows. */
    fun soundFor(p: Prayer, slot: PrayerSoundSlot): String =
        PrayerSoundCatalog.resolve(slot, soundOverrides[p]?.get(slot) ?: defaultSound(slot)).id

    /** Whether [p] has a file of its own for [slot] instead of following the default. */
    fun hasOwnSound(p: Prayer, slot: PrayerSoundSlot): Boolean = soundOverrides[p]?.containsKey(slot) == true

    /** The minutes every prayer follows for [slot], unless it has its own. */
    fun defaultMinutes(slot: PrayerMinuteSlot): Int? = when (slot) {
        PrayerMinuteSlot.ALERT -> leadMinutes
        PrayerMinuteSlot.IQAMA -> iqamaMinutes
    }

    /** The minutes that will actually drive [p]'s alarm for [slot]: its own, or the default it follows. */
    fun minutesFor(p: Prayer, slot: PrayerMinuteSlot): Int? =
        if (hasOwnMinutes(p, slot)) minuteOverrides.getValue(p)[slot] else defaultMinutes(slot)

    /** Whether [p] has its own minutes for [slot], including its own "off". */
    fun hasOwnMinutes(p: Prayer, slot: PrayerMinuteSlot): Boolean = minuteOverrides[p]?.containsKey(slot) == true

    /** How many (prayer, slot) pairs he has moved away from the default, minutes and sounds together. */
    fun overrideCount(): Int = soundOverrides.values.sumOf { it.size } + minuteOverrides.values.sumOf { it.size }

    /**
     * [p] null sets the default every prayer follows; a prayer sets its own minutes and leaves the default alone. Null
     * or zero is off, and anything above the slot's ceiling is the ceiling rather than a value the alarm cannot keep.
     */
    fun withMinutes(p: Prayer?, slot: PrayerMinuteSlot, minutes: Int?): PrayerSettings {
        val max = if (slot == PrayerMinuteSlot.ALERT) LEAD_MAX else IQAMA_MAX
        val value = minutes?.takeIf { it > 0 }?.coerceAtMost(max)
        if (p == null) return when (slot) {
            PrayerMinuteSlot.ALERT -> copy(leadMinutes = value)
            PrayerMinuteSlot.IQAMA -> copy(iqamaMinutes = value)
        }
        val own = (minuteOverrides[p] ?: emptyMap()) + (slot to value)
        return copy(minuteOverrides = minuteOverrides + (p to own))
    }

    /** Puts one slot of one prayer back on the default minutes: the entry is removed, not set to the default's value. */
    fun backToMinutesDefault(p: Prayer, slot: PrayerMinuteSlot): PrayerSettings {
        val own = (minuteOverrides[p] ?: return this) - slot
        return copy(minuteOverrides = if (own.isEmpty()) minuteOverrides - p else minuteOverrides + (p to own))
    }

    /** Whether [p] has anything of its own at all, minutes or sounds. */
    fun hasAnythingOwn(p: Prayer): Boolean =
        soundOverrides[p].orEmpty().isNotEmpty() || minuteOverrides[p].orEmpty().isNotEmpty()

    /**
     * [p] null sets the default every prayer follows; a prayer sets its own file and leaves the default alone. A file
     * that does not ship, or one that does not belong to [slot], resolves to the slot's default, so an adhan can never
     * be stored as the iqama sound.
     */
    fun withSound(p: Prayer?, slot: PrayerSoundSlot, id: String?): PrayerSettings {
        val sound = PrayerSoundCatalog.resolve(slot, id).id
        if (p == null) return when (slot) {
            PrayerSoundSlot.ALERT -> copy(alertSound = sound)
            PrayerSoundSlot.ADHAN -> copy(adhanVoice = sound)
            PrayerSoundSlot.IQAMA -> copy(iqamaSound = sound)
        }
        val own = (soundOverrides[p] ?: emptyMap()) + (slot to sound)
        return copy(soundOverrides = soundOverrides + (p to own))
    }

    /** Puts one slot of one prayer back on the default: the entry is removed, not set to the default's value. */
    fun backToDefault(p: Prayer, slot: PrayerSoundSlot): PrayerSettings {
        val own = (soundOverrides[p] ?: return this) - slot
        return copy(soundOverrides = if (own.isEmpty()) soundOverrides - p else soundOverrides + (p to own))
    }

    /** Every slot of one prayer back on the default. */
    fun backToDefaults(p: Prayer): PrayerSettings = copy(soundOverrides = soundOverrides - p, minuteOverrides = minuteOverrides - p)

    /** The planner's input: the two minute values for every prayer, each prayer's own switch, and its own three files. */
    fun effective(): AdhanSettings = AdhanSettings(
        Prayer.values().associateWith {
            PrayerSetting(
                adhanEnabled = adhanOn(it),
                preReminderMinutes = minutesFor(it, PrayerMinuteSlot.ALERT),
                iqamaDelayMinutes = minutesFor(it, PrayerMinuteSlot.IQAMA),
                alertSound = soundFor(it, PrayerSoundSlot.ALERT),
                adhanSound = soundFor(it, PrayerSoundSlot.ADHAN),
                iqamaSound = soundFor(it, PrayerSoundSlot.IQAMA),
            )
        }
    )

    companion object {
        /**
         * The owner's own numbers: ten minutes before the adhan, five minutes to the iqama. Both are minutes on screen
         * and minutes in storage. The reminder ships enabled only because a recording is bundled with the app and
         * [PrayerSoundCatalog] is checked against the files in a test: a pre-adhan alert with no adhan after it is a
         * dead control.
         */
        const val DEFAULT_LEAD_MINUTES = 10
        const val DEFAULT_IQAMA_MINUTES = 5
        const val LEAD_MAX = 60
        const val IQAMA_MAX = 30
        const val MINUTES_STEP = 5
        val DEFAULT = PrayerSettings()

        /**
         * One step of a minute control, capped at [max]. Null is off: stepping up from off lands on one step, down
         * from one step is off. The two rows have different ceilings, so the cap is an argument and not a constant.
         */
        fun step(minutes: Int?, up: Boolean, max: Int = LEAD_MAX): Int? {
            val from = minutes ?: 0
            return if (up) (from + MINUTES_STEP).coerceAtMost(max) else (from - MINUTES_STEP).takeIf { it > 0 }
        }

        /** The ceiling for one of the two minute rows, by the row's id in the panel. */
        fun maxFor(rowId: String): Int = if (rowId == "iqama") IQAMA_MAX else LEAD_MAX
    }
}
