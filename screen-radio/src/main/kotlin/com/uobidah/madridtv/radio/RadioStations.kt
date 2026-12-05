package com.uobidah.madridtv.radio

/**
 * One station. [urls] are tried in order and the first that plays wins, so a flaky edge costs a second, not a station.
 * Every url here was fetched and decoded from the build box on 2026-12-05: a `200 audio/mpeg` alone is not enough,
 * `ffmpeg -af volumedetect` has to read audio out of it. The exact requests, responses and levels are in
 * docs/STATIONS.md.
 */
data class Station(
    val id: String,
    val name: String,
    val subtitle: String,
    val urls: List<String>
)

object RadioStations {
    /**
     * إذاعة القرآن الكريم من القاهرة, the station the owner asked for (Dec 1 05:57) and asked for again on Dec 5.
     * Two different providers, so one of them being down is not the station being down: zeno announces itself as
     * "Egypt Quran Radio" at 80 kbps, radiojar is the edge the station directories list at 128 kbps.
     */
    val CAIRO_QURAN = Station(
        id = "quran_cairo",
        name = "إذاعة القرآن الكريم من القاهرة",
        subtitle = "بث مباشر",
        urls = listOf(
            "https://stream.zeno.fm/tv0x28xvyc9uv",
            "https://stream.radiojar.com/8s5u5tpdtwzuv"
        )
    )

    /**
     * Recitation streams from the mp3quran catalogue, which serves them from the same host it names them on:
     * `https://mp3quran.net/api/v3/radios?language=ar` maps each exact url to that exact name.
     *
     * The catalogue's urls are on backup.qurango.net, and on 2026-12-05 that host answered `500` from its own nginx
     * on roughly half of all requests (measured: 2 of 5, then 2 of 5, then 1 of 3). qurango.net serves the same
     * stations from the same service and answered `200 audio/mpeg` on 12 of 13 requests, so it is the primary here
     * and the catalogue's own url is the fallback.
     */
    private const val PRIMARY = "https://qurango.net/radio/"
    private const val FALLBACK = "https://backup.qurango.net/radio/"

    private fun reciter(id: String, name: String, path: String) = Station(
        id = id,
        name = name,
        subtitle = "تلاوة",
        urls = listOf(PRIMARY + path, FALLBACK + path)
    )

    val ABDULBASIT = reciter("abdulbasit", "عبدالباسط عبدالصمد", "abdulbasit_abdulsamad")
    val MINSHAWI = reciter("minshawi", "محمد صديق المنشاوي", "mohammed_siddiq_alminshawi")
    val HUSSARY = reciter("hussary", "محمود خليل الحصري", "mahmoud_khalil_alhussary")
    val MAHER = reciter("maher", "ماهر المعيقلي", "maher")
    val SUDAES = reciter("sudaes", "عبدالرحمن السديس", "abdulrahman_alsudaes")
    val AFASI = reciter("afasi", "مشاري العفاسي", "mishary_alafasi")

    /**
     * سعد الغامدي is verified on backup.qurango.net (200 audio/mpeg, audio decoded, -18.8 dB) but its qurango.net
     * backend answers `502` on every request, and backup answered only 2 of 4. A station that fails half the time
     * is a control that does nothing, so it stays out of the list until its host is up. Adding it is one line.
     */
    val GHAMDI = reciter("ghamdi", "سعد الغامدي", "saad_alghamdi")

    /**
     * The list the bar's chip offers and the screen shows. The station he named is first, so a fresh install starts
     * there, then the reciters a listener here would look for. The column shows four rows at a time and scrolls by
     * whole rows, so the list is longer than the screen without a row ever being cut.
     */
    val ALL: List<Station> = listOf(
        CAIRO_QURAN, ABDULBASIT, MINSHAWI, HUSSARY, MAHER, SUDAES, AFASI,
        reciter("alakdar", "إبراهيم الأخضر", "ibrahim_alakdar"),
        reciter("shatri", "أبو بكر الشاطري", "shaik_abu_bakr_al_shatri"),
        reciter("ajmy", "أحمد العجمي", "ahmad_alajmy"),
        reciter("hawashi", "أحمد الحواشي", "ahmad_alhawashi"),
        reciter("saber", "أحمد صابر", "ahmad_saber"),
        reciter("nauina", "أحمد نعينع", "ahmad_nauina"),
        reciter("alaqmi", "أكرم العلاقمي", "akram_alalaqmi"),
        reciter("abkr", "إدريس أبكر", "idrees_abkr"),
        reciter("zain", "الزين محمد أحمد", "alzain_mohammad_ahmad"),
        reciter("yassen", "القارئ ياسين", "alqaria_yassen")
    )
}
