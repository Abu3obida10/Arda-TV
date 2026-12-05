package com.uobidah.madridtv.screenprayer

import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.AlarmKind
import com.uobidah.madridtv.dataprayerweather.MemoryPrayerSettingsStore
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerAlarmSink
import com.uobidah.madridtv.dataprayerweather.PrayerAlertBinder
import com.uobidah.madridtv.dataprayerweather.PrayerClock
import com.uobidah.madridtv.dataprayerweather.PlannedAlarm
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import com.uobidah.madridtv.dataprayerweather.PrayerMinuteSlot
import com.uobidah.madridtv.dataprayerweather.PrayerSoundCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerSoundSlot
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The panel's rows say what the settings do. Each row that owns a time prints the clock its stored value produces, and
 * that clock is the clock the same value schedules, so a row cannot show one time while the alarm fires at another.
 */
class PrayerSettingsPanelTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val date = LocalDate.parse("2026-12-04")
    private val today = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val tomorrow = today.copy(fajr = "05:05")
    private val days = mapOf(date to today, date.plusDays(1) to tomorrow)
    private fun at(h: Int, m: Int): Instant = date.atTime(h, m).atZone(zone).toInstant()
    private fun input(s: PrayerSettings, now: Instant = at(5, 30), t: PrayerTimes? = today, tm: PrayerTimes? = tomorrow, iqamaSound: Boolean = false) =
        PrayerScreenInput(now, zone, date, t, null, tm, s, iqamaSound)

    private class Recorder : PrayerAlarmSink {
        val set = LinkedHashMap<Int, PlannedAlarm>()
        override fun set(alarm: PlannedAlarm) { set[alarm.requestCode] = alarm }
        override fun cancel(requestCode: Int) { set.remove(requestCode) }
    }

    private fun binder(s: PrayerSettings, sink: Recorder = Recorder()) =
        PrayerAlertBinder(MemoryPrayerSettingsStore(s), sink, { at(5, 30) }, zone) { days }

    /** The rows as the panel builds them: the stored settings plus the plan the binder has registered. */
    private fun state(s: PrayerSettings, now: Instant = at(5, 30), t: PrayerTimes? = today, tm: PrayerTimes? = tomorrow): PrayerSettingsState {
        // The plan comes from the days the screen was given: a day nobody read is not planned either.
        val read = if (t == null && tm == null) emptyMap() else days
        val b = PrayerAlertBinder(MemoryPrayerSettingsStore(s), Recorder(), { now }, zone) { read }
        return PrayerSettingsModel.build(input(s, now, t, tm), b.plan())
    }

    @Test fun theRowsAreTheSettingsHeAskedForInOneOrder() {
        val rows = state(PrayerSettings()).rows
        assertEquals(
            listOf("lead") + Prayer.values().map { PrayerSettingsModel.adhanRowId(it) } + listOf("iqama", PrayerSettingsModel.SOUNDS),
            rows.map { it.id },
        )
        assertEquals(8, rows.size)
        assertEquals(SettingKind.MINUTES, rows.first().kind)
        assertEquals(SettingKind.MINUTES, rows.first { it.id == PrayerSettingsModel.IQAMA }.kind)
        // The last row opens the sounds page: three slots with a default each, which is its own screen.
        assertEquals(SettingKind.NAV, rows.last().kind)
        val switches = rows.filter { it.kind == SettingKind.SWITCH }
        assertEquals("five adhan switches", 5, switches.size)
        assertTrue(switches.all { it.on })
    }

    /** The iqama row says what the alarm will do, so a delay with no sound cannot read as a sound. */
    @Test fun theIqamaRowSaysWhetherItWillMakeASound() {
        val silent = state(PrayerSettings()).rows.first { it.id == PrayerSettingsModel.IQAMA }
        assertTrue("the row does not say it is silent", silent.detailAr!!.contains(PrayerSettingsModel.IQAMA_SILENT))
        val loud = PrayerSettingsModel.build(input(PrayerSettings(), iqamaSound = true), binder(PrayerSettings()).plan())
            .rows.first { it.id == PrayerSettingsModel.IQAMA }
        assertTrue("the row does not say it will sound", loud.detailAr!!.contains(PrayerSettingsModel.IQAMA_SOUND))
        assertFalse(loud.detailAr!!.contains(PrayerSettingsModel.IQAMA_SILENT))
    }

    /** The sounds row says whether every prayer is still on the defaults, so a customised panel never looks untouched. */
    @Test fun theSoundsRowSaysWhetherAnythingWasCustomised() {
        val plain = state(PrayerSettings()).rows.first { it.id == PrayerSettingsModel.SOUNDS }
        assertEquals(PrayerSettingsModel.SOUNDS_LABEL, plain.labelAr)
        assertEquals(PrayerSettingsModel.SOUNDS_ALL_DEFAULT, plain.valueAr)
        assertTrue(plain.detailAr!!.contains(PrayerSettingsModel.SOUNDS_ALL_DEFAULT))
        val custom = state(PrayerSettings(soundOverrides = mapOf(Prayer.FAJR to mapOf(PrayerSoundSlot.ADHAN to "murattal"))))
            .rows.first { it.id == PrayerSettingsModel.SOUNDS }
        assertEquals(PrayerSettingsModel.SOUNDS_CUSTOM, custom.valueAr)
        assertTrue(custom.detailAr!!.contains(PrayerSettingsModel.SOUNDS_CUSTOM))
    }

    /** Every sound row names the file and credits it, so a bundled sound is never unlabelled and a BY-SA one is never credited to nobody. */
    @Test fun everySoundRowNamesItsFileAndItsCredit() {
        val page = PrayerSoundModel.build(PrayerSettings(), null, null)
        assertEquals(3, page.rows.size)
        PrayerSoundSlot.values().forEach { slot ->
            val row = page.rows.first { it.slot == slot }
            val sound = PrayerSoundCatalog.resolve(slot, null)
            assertEquals(sound.labelAr, row.soundAr)
            assertEquals(sound.licence, row.licence)
            assertEquals(sound.attribution, row.attribution)
            assertTrue("the credit does not name the licence: '${row.attribution}'", row.attribution.contains(sound.licence))
            assertEquals(sound.labelAr + PrayerSettingsModel.SEP + sound.attribution + PrayerSettingsModel.SEP + PrayerSoundModel.DEFAULT_LEVEL, row.detailAr)
            assertFalse("a default-level row claims to be an override", row.own)
            assertNull("a slot that will sound says it will not: '${row.silentAr}'", row.silentAr)
        }
    }

    /** The summary row prints the page's own words for each sound, so one sound never has two names on one screen. */
    @Test fun theSoundsRowNamesEachSoundTheWayTheSoundsPageNamesIt() {
        val seed = PrayerSettings(soundOverrides = mapOf(Prayer.FAJR to mapOf(PrayerSoundSlot.ADHAN to "murattal")))
        val summary = PrayerSettingsModel.build(input(seed, iqamaSound = true), binder(seed).plan()).rows.first { it.id == PrayerSettingsModel.SOUNDS }
        val page = PrayerSoundModel.build(seed, null, null, iqamaSound = true)
        mapOf(PrayerSoundSlot.ALERT to "التنبيه", PrayerSoundSlot.ADHAN to "الأذان", PrayerSoundSlot.IQAMA to "الإقامة")
            .forEach { (slot, prefix) ->
                val named = page.rows.first { it.slot == slot }.soundAr
                assertEquals("the summary names the ${slot.id} differently from the page", prefix + " " + named, segment(summary.detailAr!!, prefix))
            }
    }

    /**
     * The iqama row says whether the alarm will sound, and the summary is on the same screen: the two can never say
     * different things about the same alarm.
     */
    @Test fun theSoundsRowCannotDisagreeWithTheIqamaRow() {
        val silent = PrayerSettingsModel.build(input(PrayerSettings(), iqamaSound = false), binder(PrayerSettings()).plan())
        val silentIqama = silent.rows.first { it.id == PrayerSettingsModel.IQAMA }
        val silentSummary = silent.rows.first { it.id == PrayerSettingsModel.SOUNDS }
        assertTrue("the iqama row does not say it is silent", silentIqama.detailAr!!.contains(PrayerSettingsModel.IQAMA_SILENT))
        assertEquals("الإقامة " + PrayerSettingsModel.IQAMA_SILENT, segment(silentSummary.detailAr!!, "الإقامة"))
        assertEquals(
            "the sounds page still claims a file for an iqama that will not sound",
            PrayerSettingsModel.IQAMA_SILENT,
            PrayerSoundModel.build(PrayerSettings(), null, null, iqamaSound = false).rows.first { it.slot == PrayerSoundSlot.IQAMA }.silentAr,
        )

        val loud = PrayerSettingsModel.build(input(PrayerSettings(), iqamaSound = true), binder(PrayerSettings()).plan())
        val loudIqama = loud.rows.first { it.id == PrayerSettingsModel.IQAMA }
        val loudSummary = loud.rows.first { it.id == PrayerSettingsModel.SOUNDS }
        assertTrue("the iqama row does not say it will sound", loudIqama.detailAr!!.contains(PrayerSettingsModel.IQAMA_SOUND))
        val named = PrayerSoundModel.build(PrayerSettings(), null, null, iqamaSound = true).rows.first { it.slot == PrayerSoundSlot.IQAMA }.soundAr
        assertEquals("الإقامة " + named, segment(loudSummary.detailAr!!, "الإقامة"))
    }

    /** The short credit is the author and the licence, so a phone row still credits the person who made the file. */
    @Test fun everySoundCreditsItsAuthorAndItsLicenceInOneShortLine() {
        PrayerSoundCatalog.sounds.forEach { sound ->
            val credit = PrayerSoundModel.creditAr(sound)
            assertTrue("the credit does not name the licence: '$credit'", credit.contains(sound.licence))
            assertTrue("the credit names nobody: '$credit'", credit.substringBefore(PrayerSettingsModel.SEP).isNotBlank())
            assertTrue("the credit carries the site a phone row has no room for: '$credit'", !credit.contains("Wikimedia"))
        }
        assertEquals("Andrewler" + PrayerSettingsModel.SEP + "CC BY-SA 4.0", PrayerSoundModel.creditAr(PrayerSoundCatalog.byId("murattal")!!))
    }

    /** The credit on a row is the credit of the file that will play there, never of the other file in the slot. */
    @Test fun theSoundRowCreditsTheFileThatWillActuallyPlay() {
        val own = PrayerSettings(soundOverrides = mapOf(Prayer.FAJR to mapOf(PrayerSoundSlot.ADHAN to "murattal")))
        val chosen = PrayerSoundCatalog.byId("murattal")!!
        val following = PrayerSoundCatalog.byId(PrayerSoundCatalog.DEFAULT_ADHAN)!!
        assertEquals("the two adhan files are not distinct", false, chosen.attribution == following.attribution)

        val fajr = PrayerSoundModel.build(own, Prayer.FAJR, null).rows.first { it.slot == PrayerSoundSlot.ADHAN }
        assertEquals("Fajr's row names another file", chosen.labelAr, fajr.soundAr)
        assertEquals("Fajr's row credits another file", chosen.attribution, fajr.attribution)
        assertTrue("Fajr's row does not print the credit of its own file", fajr.detailAr.contains(chosen.attribution))

        val dhuhr = PrayerSoundModel.build(own, Prayer.DHUHR, null).rows.first { it.slot == PrayerSoundSlot.ADHAN }
        assertEquals("a prayer following the default credits another file", following.attribution, dhuhr.attribution)
        assertTrue("a prayer following the default prints Fajr's file", !dhuhr.detailAr.contains(chosen.attribution))
    }

    /** The piece of a row's detail that belongs to one slot, split the way the row is read. */
    private fun segment(detail: String, prefix: String): String =
        detail.split(PrayerSettingsModel.SEP).firstOrNull { it.startsWith(prefix) } ?: "no '$prefix' in '$detail'"

    /** The level line and the rows say, in words, whether a prayer follows the default or has its own file. */
    @Test fun aPrayersPageSaysWhichFileItIsPlayingAndWhy() {
        val follows = PrayerSoundModel.build(PrayerSettings(), Prayer.DHUHR, null)
        assertEquals("أصوات الظهر", follows.levelAr)
        assertTrue(follows.rows.all { it.stateAr == PrayerSoundModel.FOLLOWS && !it.own })

        val seed = PrayerSettings(soundOverrides = mapOf(Prayer.FAJR to mapOf(PrayerSoundSlot.ADHAN to "murattal")))
        val own = PrayerSoundModel.build(seed, Prayer.FAJR, null)
        val adhan = own.rows.first { it.slot == PrayerSoundSlot.ADHAN }
        assertEquals(PrayerSoundModel.OWN, adhan.stateAr)
        assertEquals("murattal", adhan.soundId)
        assertTrue(adhan.own)
        // The other two slots of the same prayer still follow the default, and say so.
        assertTrue(own.rows.filter { it.slot != PrayerSoundSlot.ADHAN }.all { it.stateAr == PrayerSoundModel.FOLLOWS })
        assertEquals(PrayerSoundModel.OWN, own.levelDetailAr)
    }

    /**
     * A prayer's page carries its own two minute rows, with the number in force, whether it is his own, and the clock it
     * produces. The default level has none: those two rows live on the settings page itself.
     */
    @Test fun aPrayersPageCarriesItsOwnTwoMinuteRows() {
        val follows = PrayerSoundModel.build(PrayerSettings(), Prayer.DHUHR, null) { _, _ -> "11:37 ص" }
        assertEquals("إعدادات الظهر", follows.titleAr)
        assertEquals(2, follows.minutes.size)
        assertEquals(PrayerMinuteSlot.ALERT, follows.minutes[0].slot)
        assertEquals("10 دقائق", follows.minutes[0].valueAr)
        assertEquals(PrayerSoundModel.FOLLOWS, follows.minutes[0].stateAr)
        assertFalse(follows.minutes[0].own)
        assertTrue("the clock is not on the row: ${follows.minutes[0].detailAr}", follows.minutes[0].detailAr.endsWith(PrayerSettingsModel.SEP + "11:37 ص"))
        assertEquals(0, PrayerSoundModel.build(PrayerSettings(), null, null).minutes.size)

        val own = PrayerSettings().withMinutes(Prayer.DHUHR, PrayerMinuteSlot.IQAMA, 15)
        val mine = PrayerSoundModel.build(own, Prayer.DHUHR, null)
        assertEquals("15 دقيقة", mine.minutes[1].valueAr)
        assertEquals(PrayerSoundModel.OWN, mine.minutes[1].stateAr)
        assertTrue(mine.minutes[1].own)

        // His own "off" is his own state, not the default it would otherwise follow.
        val off = PrayerSettings().withMinutes(Prayer.DHUHR, PrayerMinuteSlot.IQAMA, null)
        val silent = PrayerSoundModel.build(off, Prayer.DHUHR, null)
        assertEquals(PrayerSettingsModel.OFF_MINUTES, silent.minutes[1].valueAr)
        assertEquals(PrayerSoundModel.OWN, silent.minutes[1].stateAr)
        assertEquals(PrayerSoundModel.FOLLOWS, silent.minutes[0].stateAr)
    }

    /** The picker lists exactly the files the slot may play, and marks the one in force. */
    @Test fun thePickerOffersTheSlotsFilesAndMarksTheOneInForce() {
        val seed = PrayerSettings(alertSound = "bell")
        val page = PrayerSoundModel.build(seed, null, PrayerSoundSlot.ALERT)
        val picker = page.picker!!
        assertEquals(PrayerSoundSlot.ALERT, picker.slot)
        assertEquals(PrayerSoundCatalog.forSlot(PrayerSoundSlot.ALERT).map { it.id }, picker.options.map { it.id })
        assertEquals("bell", picker.chosenId)
        assertTrue("an adhan is offered for the alert", picker.options.none { PrayerSoundSlot.ADHAN in it.slots })
        assertNull(PrayerSoundModel.build(seed, null, null).picker)
    }

    @Test fun theLeadRowPrintsTheAlarmItProduces() {
        val s = PrayerSettings(leadMinutes = 20)
        val row = state(s).rows.first()
        assertEquals("20 دقيقة" + PrayerSettingsModel.SEP + "التنبيه 11:27 ص", row.detailAr)
        assertEquals("20 دقيقة", row.valueAr)
        val b = binder(s).also { it.refresh() }
        assertEquals("11:27 ص", PrayerClock.clock(b.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.at, zone))
    }

    @Test fun theIqamaRowPrintsTheAlarmItProduces() {
        val s = PrayerSettings(iqamaMinutes = 10)
        val row = state(s).rows.first { it.id == PrayerSettingsModel.IQAMA }
        assertEquals("10 دقائق" + PrayerSettingsModel.SEP + "الإقامة 11:57 ص" + PrayerSettingsModel.SEP + PrayerSettingsModel.IQAMA_SILENT, row.detailAr)
        val b = binder(s).also { it.refresh() }
        assertEquals("11:57 ص", PrayerClock.clock(b.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.at, zone))
    }

    @Test fun everyAdhanRowPrintsItsPublishedClockAndItsOwnSwitch() {
        val s = PrayerSettings(adhanOff = setOf(Prayer.ASR))
        val rows = state(s).rows
        fun row(p: Prayer) = rows.first { it.id == PrayerSettingsModel.adhanRowId(p) }
        assertEquals("5:04 ص", row(Prayer.FAJR).detailAr)
        assertEquals("2:41 م", row(Prayer.ASR).detailAr)
        assertEquals(PrayerSettingsModel.ON, row(Prayer.FAJR).valueAr)
        assertEquals(PrayerSettingsModel.OFF, row(Prayer.ASR).valueAr)
        assertFalse(row(Prayer.ASR).on)
        assertEquals("أذان العصر", row(Prayer.ASR).labelAr)
    }

    @Test fun theOffWordReplacesTheNumberAndNoTimeIsClaimed() {
        val rows = state(PrayerSettings(leadMinutes = null, iqamaMinutes = null)).rows
        assertEquals(PrayerSettingsModel.OFF_MINUTES, rows.first().valueAr)
        assertEquals(PrayerSettingsModel.OFF_MINUTES, rows.first().detailAr)
        assertEquals(PrayerSettingsModel.OFF_MINUTES, rows.first { it.id == PrayerSettingsModel.IQAMA }.detailAr)
        assertFalse(rows.first().on)
    }

    @Test fun aDayThatWasNotReadIsAbsentAndNeverAZero() {
        val st = state(PrayerSettings(), t = null, tm = null)
        assertTrue(st.rows.drop(1).drop(5).dropLast(2).all { it.detailAr == PrayerSettingsModel.ABSENT })
        assertNull(st.nextAr)
        assertEquals("10 دقائق", st.rows.first().detailAr)
        assertEquals("5 دقائق" + PrayerSettingsModel.SEP + PrayerSettingsModel.IQAMA_SILENT, st.rows.first { it.id == PrayerSettingsModel.IQAMA }.detailAr)
    }

    @Test fun theHeaderNamesTheSamePrayerTheAlarmIsFor() {
        val st = state(PrayerSettings())
        assertEquals("الظهر 11:47 ص", st.nextAr)
        val b = binder(PrayerSettings()).also { it.refresh() }
        val next = b.lastPlan.filter { it.kind == AlarmKind.ADHAN }.minByOrNull { it.at }!!
        assertEquals(Prayer.DHUHR, next.prayer)
        assertEquals("11:47 ص", PrayerClock.clock(next.at, zone))
    }
}
