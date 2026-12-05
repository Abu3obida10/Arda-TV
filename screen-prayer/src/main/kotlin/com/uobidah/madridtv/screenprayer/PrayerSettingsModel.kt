package com.uobidah.madridtv.screenprayer

import com.uobidah.madridtv.dataprayerweather.AdhanPlanner
import com.uobidah.madridtv.dataprayerweather.ArabicMinutes
import com.uobidah.madridtv.dataprayerweather.AlarmKind
import com.uobidah.madridtv.dataprayerweather.PlannedAlarm
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerClock
import com.uobidah.madridtv.dataprayerweather.PrayerSoundCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerSoundSlot
import com.uobidah.madridtv.dataprayerweather.of

enum class SettingKind { SWITCH, MINUTES, NAV }

/**
 * One row of the prayer settings panel. [detailAr] is the row's own consequence, printed so a value can be checked
 * against a time instead of trusted: the published clock of a prayer, or the clock the minute value produces.
 */
data class SettingRow(
    val id: String,
    val labelAr: String,
    val detailAr: String?,
    val kind: SettingKind,
    val on: Boolean,
    val valueAr: String,
    val minutes: Int? = null,
)

data class PrayerSettingsState(val rows: List<SettingRow>, val nextAr: String?)

/**
 * The panel's rows, built from the stored settings and the published times. Nothing here is a number the feed did not
 * give: a day that was not read shows "غير متاح" and no clock, never a zero or a guess.
 */
object PrayerSettingsModel {
    const val ON = "مفعّل"
    const val OFF = "متوقف"
    const val ABSENT = "غير متاح"
    const val MINUTE = "دقيقة"
    const val SECOND = "ثانية"
    const val LEAD = "lead"
    const val IQAMA = "iqama"
    /** The row that opens the sounds page: three slots, each with a default and a prayer's own file. */
    const val SOUNDS = "sounds"
    const val LEAD_LABEL = "التنبيه قبل الأذان"
    const val IQAMA_LABEL = "الإقامة بعد الأذان"
    const val SOUNDS_LABEL = "أصوات التنبيه"
    const val SOUNDS_DETAIL = "التنبيه والأذان والإقامة"
    const val SOUNDS_ALL_DEFAULT = "كلها افتراضية"
    const val SOUNDS_CUSTOM = "تخصيص لبعض الصلوات"
    const val IQAMA_SOUND = "بصوت"
    /** One unbreakable unit: a phone row must never split "بلا" from "صوت" across two lines. */
    const val IQAMA_SILENT = "بلا\u00A0صوت"
    /**
     * A separator never ends a wrapped line: the space before it may break, the space after it may not, so a line
     * that wraps carries the item its dot introduces instead of leaving the dot dangling at the end.
     */
    const val SEP = " ·\u00A0"
    const val NEXT_LABEL = "الصلاة القادمة"
    const val OFF_MINUTES = "غير مفعّلة"

    val NAMES: Map<Prayer, String> = linkedMapOf(
        Prayer.FAJR to "الفجر", Prayer.DHUHR to "الظهر", Prayer.ASR to "العصر",
        Prayer.MAGHRIB to "المغرب", Prayer.ISHA to "العشاء",
    )

    fun adhanRowId(p: Prayer): String = "adhan.${p.name}"

    /** "20 دقيقة", or the off word, so the number on screen is the stored number. */
    fun minutesAr(m: Int?): String = m?.let { ArabicMinutes.format(it) } ?: OFF_MINUTES

    /**
     * [plan] is what the binder has just registered with the host. The two minute rows print the clock of the first
     * alarm of their kind in that plan, so a row shows the next alert that will actually ring, never an arithmetic
     * time that has already passed.
     */
    fun build(input: PrayerScreenInput, plan: List<PlannedAlarm>): PrayerSettingsState {
        val s = input.settings
        val next = PrayerClock.next(input.now, input.zone, input.date, input.today, input.yesterday, input.tomorrow)
        val leadAt = plan.firstOrNull { it.kind == AlarmKind.PRE_REMINDER }?.at
        val iqamaAt = plan.firstOrNull { it.kind == AlarmKind.IQAMA }?.at
        val rows = ArrayList<SettingRow>(7)
        rows += SettingRow(
            LEAD, LEAD_LABEL,
            // The number and the clock it produces share one line: the value is checked against a time, not trusted.
            detailAr = when {
                s.leadMinutes == null -> OFF_MINUTES
                leadAt != null -> minutesAr(s.leadMinutes) + SEP + "التنبيه " + PrayerClock.clock(leadAt, input.zone)
                else -> minutesAr(s.leadMinutes)
            },
            kind = SettingKind.MINUTES, on = s.leadMinutes != null,
            valueAr = minutesAr(s.leadMinutes), minutes = s.leadMinutes,
        )
        Prayer.values().forEach { p ->
            val on = s.adhanOn(p)
            val clock = input.today?.let { times -> AdhanPlanner.instantOf(input.date, times.of(p), input.zone) }
                ?.let { PrayerClock.clock(it, input.zone) }
            rows += SettingRow(
                adhanRowId(p), "أذان " + NAMES.getValue(p),
                detailAr = clock ?: ABSENT,
                kind = SettingKind.SWITCH, on = on,
                valueAr = if (on) ON else OFF,
            )
        }
        rows += SettingRow(
            IQAMA, IQAMA_LABEL,
            detailAr = when {
                s.iqamaMinutes == null -> OFF_MINUTES
                // What the iqama will actually do, in words: a delay with a silent alarm must never read as a sound.
                iqamaAt != null -> minutesAr(s.iqamaMinutes) + SEP + "الإقامة " + PrayerClock.clock(iqamaAt, input.zone) +
                    SEP + if (input.iqamaSound) IQAMA_SOUND else IQAMA_SILENT
                else -> minutesAr(s.iqamaMinutes) + SEP + if (input.iqamaSound) IQAMA_SOUND else IQAMA_SILENT
            },
            kind = SettingKind.MINUTES, on = s.iqamaMinutes != null,
            valueAr = minutesAr(s.iqamaMinutes), minutes = s.iqamaMinutes,
        )
        // The three sounds live on their own page. This row names the three files in force and says whether every prayer
        // is still on the defaults, so a panel that has been customised never looks untouched and a panel that has not
        // still says what will play. The words come from the page's own rows, not from a second copy here: a summary that
        // names a sound differently from the row that sets it, or claims a file for an alarm that will not sound, is a
        // second answer to a question the page already answered.
        val page = PrayerSoundModel.build(s, null, null, iqamaSound = input.iqamaSound)
        fun pageSays(slot: PrayerSoundSlot): String {
            val row = page.rows.first { it.slot == slot }
            return row.silentAr ?: row.soundAr
        }
        rows += SettingRow(
            SOUNDS, SOUNDS_LABEL,
            detailAr = "التنبيه " + pageSays(PrayerSoundSlot.ALERT) + SEP + "الأذان " + pageSays(PrayerSoundSlot.ADHAN) +
                SEP + "الإقامة " + pageSays(PrayerSoundSlot.IQAMA) +
                SEP + if (s.overrideCount() == 0) SOUNDS_ALL_DEFAULT else SOUNDS_CUSTOM,
            kind = SettingKind.NAV, on = true,
            valueAr = if (s.overrideCount() == 0) SOUNDS_ALL_DEFAULT else SOUNDS_CUSTOM,
        )
        return PrayerSettingsState(
            rows = rows,
            nextAr = next?.let { NAMES.getValue(it.prayer) + " " + PrayerClock.clock(it.at, input.zone) },
        )
    }
}
