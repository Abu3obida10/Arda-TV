package com.uobidah.madridtv.dataprayerweather

/**
 * The adhan recordings that ship inside the app. Nothing is streamed: a file that lives in the APK plays at the adhan
 * even when the device is offline, which is the only state a prayer alert can be trusted in.
 *
 * [licence], [licenceUrl] and [sourceUrl] are read off each recording's own item page, not off a search result, and
 * [bytes] and [seconds] are what the bundled file actually is, so a substituted or truncated file fails a test
 * instead of playing half an adhan.
 */
data class AdhanVoice(
    val id: String,
    val labelAr: String,
    /** Path inside the APK's assets, relative to the assets root. */
    val asset: String,
    val licence: String,
    val licenceUrl: String,
    val sourceUrl: String,
    val attribution: String,
    val bytes: Long,
    val seconds: Int,
)

object PrayerAudioCatalog {
    const val DEFAULT_ID = "calm"

    /** The order is the order the settings row cycles in, so the first entry is what ships selected. */
    val voices: List<AdhanVoice> = listOf(
        AdhanVoice(
            id = "calm",
            labelAr = "أذان هادئ",
            asset = "adhan/beautiful_adhan.ogg",
            licence = "CC0 1.0",
            licenceUrl = "https://creativecommons.org/publicdomain/zero/1.0/",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Beautiful_adhan.ogg",
            attribution = "Adam-synagda, Wikimedia Commons, CC0 1.0",
            bytes = 1_229_032L,
            seconds = 154,
        ),
        AdhanVoice(
            id = "murattal",
            labelAr = "أذان مرتل",
            asset = "adhan/azan_by.ogg",
            licence = "CC BY-SA 4.0",
            licenceUrl = "https://creativecommons.org/licenses/by-sa/4.0/",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Azan.ogg",
            attribution = "Andrewler, Wikimedia Commons, CC BY-SA 4.0",
            bytes = 1_473_809L,
            seconds = 183,
        ),
    )

    val default: AdhanVoice = voices.first { it.id == DEFAULT_ID }

    /** An id nothing ships under answers the default recording: a missing voice is never silence at the adhan. */
    fun byId(id: String?): AdhanVoice = voices.firstOrNull { it.id == id } ?: default

    /** The next recording in the list, wrapping: the one press of the voice row moves to this. */
    fun next(id: String?): AdhanVoice {
        val at = voices.indexOfFirst { it.id == byId(id).id }
        return voices[(at + 1) % voices.size]
    }
}
