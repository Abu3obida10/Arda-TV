package com.uobidah.madridtv.dataprayerweather

/**
 * The short spoken lines the launcher plays, as pre-generated files shipped in assets: no speech engine runs on the TV.
 * This list is the order sheet for the clip lane and the only place a clip is named. A clip that is not in the APK is
 * never referenced by the catalogue, so [present] answers from the files that actually ship and the caller falls back
 * to the existing chime. Silence is never the fallback.
 */
data class SpokenClip(val id: String, val textAr: String) {
    /** Path inside the APK's assets. One folder, one extension, so the clip lane delivers exactly these names. */
    val asset: String get() = "clip/$id.ogg"
}

object SpokenClips {
    private const val PRAYER_NEAR = "اقتربت صلاة "

    private val prayerNames = mapOf(
        Prayer.FAJR to "الفجر", Prayer.DHUHR to "الظهر", Prayer.ASR to "العصر",
        Prayer.MAGHRIB to "المغرب", Prayer.ISHA to "العشاء",
    )

    /** One clip per prayer for the "prayer is near" line, plus Friday's, since the Friday alert is titled الجمعة. */
    val prayerNear: Map<Prayer, SpokenClip> = Prayer.values().associateWith {
        SpokenClip("near_${it.name.lowercase()}", PRAYER_NEAR + prayerNames.getValue(it))
    }
    val jumuahNear = SpokenClip("near_jumuah", PRAYER_NEAR + "الجمعة")

    /** Match moments. Generic on purpose: a clip cannot name a team, the banner carries the names. */
    val matchStart = SpokenClip("match_start", "بدأت المباراة")
    val matchGoal = SpokenClip("match_goal", "جوووول")
    val matchEnd = SpokenClip("match_end", "انتهت المباراة")

    val all: List<SpokenClip> = prayerNear.values.toList() + jumuahNear + matchStart + matchGoal + matchEnd

    fun nearFor(p: Prayer, jumuah: Boolean): SpokenClip = if (p == Prayer.DHUHR && jumuah) jumuahNear else prayerNear.getValue(p)

    /** The clip for this alert when it ships, else null and the caller keeps the chime. [shipped] is the set of asset paths in the APK. */
    fun present(clip: SpokenClip, shipped: Set<String>): SpokenClip? = clip.takeIf { it.asset in shipped }
}
