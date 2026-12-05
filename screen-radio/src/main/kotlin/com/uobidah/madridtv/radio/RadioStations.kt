package com.uobidah.madridtv.radio

/**
 * One station. [urls] are tried in order and the first that plays wins, so a dead edge is a two second delay,
 * not a dead station. Every url here was fetched from the build box on 2026-12-04 and answered
 * `content-type: audio/mpeg` with audio bytes; the exact request and response are in docs/STATIONS.md.
 */
data class Station(
    val id: String,
    val name: String,
    val subtitle: String,
    val urls: List<String>
)

object RadioStations {
    /**
     * إذاعة القرآن الكريم من القاهرة, the station the owner asked for (Dec 1 05:57) and asked for again tonight.
     * Both urls were verified on 2026-12-04. The zeno edge announces itself as "Egypt Quran Radio" at 80 kbps;
     * the radiojar edge is the url every station directory lists for this station and announces a generic
     * "Mini2's Broadcast" at 128 kbps.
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
     * The list the screen shows. One station is deliberate: it is the one he named, and every other stream found
     * for Egyptian radio could not be identified without listening to it, which this box cannot do. A station whose
     * identity is a guess is worse than a short list. Adding a station is one entry here.
     */
    val ALL: List<Station> = listOf(CAIRO_QURAN)
}
