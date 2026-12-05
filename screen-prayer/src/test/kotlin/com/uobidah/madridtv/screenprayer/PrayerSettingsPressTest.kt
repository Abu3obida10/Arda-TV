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
import com.uobidah.madridtv.dataprayerweather.PrayerAudioCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private val sink = Recorder()
    private lateinit var store: MemoryPrayerSettingsStore
    private lateinit var binder: PrayerAlertBinder
    private lateinit var panel: PrayerSettingsPanel

    private fun at(h: Int, m: Int) = date.atTime(h, m).atZone(zone).toInstant()

    private fun open(seed: PrayerSettings = PrayerSettings()) {
        store = MemoryPrayerSettingsStore(seed)
        binder = PrayerAlertBinder(store, sink, { now }, zone) { days }
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        panel = PrayerSettingsPanel(act, binder, PrayerScreenInput(now, zone, date, today, null, tomorrow, seed))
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
    private fun texts(): List<String> = all(panel).filterIsInstance<TextView>().map { it.text.toString() }
    private fun shows(s: String) = texts().any { it == s }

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
        assertTrue("the row does not show the new value", shows("15 دقيقة · التنبيه 11:32 ص"))

        press(PrayerSettingsModel.LEAD + ".minus")
        press(PrayerSettingsModel.LEAD + ".minus")
        assertEquals(5, store.read().leadMinutes)
        assertEquals(at(11, 42), binder.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.at)
        assertTrue(shows("5 دقيقة · التنبيه 11:42 ص"))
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
        assertTrue(shows("5 دقيقة · الإقامة 11:52 ص"))
        press(PrayerSettingsModel.IQAMA + ".plus")
        assertEquals(10, store.read().iqamaMinutes)
        assertEquals(at(11, 57), binder.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.at)
        assertTrue(shows("10 دقيقة · الإقامة 11:57 ص"))
        press(PrayerSettingsModel.IQAMA + ".minus")
        press(PrayerSettingsModel.IQAMA + ".minus")
        assertNull(store.read().iqamaMinutes)
        assertNull(binder.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA))
        assertTrue(shows(PrayerSettingsModel.OFF_MINUTES))
    }

    /** A value stored before the screen exists still reaches the screen and the alarm clock: nothing lives in the view. */
    @Test fun aValueStoredBeforeTheScreenOpensDrivesBothTheRowAndTheAlarm() {
        open(PrayerSettings(adhanOff = setOf(Prayer.MAGHRIB), leadMinutes = 30, iqamaMinutes = 15))
        assertTrue(shows("30 دقيقة · التنبيه 11:17 ص"))

        assertTrue(shows("15 دقيقة · الإقامة 12:02 م"))
        assertEquals(at(11, 17), binder.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.at)
        assertEquals(at(12, 2), binder.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.at)
        assertNull("a stored switch did not reach the alarms", binder.alarmAt(Prayer.MAGHRIB, AlarmKind.ADHAN))
        assertEquals(PrayerSettingsModel.OFF, control(PrayerSettingsModel.adhanRowId(Prayer.MAGHRIB)).let { r ->
            all(r).filterIsInstance<TextView>().first { it.tag == "value" }.text.toString()
        })
    }

    /** One press of the recording row stores the next bundled adhan, and that is the file the player would open. */
    @Test fun theVoiceRowPressStoresTheRecordingThePlayerWouldOpen() {
        open()
        assertEquals(PrayerAudioCatalog.DEFAULT_ID, store.read().adhanVoice)
        assertTrue("the row does not name the recording", shows("أذان هادئ · CC0 1.0"))
        press(PrayerSettingsModel.VOICE)
        assertEquals("murattal", store.read().adhanVoice)
        assertEquals("adhan/azan_by.ogg", AdhanAudio.assetPath(store.read().adhanVoice))
        assertTrue("the row still names the old recording", shows("أذان مرتل · CC BY-SA 4.0"))
        press(PrayerSettingsModel.VOICE)
        assertEquals(PrayerAudioCatalog.DEFAULT_ID, store.read().adhanVoice)
        assertEquals("adhan/beautiful_adhan.ogg", AdhanAudio.assetPath(store.read().adhanVoice))
        assertTrue(shows("أذان هادئ · CC0 1.0"))
    }

    @Test fun everyControlIsAFocusStopOfAtLeast48dpAndThereAreTen() {
        open()
        val stops = all(panel).filter { it.isFocusable && it.isClickable }
        // five adhan rows, the recording row and the four stepper keys; the two minute rows are labels, not controls.
        assertEquals(10, stops.size)
        stops.forEach { assertTrue("a focus target under 48dp: ${it.contentDescription}", it.height >= 48 * panel.resources.displayMetrics.density - 1) }
        assertEquals(5, stops.count { it.tag is String && (it.tag as String).startsWith("adhan.") })
        listOf("lead.minus", "lead.plus", "iqama.minus", "iqama.plus", PrayerSettingsModel.VOICE).forEach { tag ->
            assertTrue("no focus stop for $tag", stops.any { it.tag == tag })
        }
    }
}
