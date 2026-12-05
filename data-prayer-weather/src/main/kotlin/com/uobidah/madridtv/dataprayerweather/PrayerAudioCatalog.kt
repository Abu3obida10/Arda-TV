package com.uobidah.madridtv.dataprayerweather

/**
 * The adhan recordings as the adhan slot sees them. This is a view over [PrayerSoundCatalog], not a second list: one
 * place says which files ship and what each one is, so a recording cannot be in the picker and missing from the bundle.
 */
object PrayerAudioCatalog {
    const val DEFAULT_ID = PrayerSoundCatalog.DEFAULT_ADHAN

    val voices: List<PrayerSound> = PrayerSoundCatalog.forSlot(PrayerSoundSlot.ADHAN)

    val default: PrayerSound = PrayerSoundCatalog.default(PrayerSoundSlot.ADHAN)

    /** An id nothing ships under, or one that is not an adhan, answers the default recording: never silence. */
    fun byId(id: String?): PrayerSound = PrayerSoundCatalog.resolve(PrayerSoundSlot.ADHAN, id)

    /** The next recording in the list, wrapping: the one press of a voice row moves to this. */
    fun next(id: String?): PrayerSound {
        val at = voices.indexOfFirst { it.id == byId(id).id }
        return voices[(at + 1) % voices.size]
    }
}
