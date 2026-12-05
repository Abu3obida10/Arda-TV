package com.uobidah.madridtv.screenprayer

import com.uobidah.madridtv.dataprayerweather.AlarmKind
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerMinuteSlot
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import com.uobidah.madridtv.dataprayerweather.PrayerSound
import com.uobidah.madridtv.dataprayerweather.PrayerSoundCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerSoundSlot

/**
 * The sounds page: three slots, and one level at a time. The level is either the default every prayer follows or one
 * prayer, and every row says which of the two it is showing, because a screen that cannot tell a prayer on its own
 * file from one following the default is how a person ends up with Fajr on the wrong adhan for a month.
 */
data class SoundRow(
    val slot: PrayerSoundSlot,
    val labelAr: String,
    /** The file that will actually play for this slot at the level being shown. */
    val soundId: String,
    val soundAr: String,
    /** The file's licence, so a bundled sound is never unlabelled. */
    val licence: String,
    /** Who made the file, with its licence, as the file's own page credits it. A BY-SA work is never credited to nobody. */
    val attribution: String,
    /** The words for a slot that will not sound at all, or null when it will. Read from the host, never assumed. */
    val silentAr: String?,
    /** "خاص بهذا الوقت", or "يتبع الافتراضي", or the default-level word. */
    val stateAr: String,
    /** This prayer has a file of its own for this slot. Always false at the default level. */
    val own: Boolean,
    val detailAr: String,
)

/**
 * One of the two minute rows at a prayer's own level. Same shape as a sound row: the number in force, whether it is his
 * own or inherited, and the clock that number produces for this prayer, so the value is checked against a time.
 */
data class MinuteRow(
    val slot: PrayerMinuteSlot,
    val labelAr: String,
    val minutes: Int?,
    val valueAr: String,
    val stateAr: String,
    /** This prayer has minutes of its own for this slot, including its own "off". */
    val own: Boolean,
    /** The clock this number produces for this prayer, or null when the alert is off and there is no clock. */
    val clockAr: String?,
    val detailAr: String,
)

/** The open picker: the files this slot may use, and the one in force. */
data class SoundPicker(
    val slot: PrayerSoundSlot,
    val options: List<PrayerSound>,
    val chosenId: String,
    /** The file sounding right now, or null: the chip that is lit is the one being heard, not the one being chosen. */
    val soundingId: String?,
)

data class SoundPageState(
    /** "أصوات التنبيه" at the default level, "إعدادات الفجر" at a prayer's. */
    val titleAr: String,
    val levelAr: String,
    /** What the level means in one line: the default, or a prayer that follows it or has its own. */
    val levelDetailAr: String,
    val rows: List<SoundRow>,
    /** Empty at the default level: the two minute rows there live on the settings page itself. */
    val minutes: List<MinuteRow>,
    val picker: SoundPicker?,
)

object PrayerSoundModel {
    const val DEFAULT_LEVEL = "الافتراضي لكل الصلوات"
    const val FOLLOWS = "يتبع الافتراضي"
    const val OWN = "خاص بهذا الوقت"
    /** Short on purpose: a longer word does not fit a 48dp key, and a squeezed key is a clipped key. */
    const val BACK = "الافتراضي"
    const val CHANGE = "تغيير"
    const val STOP = "إيقاف"
    const val CHOOSE = "اختر صوتاً"
    /** Closing the picker: the way back to the rows without leaving the page. */
    const val DONE = "تم"
    const val PLAYING = "يعمل الآن"
    const val FAILED = "تعذر التشغيل"
    const val BACK_TO_SETTINGS = "رجوع"
    const val DEFAULT_CHIP = "الافتراضي"

    /** The default level's own name, so "الافتراضي" on a chip and the level line are the same words. */
    fun levelAr(p: Prayer?): String = p?.let { "أصوات " + PrayerSettingsModel.NAMES.getValue(it) } ?: DEFAULT_LEVEL

    /**
     * The file's credit in one short line: who made it, then its licence. The site it came from is dropped because a
     * phone row has no room for it, and the author is the part a CC BY-SA licence requires.
     */
    fun creditAr(sound: PrayerSound): String {
        val who = sound.attribution.substringBefore(",").substringBefore(" via ").trim()
        return if (who.isEmpty()) sound.licence else who + PrayerSettingsModel.SEP + sound.licence
    }

    fun rowId(slot: PrayerSoundSlot): String = "sound." + slot.id
    fun changeKey(slot: PrayerSoundSlot): String = rowId(slot) + ".change"
    fun backKey(slot: PrayerSoundSlot): String = rowId(slot) + ".back"
    fun pickKey(slot: PrayerSoundSlot, id: String): String = "pick." + slot.id + "." + id
    const val DONE_KEY = "pick.done"
    fun levelKey(p: Prayer?): String = "level." + (p?.name ?: "default")
    fun minuteRowId(slot: PrayerMinuteSlot): String = "min." + slot.id
    fun minuteKey(slot: PrayerMinuteSlot, key: String): String = minuteRowId(slot) + "." + key
    const val MINUS = "minus"
    const val PLUS = "plus"
    const val BACK_KEY = "back"
    const val NAV_KEY = "nav.sounds"
    const val SETTINGS_KEY = "nav.settings"

    /** The levels the page can show: the default first, then the five prayers in the order the panel always lists them. */
    fun levels(): List<Prayer?> = listOf<Prayer?>(null) + Prayer.values().toList()

    /**
     * The page as it is drawn. [sounding] is what the player is playing right now, so a chip says "playing" only while a
     * sound is actually coming out; [open] is the slot whose picker is open, or null.
     */
    fun build(
        settings: PrayerSettings,
        level: Prayer?,
        open: PrayerSoundSlot?,
        sounding: String? = null,
        /** Whether the iqama alarm will make a sound at all, as the host reports it from the app's own setting. */
        iqamaSound: Boolean = true,
        /** The clock a prayer's alarm of this kind actually holds, from the plan the host was given. */
        clockOf: (Prayer, AlarmKind) -> String? = { _, _ -> null },
    ): SoundPageState {
        val rows = PrayerSoundSlot.values().map { slot ->
            val sound = PrayerSoundCatalog.byId(settings.soundFor(level ?: Prayer.FAJR, slot))
                ?: PrayerSoundCatalog.default(slot)
            val own = level != null && settings.hasOwnSound(level, slot)
            val state = when {
                level == null -> DEFAULT_LEVEL
                own -> OWN
                else -> FOLLOWS
            }
            SoundRow(
                slot = slot,
                labelAr = slot.labelAr,
                soundId = sound.id,
                soundAr = sound.labelAr,
                licence = sound.licence,
                attribution = sound.attribution,
                silentAr = if (slot == PrayerSoundSlot.IQAMA && !iqamaSound) PrayerSettingsModel.IQAMA_SILENT else null,
                stateAr = state,
                own = own,
                // The credit, not only the licence name: a CC BY-SA recording is credited to the person who made it.
                detailAr = sound.labelAr + PrayerSettingsModel.SEP + sound.attribution + PrayerSettingsModel.SEP + state +
                    (if (slot == PrayerSoundSlot.IQAMA && !iqamaSound) PrayerSettingsModel.SEP + PrayerSettingsModel.IQAMA_SILENT else ""),
            )
        }
        // The minutes only exist per prayer here: at the default level they are two rows on the settings page.
        val minutes = if (level == null) emptyList() else PrayerMinuteSlot.values().map { slot ->
            val value = settings.minutesFor(level, slot)
            val own = settings.hasOwnMinutes(level, slot)
            val state = if (own) OWN else FOLLOWS
            val kind = if (slot == PrayerMinuteSlot.ALERT) AlarmKind.PRE_REMINDER else AlarmKind.IQAMA
            val clock = if (value != null) clockOf(level, kind) else null
            MinuteRow(
                slot = slot,
                labelAr = slot.labelAr,
                minutes = value,
                valueAr = PrayerSettingsModel.minutesAr(value),
                stateAr = state,
                own = own,
                clockAr = clock,
                // The clock the number produces, so the value is checked against a time. The row's own label names
                // the alert, so the time needs no second name in front of it.
                detailAr = PrayerSettingsModel.minutesAr(value) + PrayerSettingsModel.SEP + state +
                    (clock?.let { PrayerSettingsModel.SEP + it } ?: ""),
            )
        }
        val picker = open?.let { slot ->
            SoundPicker(
                slot = slot,
                options = PrayerSoundCatalog.forSlot(slot),
                chosenId = settings.soundFor(level ?: Prayer.FAJR, slot),
                soundingId = sounding,
            )
        }
        val detail = when {
            level == null -> "كل صلاة تتبع هذه الأصوات حتى تختار لها غيرها"
            settings.hasAnythingOwn(level) -> OWN
            else -> FOLLOWS
        }
        return SoundPageState(
            titleAr = if (level == null) PrayerSettingsModel.SOUNDS_LABEL else "إعدادات " + PrayerSettingsModel.NAMES.getValue(level),
            levelAr = levelAr(level),
            levelDetailAr = detail,
            rows = rows,
            minutes = minutes,
            picker = picker,
        )
    }
}
