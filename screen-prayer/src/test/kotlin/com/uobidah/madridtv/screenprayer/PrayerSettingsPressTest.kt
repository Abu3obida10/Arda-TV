package com.uobidah.madridtv.screenprayer

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.AlarmKind
import com.uobidah.madridtv.dataprayerweather.MemoryPrayerSettingsStore
import com.uobidah.madridtv.dataprayerweather.PlannedAlarm
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerAlarmSink
import com.uobidah.madridtv.dataprayerweather.PrayerAlertBinder
import com.uobidah.madridtv.dataprayerweather.PrayerMinuteSlot
import com.uobidah.madridtv.dataprayerweather.PrayerSoundCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerSoundSlot
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import com.uobidah.madridtv.dataprayerweather.of
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every control on the panel is pressed here, and every press has to change three things at once: the stored value,
 * the word or number the row shows, and the alarm the host holds. A control that draws but schedules nothing fails.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class PrayerSettingsPressTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val date = LocalDate.parse("2026-12-04")
    private val today = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val tomorrow = today.copy(fajr = "05:05")
    private val days = mapOf(date to today, date.plusDays(1) to tomorrow)
    private val now: Instant = date.atTime(5, 30).atZone(zone).toInstant()

    private class Recorder : PrayerAlarmSink {
        val set = LinkedHashMap<Int, PlannedAlarm>()
        val cancelled = LinkedHashSet<Int>()
        override fun set(alarm: PlannedAlarm) { set[alarm.requestCode] = alarm }
        override fun cancel(requestCode: Int) { cancelled += requestCode; set.remove(requestCode) }
    }

    /** The player the panel is given: records what was asked for, and answers what the test says a file does. */
    private class FakePlayer(var succeeds: Boolean = true) : AdhanPlayer {
        val played = ArrayList<String?>()
        var stops = 0
        private var current: String? = null
        override var onStateChanged: (() -> Unit)? = null
        override fun play(context: android.content.Context, id: String?): Boolean {
            played += id
            current = if (succeeds) id else null
            return succeeds
        }
        override fun stop() { stops++; current = null }
        override fun playing(): String? = current
    }

    private val sink = Recorder()
    private val player = FakePlayer()
    private lateinit var store: MemoryPrayerSettingsStore
    private lateinit var binder: PrayerAlertBinder
    private lateinit var panel: PrayerSettingsPanel

    private fun at(h: Int, m: Int) = date.atTime(h, m).atZone(zone).toInstant()

    private fun open(seed: PrayerSettings = PrayerSettings()) {
        store = MemoryPrayerSettingsStore(seed)
        binder = PrayerAlertBinder(store, sink, { now }, zone) { days }
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        panel = PrayerSettingsPanel(act, binder, PrayerScreenInput(now, zone, date, today, null, tomorrow, seed), player = player)
        act.setContentView(panel)
        idle()
        layout()
        binder.refresh()
    }

    private fun idle() = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

    private fun layout() {
        panel.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        panel.layout(0, 0, 1280, 720)
    }

    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)
    private fun control(tag: Any): View = all(panel).first { it.tag == tag }
    private fun press(tag: Any) { control(tag).performClick(); idle(); layout() }
    private fun controlOrNull(tag: Any): View? = all(panel).firstOrNull { it.tag == tag }

    /** The sounds page, at the default level or at one prayer's own. */
    private fun soundsPage(seed: PrayerSettings = PrayerSettings(), level: Prayer? = null) {
        open(seed)
        panel.showSounds(level)
        idle()
        layout()
    }
    private fun texts(): List<String> = all(panel).filterIsInstance<TextView>().map { it.text.toString() }
    private fun shows(s: String) = texts().any { it == s }

    /** A word inside a row's own sentence: a state word lives in the detail line, not on a line of its own. */
    private fun showsPart(s: String) = texts().any { it.contains(s) }

    @Test fun everyAdhanSwitchPressedFlipsItsValueAndItsAlarm() {
        open()
        var presses = 0
        Prayer.values().forEach { p ->
            val row = control(PrayerSettingsModel.adhanRowId(p))
            assertTrue("the row for $p is not a focus stop", row.isFocusable)
            press(PrayerSettingsModel.adhanRowId(p))
            assertFalse("$p is still on after its press", store.read().adhanOn(p))
            assertNull("the adhan of $p is still scheduled", binder.alarmAt(p, AlarmKind.ADHAN))
            assertTrue("the row does not say متوقف for $p", shows(PrayerSettingsModel.OFF))
            press(PrayerSettingsModel.adhanRowId(p))
            assertTrue("$p did not come back on", store.read().adhanOn(p))
            assertTrue("the adhan of $p is not scheduled again", binder.alarmAt(p, AlarmKind.ADHAN) != null)
            presses += 2
        }
        assertEquals("not every adhan switch was pressed", 10, presses)
        assertTrue("the other prayers must keep their alarms", binder.alarmAt(Prayer.DHUHR, AlarmKind.ADHAN) != null)
    }

    @Test fun theLeadStepPressesStoreTheValueAndMoveTheReminder() {
        open()
        assertEquals("his default ten minutes", at(11, 37), binder.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.at)
        press(PrayerSettingsModel.LEAD + ".plus")
        assertEquals(15, store.read().leadMinutes)
        assertEquals("the reminder did not move", at(11, 32), binder.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.at)
        assertTrue("the row does not show the new value", shows("15 دقيقة" + PrayerSettingsModel.SEP + "التنبيه 11:32 ص"))

        press(PrayerSettingsModel.LEAD + ".minus")
        press(PrayerSettingsModel.LEAD + ".minus")
        assertEquals(5, store.read().leadMinutes)
        assertEquals(at(11, 42), binder.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.at)
        assertTrue(shows("5 دقائق" + PrayerSettingsModel.SEP + "التنبيه 11:42 ص"))
    }

    @Test fun steppingTheLeadToZeroTurnsItOffAndCancelsItsAlarm() {
        open(PrayerSettings(leadMinutes = 5))
        val code = binder.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.requestCode
        press(PrayerSettingsModel.LEAD + ".minus")
        assertNull(store.read().leadMinutes)
        assertNull(binder.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER))
        assertTrue("the reminder alarm was not cancelled", sink.cancelled.contains(code))
        assertTrue("the row does not say it is off", shows(PrayerSettingsModel.OFF_MINUTES))
    }

    @Test fun theIqamaStepPressesAddAndRemoveItsAlarm() {
        open()
        assertEquals("his default five minutes", at(11, 52), binder.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.at)
        assertTrue(shows("5 دقائق" + PrayerSettingsModel.SEP + "الإقامة 11:52 ص" + PrayerSettingsModel.SEP + PrayerSettingsModel.IQAMA_SILENT))
        press(PrayerSettingsModel.IQAMA + ".plus")
        assertEquals(10, store.read().iqamaMinutes)
        assertEquals(at(11, 57), binder.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.at)
        assertTrue(shows("10 دقائق" + PrayerSettingsModel.SEP + "الإقامة 11:57 ص" + PrayerSettingsModel.SEP + PrayerSettingsModel.IQAMA_SILENT))
        press(PrayerSettingsModel.IQAMA + ".minus")
        press(PrayerSettingsModel.IQAMA + ".minus")
        assertNull(store.read().iqamaMinutes)
        assertNull(binder.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA))
        assertTrue(shows(PrayerSettingsModel.OFF_MINUTES))
    }

    /**
     * The minutes he sets on the panel reach the planner for every prayer, through the store the app's alarm side has to
     * read. A planner reading any other store would leave these alarms at the old numbers while the rows showed the new
     * ones, which is the shape of the bug this test exists to catch.
     */
    @Test fun theMinutesHeSetsReachThePlannerForAllFivePrayers() {
        // Before Fajr, so all five prayers of the day are still ahead and every one of them can be planned.
        val early = date.atTime(4, 0).atZone(zone).toInstant()
        val real = com.uobidah.madridtv.dataprayerweather.PrefsPrayerSettingsStore(org.robolectric.RuntimeEnvironment.getApplication())
        real.write(PrayerSettings(leadMinutes = 10, iqamaMinutes = 5))
        val recorded = Recorder()
        binder = PrayerAlertBinder(real, recorded, { early }, zone) { days }
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        panel = PrayerSettingsPanel(act, binder, PrayerScreenInput(early, zone, date, today, null, tomorrow, real.read()), player = player)
        act.setContentView(panel)
        idle()
        layout()
        binder.refresh()
        // His presses, not a store write: two steps up on the lead, one on the iqama.
        press(PrayerSettingsModel.LEAD + ".plus")
        press(PrayerSettingsModel.LEAD + ".plus")
        press(PrayerSettingsModel.IQAMA + ".plus")
        assertEquals(20, real.read().leadMinutes)
        assertEquals(10, real.read().iqamaMinutes)
        for (p in Prayer.values()) {
            val clock = date.atTime(java.time.LocalTime.parse(today.of(p))).atZone(zone).toInstant()
            val pre = recorded.set.values.firstOrNull { it.prayer == p && it.kind == AlarmKind.PRE_REMINDER }
            val iqama = recorded.set.values.firstOrNull { it.prayer == p && it.kind == AlarmKind.IQAMA }
            assertEquals("$p has no pre-adhan alarm at lead 20", clock.minusSeconds(20 * 60), pre?.at)
            assertEquals("$p has no iqama alarm at 10", clock.plusSeconds(10 * 60), iqama?.at)
        }
    }

    /**
     * The negative of the test above, so it cannot pass for the wrong reason. The panel writes one store; a second store
     * it has never touched is planned from, and that plan must carry the second store's own numbers. If the planner
     * carried his presses into a store the panel never wrote, the pair would pass on nothing.
     */
    @Test fun aStoreThePanelDidNotWriteDoesNotCarryHisMinutes() {
        val early = date.atTime(4, 0).atZone(zone).toInstant()
        val written = com.uobidah.madridtv.dataprayerweather.PrefsPrayerSettingsStore(org.robolectric.RuntimeEnvironment.getApplication())
        written.write(PrayerSettings(leadMinutes = 10, iqamaMinutes = 5))
        binder = PrayerAlertBinder(written, Recorder(), { early }, zone) { days }
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        panel = PrayerSettingsPanel(act, binder, PrayerScreenInput(early, zone, date, today, null, tomorrow, written.read()), player = player)
        act.setContentView(panel)
        idle()
        layout()
        binder.refresh()
        press(PrayerSettingsModel.LEAD + ".plus")
        press(PrayerSettingsModel.LEAD + ".plus")
        press(PrayerSettingsModel.IQAMA + ".plus")
        assertEquals(20, written.read().leadMinutes)
        assertEquals(10, written.read().iqamaMinutes)

        // A store the panel has never written, holding its own numbers, planned by its own binder.
        val untouched = MemoryPrayerSettingsStore(PrayerSettings(leadMinutes = 5, iqamaMinutes = 15))
        val elsewhere = Recorder()
        val other = PrayerAlertBinder(untouched, elsewhere, { early }, zone) { days }
        other.refresh()
        for (p in Prayer.values()) {
            val clock = date.atTime(java.time.LocalTime.parse(today.of(p))).atZone(zone).toInstant()
            val pre = elsewhere.set.values.firstOrNull { it.prayer == p && it.kind == AlarmKind.PRE_REMINDER }
            val iqama = elsewhere.set.values.firstOrNull { it.prayer == p && it.kind == AlarmKind.IQAMA }
            assertEquals("$p was planned from the panel's store, not its own", clock.minusSeconds(5 * 60), pre?.at)
            assertEquals("$p was planned from the panel's store, not its own", clock.plusSeconds(15 * 60), iqama?.at)
            assertNotEquals("$p carried his 20 minute lead into a store the panel never wrote", clock.minusSeconds(20 * 60), pre?.at)
            assertNotEquals("$p carried his 10 minute iqama into a store the panel never wrote", clock.plusSeconds(10 * 60), iqama?.at)
        }
        assertEquals("the store the panel did write still holds his presses", 20, written.read().leadMinutes)
    }

    /** A value stored before the screen exists still reaches the screen and the alarm clock: nothing lives in the view. */
    @Test fun aValueStoredBeforeTheScreenOpensDrivesBothTheRowAndTheAlarm() {
        open(PrayerSettings(adhanOff = setOf(Prayer.MAGHRIB), leadMinutes = 30, iqamaMinutes = 15))
        assertTrue(shows("30 دقيقة" + PrayerSettingsModel.SEP + "التنبيه 11:17 ص"))

        assertTrue(shows("15 دقيقة" + PrayerSettingsModel.SEP + "الإقامة 12:02 م" + PrayerSettingsModel.SEP + PrayerSettingsModel.IQAMA_SILENT))
        assertEquals(at(11, 17), binder.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.at)
        assertEquals(at(12, 2), binder.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.at)
        assertNull("a stored switch did not reach the alarms", binder.alarmAt(Prayer.MAGHRIB, AlarmKind.ADHAN))
        assertEquals(PrayerSettingsModel.OFF, control(PrayerSettingsModel.adhanRowId(Prayer.MAGHRIB)).let { r ->
            all(r).filterIsInstance<TextView>().first { it.tag == "value" }.text.toString()
        })
    }

    /**
     * The default every prayer follows: one choice at the default level moves all five adhans at once, and the plan is
     * where it is proved. A row that changed while the alarm kept the old file is the bug this page exists to prevent.
     */
    @Test fun choosingASoundAtTheDefaultLevelMovesAllFivePrayers() {
        soundsPage()
        press(PrayerSoundModel.changeKey(PrayerSoundSlot.ADHAN))
        press(PrayerSoundModel.pickKey(PrayerSoundSlot.ADHAN, "murattal"))
        assertEquals("murattal", store.read().adhanVoice)
        press(PrayerSoundModel.DONE_KEY)
        Prayer.values().forEach { p ->
            assertEquals("$p is not on the recording he chose", "murattal", binder.alarmAt(p, AlarmKind.ADHAN)?.sound)
        }
        assertTrue("the row does not name the recording", showsPart("أذان مرتل"))
        assertTrue("the row does not say it is the default every prayer follows", showsPart(PrayerSoundModel.DEFAULT_LEVEL))
    }

    /** A prayer's own file: that prayer moves, the other four and the default do not. */
    @Test fun choosingASoundForOnePrayerLeavesTheOtherFourAndTheDefaultAlone() {
        soundsPage(level = Prayer.FAJR)
        press(PrayerSoundModel.changeKey(PrayerSoundSlot.ADHAN))
        press(PrayerSoundModel.pickKey(PrayerSoundSlot.ADHAN, "murattal"))
        assertEquals("murattal", store.read().soundFor(Prayer.FAJR, PrayerSoundSlot.ADHAN))
        press(PrayerSoundModel.DONE_KEY)
        assertEquals("the default moved with him", PrayerSoundCatalog.DEFAULT_ADHAN, store.read().adhanVoice)
        assertEquals("murattal", binder.alarmAt(Prayer.FAJR, AlarmKind.ADHAN)?.sound)
        listOf(Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA).forEach {
            assertEquals("$it followed Fajr", PrayerSoundCatalog.DEFAULT_ADHAN, binder.alarmAt(it, AlarmKind.ADHAN)?.sound)
        }
        assertTrue("the row does not say it is his own", showsPart(PrayerSoundModel.OWN))
        assertTrue("there is no way back", controlOrNull(PrayerSoundModel.backKey(PrayerSoundSlot.ADHAN)) != null)
    }

    /** A prayer on the default says so, and names the file it is inheriting rather than showing nothing. */
    @Test fun aPrayerThatFollowsTheDefaultSaysSoAndShowsTheInheritedFile() {
        soundsPage(level = Prayer.DHUHR)
        assertTrue("the row does not say it follows the default", showsPart(PrayerSoundModel.FOLLOWS))
        assertTrue("the inherited recording is not named", showsPart("أذان هادئ"))
        assertNull("there is a way back on a prayer that never left", controlOrNull(PrayerSoundModel.backKey(PrayerSoundSlot.ADHAN)))
    }

    /** The way back removes the override and moves the alarm with it, in the same press. */
    @Test fun theWayBackPutsThePrayerOnTheDefaultAndMovesItsAlarmBack() {
        val seed = PrayerSettings(soundOverrides = mapOf(Prayer.MAGHRIB to mapOf(PrayerSoundSlot.ADHAN to "murattal")))
        soundsPage(seed, level = Prayer.MAGHRIB)
        assertEquals("murattal", binder.alarmAt(Prayer.MAGHRIB, AlarmKind.ADHAN)?.sound)
        press(PrayerSoundModel.backKey(PrayerSoundSlot.ADHAN))
        assertFalse("the override is still stored", store.read().hasOwnSound(Prayer.MAGHRIB, PrayerSoundSlot.ADHAN))
        assertEquals(PrayerSoundCatalog.DEFAULT_ADHAN, binder.alarmAt(Prayer.MAGHRIB, AlarmKind.ADHAN)?.sound)
        assertTrue(showsPart(PrayerSoundModel.FOLLOWS))
    }

    /**
     * The picker is a page of its own, with the slot it is choosing for on its line, and two ways out: the key that
     * opened it, and its own done key. A picker that only ever opens is a page he cannot leave.
     */
    @Test fun thePickerIsItsOwnPageAndClosesOnItsOwnKeys() {
        soundsPage(level = Prayer.FAJR)
        assertTrue(controlOrNull(PrayerSoundModel.minuteRowId(PrayerMinuteSlot.ALERT)) != null)
        press(PrayerSoundModel.changeKey(PrayerSoundSlot.ADHAN))
        // Only the row he pressed gives its place to the picker: the rows above and below it stay where they were.
        assertNull("the row he pressed is drawn as well as its own picker", controlOrNull(PrayerSoundModel.rowId(PrayerSoundSlot.ADHAN)))
        assertTrue("a minute row above the picker went blank", controlOrNull(PrayerSoundModel.minuteRowId(PrayerMinuteSlot.ALERT))?.isShown == true)
        assertTrue("a sound row the picker does not cover went blank", controlOrNull(PrayerSoundModel.changeKey(PrayerSoundSlot.IQAMA))?.isShown == true)
        assertTrue("the picker does not say which slot it is for", showsPart(PrayerSoundSlot.ADHAN.labelAr))
        assertTrue("the picker does not name the file in force", showsPart("أذان هادئ"))
        press(PrayerSoundModel.DONE_KEY)
        assertTrue("the rows did not come back", controlOrNull(PrayerSoundModel.rowId(PrayerSoundSlot.ADHAN)) != null)
        assertTrue(controlOrNull(PrayerSoundModel.minuteRowId(PrayerMinuteSlot.ALERT)) != null)
        press(PrayerSoundModel.changeKey(PrayerSoundSlot.IQAMA))
        assertNull("the row he pressed is drawn as well as its own picker", controlOrNull(PrayerSoundModel.rowId(PrayerSoundSlot.IQAMA)))
        assertTrue(controlOrNull(PrayerSoundModel.pickKey(PrayerSoundSlot.IQAMA, "bell")) != null)
        press(PrayerSoundModel.DONE_KEY)
        assertTrue("the done key did not bring the rows back", controlOrNull(PrayerSoundModel.rowId(PrayerSoundSlot.IQAMA)) != null)
    }

    /**
     * The rule the open picker has to keep, measured rather than assumed: a row draws and stays in the focus order
     * unless the picker's own rectangle covers it. Opening the picker on the adhan leaves وقت التنبيه, وقت الإقامة and
     * التنبيه قبل الأذان on screen, readable and focusable. A height-only test passes on the broken page, because the
     * broken page kept every row's space and drew none of them.
     */
    @Test fun everyRowThePickerDoesNotCoverIsStillDrawnAndFocusable() {
        soundsPage(level = Prayer.MAGHRIB)
        press(PrayerSoundModel.changeKey(PrayerSoundSlot.ADHAN))
        val pick = controlOrNull(PrayerSoundSlot.ADHAN.id + ".pick")
        assertTrue("the picker is not on the page", pick != null)
        val pickTop = pick!!.top
        val pickBottom = pick.bottom
        val tags = listOf(
            PrayerSoundModel.minuteRowId(PrayerMinuteSlot.ALERT),
            PrayerSoundModel.minuteRowId(PrayerMinuteSlot.IQAMA),
            PrayerSoundModel.rowId(PrayerSoundSlot.ALERT),
            PrayerSoundModel.rowId(PrayerSoundSlot.ADHAN),
            PrayerSoundModel.rowId(PrayerSoundSlot.IQAMA),
        )
        var uncovered = 0
        tags.forEach { tag ->
            val row = controlOrNull(tag) ?: return@forEach
            val covered = row.top < pickBottom && row.bottom > pickTop
            if (covered) return@forEach
            uncovered++
            assertTrue("the row $tag is not drawn though the picker does not cover it", row.isShown)
            val keys = all(row).filter { it.isFocusable && it.isClickable }
            assertTrue("the row $tag is drawn but holds no focus stop", keys.isNotEmpty())
            assertTrue("a key of the row $tag is not in the focus order", keys.all { it.isShown })
        }
        assertTrue("the picker covers more than the row it took the place of", uncovered >= 4)
        assertTrue("the alert time row is not on the page", showsPart(PrayerMinuteSlot.ALERT.labelAr))
        assertTrue("the iqama time row is not on the page", showsPart(PrayerMinuteSlot.IQAMA.labelAr))
        assertTrue("the pre-adhan sound row is not on the page", showsPart(PrayerSoundSlot.ALERT.labelAr))
    }

    /**
     * Opening the picker must not change the shape of the page. The card keeps the height it had, and the picker sits
     * at the top the row he pressed had, so the key he pressed stays under his eyes instead of the page jumping.
     */
    @Test fun thePickerKeepsTheFrameThePageHad() {
        soundsPage(level = Prayer.MAGHRIB)
        val card = all(panel).first { it.javaClass.simpleName == "CardView" }
        val before = card.height
        val rowTop = controlOrNull(PrayerSoundModel.rowId(PrayerSoundSlot.ADHAN))!!.top
        press(PrayerSoundModel.changeKey(PrayerSoundSlot.ADHAN))
        assertEquals("the page changed height when the picker opened", before, card.height)
        val pick = controlOrNull(PrayerSoundSlot.ADHAN.id + ".pick")
        assertTrue("the picker is not on the page", pick != null)
        assertEquals("the picker is not where the row he pressed was", rowTop, pick!!.top)
    }

    /** The iqama is never offered an adhan: the picker lists only the files the slot may play. */
    @Test fun theIqamaPickerNeverOffersAnAdhan() {
        soundsPage()
        press(PrayerSoundModel.changeKey(PrayerSoundSlot.IQAMA))
        PrayerSoundCatalog.forSlot(PrayerSoundSlot.ADHAN).forEach { a ->
            assertNull("the iqama picker offers the adhan " + a.id, controlOrNull(PrayerSoundModel.pickKey(PrayerSoundSlot.IQAMA, a.id)))
        }
        PrayerSoundCatalog.forSlot(PrayerSoundSlot.IQAMA).forEach { sound ->
            assertTrue("the iqama picker is missing " + sound.id, controlOrNull(PrayerSoundModel.pickKey(PrayerSoundSlot.IQAMA, sound.id)) != null)
        }
    }

    /** Choosing the file the default already plays puts the prayer back on the default, not on a second word for it. */
    @Test fun choosingTheDefaultFileAtAPrayersLevelPutsItBackOnTheDefault() {
        soundsPage(level = Prayer.ISHA)
        press(PrayerSoundModel.changeKey(PrayerSoundSlot.ADHAN))
        press(PrayerSoundModel.pickKey(PrayerSoundSlot.ADHAN, PrayerSoundCatalog.DEFAULT_ADHAN))
        assertFalse("an override equal to the default was stored", store.read().hasOwnSound(Prayer.ISHA, PrayerSoundSlot.ADHAN))
        press(PrayerSoundModel.DONE_KEY)
        assertTrue(showsPart(PrayerSoundModel.FOLLOWS))
    }

    /** A press on a sound chooses it and plays it through the player the alarm uses, and the row says what happened. */
    @Test fun aChosenSoundPlaysAndTheRowSaysItIsSounding() {
        soundsPage()
        press(PrayerSoundModel.changeKey(PrayerSoundSlot.ALERT))
        press(PrayerSoundModel.pickKey(PrayerSoundSlot.ALERT, "bell"))
        assertEquals(listOf<String?>("bell"), player.played)
        assertEquals("bell", store.read().alertSound)
        assertTrue("the row does not say it is sounding", showsPart(PrayerSoundModel.PLAYING))
        press("voice.stop")
        assertEquals(1, player.stops)
        assertFalse("the row still says it is sounding", showsPart(PrayerSoundModel.PLAYING))
    }

    /** When the file will not open the row says so: a failed preview never looks like a sound. */
    @Test fun aPreviewThatCannotPlaySaysSo() {
        player.succeeds = false
        soundsPage()
        press(PrayerSoundModel.changeKey(PrayerSoundSlot.ALERT))
        press(PrayerSoundModel.pickKey(PrayerSoundSlot.ALERT, "bell"))
        assertEquals(listOf<String?>("bell"), player.played)
        assertTrue("the failure is not on the screen", showsPart(PrayerSoundModel.FAILED))
        assertFalse("a failed preview claimed to be playing", showsPart(PrayerSoundModel.PLAYING))
        assertEquals("the choice is still stored", "bell", store.read().alertSound)
    }

    /**
     * A prayer's own alert minutes, the same shape as its own sound: that prayer's alarm moves, the other four and the
     * default do not, and the row prints the clock his number produces for this prayer.
     */
    @Test fun aPrayerCanHaveItsOwnMinutesAndOnlyThatPrayerMoves() {
        soundsPage(level = Prayer.MAGHRIB)
        press(PrayerSoundModel.minuteKey(PrayerMinuteSlot.ALERT, PrayerSoundModel.PLUS))
        press(PrayerSoundModel.minuteKey(PrayerMinuteSlot.ALERT, PrayerSoundModel.PLUS))
        assertEquals(20, store.read().minutesFor(Prayer.MAGHRIB, PrayerMinuteSlot.ALERT))
        assertEquals("the default moved with him", 10, store.read().leadMinutes)
        assertEquals("his own number did not reach the alarm", at(16, 40), binder.alarmAt(Prayer.MAGHRIB, AlarmKind.PRE_REMINDER)?.at)
        assertEquals("another prayer moved", at(11, 37), binder.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)?.at)
        assertTrue(showsPart(PrayerSoundModel.OWN))
        assertTrue("the clock his own number produces is not on the row", showsPart("4:40 م"))
    }

    /** The way back on the minutes removes the override and moves the alarm back in the same press. */
    @Test fun theWayBackOnMinutesRemovesTheOverrideAndMovesTheAlarmBack() {
        val seed = PrayerSettings(minuteOverrides = mapOf(Prayer.MAGHRIB to mapOf(PrayerMinuteSlot.ALERT to 20)))
        soundsPage(seed, level = Prayer.MAGHRIB)
        assertEquals(at(16, 40), binder.alarmAt(Prayer.MAGHRIB, AlarmKind.PRE_REMINDER)?.at)
        press(PrayerSoundModel.minuteKey(PrayerMinuteSlot.ALERT, PrayerSoundModel.BACK_KEY))
        assertFalse("the override is still stored", store.read().hasOwnMinutes(Prayer.MAGHRIB, PrayerMinuteSlot.ALERT))
        assertEquals("the alarm did not move back", at(16, 50), binder.alarmAt(Prayer.MAGHRIB, AlarmKind.PRE_REMINDER)?.at)
        assertTrue(showsPart(PrayerSoundModel.FOLLOWS))
    }

    /** Stepping one prayer's iqama to off switches off that prayer alone, and off is stored as his own state. */
    @Test fun steppingAPrayersIqamaToOffCancelsOnlyItsIqama() {
        soundsPage(level = Prayer.MAGHRIB)
        press(PrayerSoundModel.minuteKey(PrayerMinuteSlot.IQAMA, PrayerSoundModel.MINUS))
        assertNull(store.read().minutesFor(Prayer.MAGHRIB, PrayerMinuteSlot.IQAMA))
        assertTrue("his own off was not stored as his own", store.read().hasOwnMinutes(Prayer.MAGHRIB, PrayerMinuteSlot.IQAMA))
        assertNull("the iqama of المغرب is still scheduled", binder.alarmAt(Prayer.MAGHRIB, AlarmKind.IQAMA))
        assertEquals("another prayer's iqama went with it", at(11, 52), binder.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)?.at)
        assertEquals("the default moved", 5, store.read().iqamaMinutes)
        assertTrue(showsPart(PrayerSettingsModel.OFF_MINUTES))
    }

    /** Each of the three alerts carries the file of its own slot, and a prayer's own file only for that prayer. */
    @Test fun everyAlarmCarriesTheFileOfItsOwnSlot() {
        val seed = PrayerSettings(
            alertSound = "bell",
            iqamaSound = "gong",
            soundOverrides = mapOf(Prayer.ASR to mapOf(PrayerSoundSlot.IQAMA to "chime")),
        )
        open(seed)
        assertEquals("bell", binder.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)?.sound)
        assertEquals(PrayerSoundCatalog.DEFAULT_ADHAN, binder.alarmAt(Prayer.DHUHR, AlarmKind.ADHAN)?.sound)
        assertEquals("gong", binder.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)?.sound)
        assertEquals("the prayer's own iqama file", "chime", binder.alarmAt(Prayer.ASR, AlarmKind.IQAMA)?.sound)
        assertEquals("the other prayers kept the default iqama", "gong", binder.alarmAt(Prayer.MAGHRIB, AlarmKind.IQAMA)?.sound)
    }

    @Test fun everyControlIsAFocusStopOfAtLeast48dp() {
        open()
        val stops = all(panel).filter { it.isFocusable && it.isClickable }
        // five adhan rows, the four stepper keys and the one key that opens the sounds page.
        assertEquals(10, stops.size)
        stops.forEach { assertTrue("a focus target under 48dp: ${it.contentDescription}", it.height >= 48 * panel.resources.displayMetrics.density - 1) }
        assertEquals(5, stops.count { it.tag is String && (it.tag as String).startsWith("adhan.") })
        listOf("lead.minus", "lead.plus", "iqama.minus", "iqama.plus", PrayerSoundModel.NAV_KEY).forEach { tag ->
            assertTrue("no focus stop for $tag", stops.any { it.tag == tag })
        }
    }

    /** On the sounds page every slot key, every level key and every offered file is a focus stop of the full 48dp. */
    @Test fun everyKeyOnTheSoundsPageIsAFocusStop() {
        soundsPage(level = Prayer.FAJR)
        val stops = all(panel).filter { it.isFocusable && it.isClickable }
        stops.forEach { assertTrue("a focus target under 48dp: ${it.contentDescription}", it.height >= 48 * panel.resources.displayMetrics.density - 1) }
        listOf(
            PrayerSoundModel.SETTINGS_KEY,
            PrayerSoundModel.levelKey(null),
            PrayerSoundModel.levelKey(Prayer.FAJR),
            PrayerSoundModel.changeKey(PrayerSoundSlot.ALERT),
            PrayerSoundModel.changeKey(PrayerSoundSlot.ADHAN),
            PrayerSoundModel.changeKey(PrayerSoundSlot.IQAMA),
        ).forEach { tag -> assertTrue("no focus stop for $tag", stops.any { it.tag == tag }) }
        assertEquals("six levels: the default and the five prayers", 6, stops.count { it.tag is String && (it.tag as String).startsWith("level.") })
    }

    /** The stop key exists only while a sound is coming out, so it is a focus stop only then. */
    @Test fun theStopKeyIsAFocusStopOnlyWhileASoundPlays() {
        soundsPage()
        press(PrayerSoundModel.changeKey(PrayerSoundSlot.ALERT))
        assertNull("a stop key with nothing playing", controlOrNull("voice.stop"))
        press(PrayerSoundModel.pickKey(PrayerSoundSlot.ALERT, "bell"))
        assertTrue("the stop key is not a focus stop while a sound plays", controlOrNull("voice.stop")?.isFocusable == true)
        press("voice.stop")
        assertNull("the stop key is still there with nothing playing", controlOrNull("voice.stop"))
    }
}
