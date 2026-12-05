package com.uobidah.madridtv.dataprayerweather

/**
 * The three sounds a prayer alert can make, one slot each. The slot exists so a picker can never offer a file that is
 * wrong for it: an adhan recording is not offered for the iqama, and a two second chime is not offered as the adhan.
 */
enum class PrayerSoundSlot(val id: String, val labelAr: String) {
    ALERT("alert", "التنبيه قبل الأذان"),
    ADHAN("adhan", "الأذان"),
    IQAMA("iqama", "الإقامة");

    companion object {
        /** A slot by its stored id, or null when the text names no slot. */
        fun ofId(id: String?): PrayerSoundSlot? = values().firstOrNull { it.id == id?.trim() }
    }
}

/**
 * One bundled sound. [slots] is every slot the file may be used for, [licence], [licenceUrl] and [sourceUrl] are read
 * off the file's own item page, [editNote] says what was done to it, and [bytes] and [seconds] are what the bundled
 * file actually is, so a substituted or truncated file fails a test instead of playing on the TV.
 */
data class PrayerSound(
    val id: String,
    val labelAr: String,
    /** The same sound named in one word, for a key on a row. */
    val shortAr: String,
    /** Path inside the APK's assets, relative to the assets root. */
    val asset: String,
    val slots: Set<PrayerSoundSlot>,
    val licence: String,
    val licenceUrl: String,
    val sourceUrl: String,
    val attribution: String,
    /** What was done to the source file, so the provenance is not implied. Empty when the file ships untouched. */
    val editNote: String,
    val bytes: Long,
    val seconds: Double,
)

/**
 * Every sound that ships inside the app, in one list. Nothing is streamed: a file in the APK plays at the alert even
 * when the device is offline, which is the only state a prayer alert can be trusted in.
 */
object PrayerSoundCatalog {
    const val DEFAULT_ALERT = "chime"
    const val DEFAULT_ADHAN = "calm"
    const val DEFAULT_IQAMA = "bell"

    private const val CC0 = "CC0 1.0"
    private const val CC0_URL = "https://creativecommons.org/publicdomain/zero/1.0/"

    val sounds: List<PrayerSound> = listOf(
        PrayerSound(
            id = "chime",
            labelAr = "نغمة الجرس",
            shortAr = "نغمة",
            asset = "tone/chime.ogg",
            // A two tone chime is a marker, not a call to prayer: it is offered for the alert and the iqama only.
            slots = setOf(PrayerSoundSlot.ALERT, PrayerSoundSlot.IQAMA),
            licence = CC0,
            licenceUrl = CC0_URL,
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Airplane_Chime_Sound_Effect.ogg",
            attribution = "Sharelk, Wikimedia Commons, CC0 1.0",
            editNote = "0.72 s of leading silence removed, +4 dB, 0.3 s fade out, mono 44.1 kHz; CC0 allows the change.",
            bytes = 8_757L,
            seconds = 2.21,
        ),
        PrayerSound(
            id = "bell",
            labelAr = "جرس",
            shortAr = "جرس",
            asset = "tone/iqama_bell.ogg",
            slots = setOf(PrayerSoundSlot.ALERT, PrayerSoundSlot.IQAMA),
            licence = CC0,
            licenceUrl = CC0_URL,
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Gong_or_bell_vibrant_(short).ogg",
            attribution = "PDSounds via Wikimedia Commons, CC0 1.0",
            editNote = "Trimmed from 5.6 s to 3.0 s, -2.5 dB, 0.8 s fade out; CC0 allows the change.",
            bytes = 17_030L,
            seconds = 3.0,
        ),
        PrayerSound(
            id = "gong",
            labelAr = "ناقوس غائر",
            shortAr = "ناقوس",
            asset = "tone/gong.ogg",
            slots = setOf(PrayerSoundSlot.ALERT, PrayerSoundSlot.IQAMA),
            licence = CC0,
            licenceUrl = CC0_URL,
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Gong55.ogg",
            attribution = "stephan, Wikimedia Commons, CC0 1.0, after Gong or bell vibrant",
            editNote = "First 4.0 s of a 10.0 s source, +2 dB, 1.0 s fade out, mono 44.1 kHz; CC0 allows the change.",
            bytes = 26_079L,
            seconds = 4.0,
        ),
        PrayerSound(
            id = "calm",
            labelAr = "أذان هادئ",
            shortAr = "هادئ",
            asset = "adhan/beautiful_adhan.ogg",
            slots = setOf(PrayerSoundSlot.ADHAN),
            licence = CC0,
            licenceUrl = CC0_URL,
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Beautiful_adhan.ogg",
            attribution = "Adam-synagda, Wikimedia Commons, CC0 1.0",
            editNote = "Re-encoded to mono 44.1 kHz at vorbis q2 by the build, from the stereo 64 kbit/s original: same recording, same length, a megabyte less in every install.",
            bytes = 790_279L,
            seconds = 154.0,
        ),
        PrayerSound(
            id = "murattal",
            labelAr = "أذان مرتل",
            shortAr = "مرتل",
            asset = "adhan/azan_by.ogg",
            slots = setOf(PrayerSoundSlot.ADHAN),
            licence = "CC BY-SA 4.0",
            licenceUrl = "https://creativecommons.org/licenses/by-sa/4.0/",
            sourceUrl = "https://commons.wikimedia.org/wiki/File:Azan.ogg",
            attribution = "Andrewler, Wikimedia Commons, CC BY-SA 4.0",
            editNote = "Re-encoded to mono 44.1 kHz at vorbis q2 by the build, from the stereo original. The recording is unchanged; the change is noted here because CC BY-SA asks for it.",
            bytes = 941_599L,
            seconds = 183.0,
        ),
    )

    /** The files a picker may offer for [slot], in the order it lists them. */
    fun forSlot(slot: PrayerSoundSlot): List<PrayerSound> = sounds.filter { slot in it.slots }

    /** The sound with this id, or null when nothing ships under it: absent stays absent. */
    fun byId(id: String?): PrayerSound? = sounds.firstOrNull { it.id == id?.trim() }

    /** Whether a file ships and may be used for this slot. */
    fun allows(slot: PrayerSoundSlot, id: String?): Boolean = byId(id)?.let { slot in it.slots } == true

    fun defaultId(slot: PrayerSoundSlot): String = when (slot) {
        PrayerSoundSlot.ALERT -> DEFAULT_ALERT
        PrayerSoundSlot.ADHAN -> DEFAULT_ADHAN
        PrayerSoundSlot.IQAMA -> DEFAULT_IQAMA
    }

    fun default(slot: PrayerSoundSlot): PrayerSound = byId(defaultId(slot))!!

    /** The file that plays for a stored id: his choice when it ships and fits the slot, the slot's default otherwise. */
    fun resolve(slot: PrayerSoundSlot, id: String?): PrayerSound = byId(id)?.takeIf { slot in it.slots } ?: default(slot)

    /** The default file of every slot, so a fresh store is one map and not three constants at each call site. */
    val defaults: Map<PrayerSoundSlot, String> = PrayerSoundSlot.values().associateWith { defaultId(it) }
}
