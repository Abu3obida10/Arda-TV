package com.uobidah.madridtv.screenprayer

import com.uobidah.madridtv.dataprayerweather.AdhanPlanner
import com.uobidah.madridtv.dataprayerweather.AlarmKind
import com.uobidah.madridtv.dataprayerweather.PlannedAlarm
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerAudioCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerClock
import com.uobidah.madridtv.dataprayerweather.of

enum class SettingKind { SWITCH, MINUTES, CHOICE }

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
    const val VOICE = "voice"
    const val LEAD_LABEL = "التنبيه قبل الأذان"
    const val IQAMA_LABEL = "الإقامة بعد الأذان"
    const val VOICE_LABEL = "صوت الأذان"
    const val NEXT_LABEL = "الصلاة القادمة"
    const val OFF_MINUTES = "غير مفعّلة"

    val NAMES: Map<Prayer, String> = linkedMapOf(
        Prayer.FAJR to "الفجر", Prayer.DHUHR to "الظهر", Prayer.ASR to "العصر",
        Prayer.MAGHRIB to "المغرب", Prayer.ISHA to "العشاء",
    )

    fun adhanRowId(p: Prayer): String = "adhan.${p.name}"

    /** "20 دقيقة", or the off word, so the number on screen is the stored number. */
    fun minutesAr(m: Int?): String = m?.let { "$it $MINUTE" } ?: OFF_MINUTES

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
                leadAt != null -> minutesAr(s.leadMinutes) + " · التنبيه " + PrayerClock.clock(leadAt, input.zone)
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
                iqamaAt != null -> minutesAr(s.iqamaMinutes) + " · الإقامة " + PrayerClock.clock(iqamaAt, input.zone)
                else -> minutesAr(s.iqamaMinutes)
            },
            kind = SettingKind.MINUTES, on = s.iqamaMinutes != null,
            valueAr = minutesAr(s.iqamaMinutes), minutes = s.iqamaMinutes,
        )
        // The recording is the row's value and its licence is the row's detail: a bundled file is never unlabelled.
        val voice = PrayerAudioCatalog.byId(s.adhanVoice)
        rows += SettingRow(
            VOICE, VOICE_LABEL,
            detailAr = voice.labelAr + " · " + voice.licence,
            kind = SettingKind.CHOICE, on = true,
            valueAr = voice.labelAr,
        )
        return PrayerSettingsState(
            rows = rows,
            nextAr = next?.let { NAMES.getValue(it.prayer) + " " + PrayerClock.clock(it.at, input.zone) },
        )
    }
}
