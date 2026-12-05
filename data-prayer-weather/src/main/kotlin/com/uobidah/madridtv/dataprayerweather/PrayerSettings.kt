package com.uobidah.madridtv.dataprayerweather

/**
 * What the owner sets for the prayer alerts: one lead time before the adhan, which recording plays at the adhan, an
 * adhan switch per prayer, and one iqama delay after the adhan. This is the shape the settings screen edits and the
 * store persists; [effective] is the shape the planner reads, so there is one place where a stored value turns into a
 * scheduled alarm.
 */
data class PrayerSettings(
    /** Prayers whose adhan is switched off. Empty is the app's existing default: every adhan on. */
    val adhanOff: Set<Prayer> = emptySet(),
    /** Minutes before the adhan the reminder fires. Null means the reminder is off. */
    val leadMinutes: Int? = DEFAULT_LEAD_MINUTES,
    /** Minutes after the adhan the iqama fires. Null means the iqama alert is off. */
    val iqamaMinutes: Int? = DEFAULT_IQAMA_MINUTES,
    /** Which bundled recording plays at the adhan. Always one the catalog ships, so it can never be silence. */
    val adhanVoice: String = PrayerAudioCatalog.DEFAULT_ID,
) {
    fun adhanOn(p: Prayer): Boolean = p !in adhanOff

    fun withAdhan(p: Prayer, on: Boolean): PrayerSettings =
        copy(adhanOff = if (on) adhanOff - p else adhanOff + p)

    /** The planner's input: the two minute values applied to every prayer, with each prayer's own switch. */
    fun effective(): AdhanSettings = AdhanSettings(
        Prayer.values().associateWith {
            PrayerSetting(adhanEnabled = adhanOn(it), preReminderMinutes = leadMinutes, iqamaDelayMinutes = iqamaMinutes)
        }
    )

    companion object {
        /**
         * The owner's own numbers: ten minutes before the adhan, five minutes to the iqama. Both are minutes on screen
         * and minutes in storage. The reminder ships enabled only because a recording is bundled with the app and
         * [PrayerAudioCatalog] is checked against the files in a test: a pre-adhan alert with no adhan after it is a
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
