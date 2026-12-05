package com.uobidah.madridtv.dataprayerweather

/**
 * The short sounds the iqama slot can play, as that slot sees them. A view over [PrayerSoundCatalog]: the iqama is
 * never offered an adhan recording, because the adhan files do not list the iqama slot.
 */
object IqamaToneCatalog {
    const val DEFAULT_ID = PrayerSoundCatalog.DEFAULT_IQAMA

    val tones: List<PrayerSound> = PrayerSoundCatalog.forSlot(PrayerSoundSlot.IQAMA)

    val default: PrayerSound = PrayerSoundCatalog.default(PrayerSoundSlot.IQAMA)

    /** An id nothing ships under, or one that is not allowed here, answers the default tone: never silence. */
    fun byId(id: String?): PrayerSound = PrayerSoundCatalog.resolve(PrayerSoundSlot.IQAMA, id)
}
